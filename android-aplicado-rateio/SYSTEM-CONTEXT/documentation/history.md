# Documentação do módulo history (Histórico de rateios)

> Metadados: rito !doc · gerado em 2026-12-18 · base: constitution v5 · fontes: `SYSTEM-CONTEXT/constitution.md`, `SYSTEM-CONTEXT/PROJECT.md`, `SYSTEM-CONTEXT/modules/history.md`, `SYSTEM-CONTEXT/modules/history/sdd/IMPLEMENTED_split-history.md`, `SYSTEM-CONTEXT/modules/expenses/sdd/IMPLEMENTED_expense-description.md`, `SYSTEM-CONTEXT/modules/split/sdd/IMPLEMENTED_share-breakdown.md`, `SYSTEM-CONTEXT/cards/*.md`, `app/src/main/java/br/com/trevisansystems/billsplit/domain/{History,Models,RateText}.kt`, `domain/usecase/UseCases.kt`, `data/dao/Daos.kt`, `data/db/BillSplitDbHelper.kt`, `data/repository/Repositories.kt`, `di/AppContainer.kt`, `ui/history/HistoryActivity.kt`, `ui/history/HistoryViewModel.kt`, `ui/ConfirmDialog.kt`, `ui/split/SplitViewModel.kt`, `ui/menu/MainActivity.kt`, `ui/motion/MotionActivity.kt`, `res/layout/{activity_history,item_split_summary,item_audit_line,dialog_confirm}.xml`, `res/values/strings.xml`, `AndroidManifest.xml`, testes em `app/src/test/java/br/com/trevisansystems/billsplit/`

## 1. Visão geral

O módulo guarda **vários rateios**: um ativo e os arquivados, cada um com um **log de auditoria** de todas as ações. Não responde a uma questão do enunciado: é um **acréscimo do desenvolvedor** (PROJECT.md, "extra"). Ele preserva a semântica das tabelas do enunciado (Q2–Q4): `peopleToSplit` e `expenses` continuam sendo o rateio **ativo**.

O que a pessoa usuária faz:
- no menu, abre **Histórico de rateios** e vê os rateios do mais novo para o mais antigo, com número, data de início, quantidade de pessoas, total por moeda (sem conversão) e o selo de ATUAL;
- toca num rateio para abrir ou fechar o log ("Maria entrou no rateio", "R$ 45,00 compartilhada — Jantar"...);
- num rateio arquivado, toca em **Retomar este rateio** e confirma: o atual vai para o histórico e o escolhido volta a ser o ativo;
- em Ratear Conta, **Fazer novo rateio** arquiva o atual (fluxo documentado em `documentation/split.md`);
- em Lançar Despesas, desfaz uma despesa (a despesa sai do rateio e o log guarda o desfazer).

## 2. Descrição técnica detalhada

### 2.1 Classes

| Camada | Classe | Papel |
|---|---|---|
| ui | `ui/history/HistoryActivity.kt` | Tela (`MotionActivity`): lista em `llHistory`, log expandido em `llAudit`, botão `btnResume`, feedback em `tvFeedback` |
| ui | `ui/history/HistoryViewModel.kt` | `HistoryUi`, `expandedId`, log amarrado ao id, `resume()`, eventos `HistoryEvent` |
| ui | `ui/ConfirmDialog.kt` | Confirmação genérica (novo rateio, retomar, desfazer) |
| domain | `domain/History.kt` | `AuditAction`, `AuditEntry`, `SplitSummary`, `ExpenseLine`, `SplitHistoryRepository` |
| domain | `domain/usecase/UseCases.kt:60-76` | `ListSplitHistory`, `GetSplitAudit`, `StartNewSplit`, `ResumeSplit`; `ListExpenseLines` e `UndoExpense` em 51-58 |
| data | `data/dao/Daos.kt:225-354` | `SplitDao` (`summaries`, `audit`, `startNew`, `resume`, `archiveActive`) |
| data | `data/dao/Daos.kt:27-41` | `SQLiteDatabase.audit(...)`: a escrita de log usada por todos os DAOs |
| data | `data/repository/Repositories.kt:95-122` | `SplitHistoryRepositoryImpl`: `SQLException` → `STORAGE_FAILURE` nas escritas; lista vazia nas leituras |
| data | `data/db/BillSplitDbHelper.kt:102-168` | Migrações v3 (tabelas), v4 (`requestId`), v5 (`description`) |
| di | `di/AppContainer.kt:50,69-72` | `historyRepository` e os quatro casos de uso |

### 2.2 Tabelas e colunas

Criadas na migração v3 (`BillSplitDbHelper.kt:102-152`). Um banco novo passa pelo mesmo caminho: `onCreate` = v1 + v2 + v3 + v4 + v5 (linhas 17-23).

| Tabela | Colunas | Regras |
|---|---|---|
| `splits` | `_id`, `startedAt TEXT`, `active INTEGER (0,1)` | índice único parcial `idx_splits_active ... WHERE active = 1`: no máximo um ativo |
| `splitPeople` | `splitId → splits`, `position`, `name`, `nameKey` | PK `(splitId, nameKey)`; `position` = `_id` original em `peopleToSplit` |
| `splitExpenses` | `_id`, `splitId → splits`, `amountCents > 0`, `currency IN ('BRL','USD')`, `shared`, `payerKey`, `description` (v5) | `CHECK` compartilhada ⇔ `payerKey IS NULL`; pagador guardado por `nameKey`, não por id |
| `auditLog` | `_id`, `splitId → splits`, `at`, `action` (CHECK com as 7 ações), `personName`, `amountCents`, `currency`, `shared`, `description` (v5) | ordem de leitura por `_id` |

A migração v3 insere um `splits(startedAt = agora, active = 1)`: em quem atualiza de v2, os dados existentes viram o rateio #1, com o log vazio. `NOW` = `strftime('%Y-%m-%d %H:%M:%S', 'now', 'localtime')` (linha 182). As FKs valem porque `onConfigure` liga `setForeignKeyConstraintsEnabled(true)` (linhas 12-14).

### 2.3 Transações

Todas as escritas usam `beginTransaction`/`setTransactionSuccessful`/`endTransaction` (`inTransaction`, `Daos.kt:43-50`, ou a forma explícita em `PersonDao`). A linha de log é gravada **dentro** da transação da ação, por `audit(...)` (`Daos.kt:27-41`), com `splitId = COALESCE(?, (SELECT _id FROM splits WHERE active = 1))`. Se o log falha, a ação faz rollback, e vice-versa (HS-18).

| Ação | Onde | Log gravado |
|---|---|---|
| Pessoa entrou | `PersonDao.registerForSplit` (`Daos.kt:58-74`) | `PERSON_ADDED` com nome |
| Pessoa saiu | `PersonDao.delete` (90-110) | `PERSON_REMOVED`, só se a pessoa existia |
| Despesa lançada | `ExpenseDao.insert` (130-154) | `EXPENSE_ADDED` com valor, moeda, compartilhada, pagador e descrição; repetir o `requestId` não grava nada |
| Despesa desfeita | `ExpenseDao.undo` (178-190) | `EXPENSE_UNDONE` antes do `DELETE`; id inexistente = no-op |
| Novo rateio | `SplitDao.startNew` (274-281) | `SPLIT_ARCHIVED` no anterior e `SPLIT_STARTED` no novo |
| Retomar | `SplitDao.resume` (284-310) | `SPLIT_ARCHIVED` no que sai e `SPLIT_RESUMED` no retomado |

**`archiveActive`** (`Daos.kt:319-345`):
- **ativo vazio** (sem pessoas e sem despesas, `activeIsEmpty`, 312-313): apaga o log, as fotos e a própria linha de `splits`, ou seja, o rateio é **descartado**;
- **ativo com conteúdo**: apaga a foto antiga do mesmo id (evita duplicar após retomar e arquivar de novo, HS-05b); copia `peopleToSplit` para `splitPeople` e `expenses` para `splitExpenses` (pagador via `LEFT JOIN peopleToSplit` → `nameKey`); grava `SPLIT_ARCHIVED`; `active = 0`; esvazia `expenses` e `peopleToSplit`.

**`startNew`**: se o ativo está vazio, retorna sem fazer nada (HS-21); senão, `archiveActive`, `INSERT INTO splits (..., 1)` e `SPLIT_STARTED`. `allPeople` não muda.

**`resume(splitId)`**:
1. se o id não existe ou é o ativo (`active = 0` é exigido), sai sem efeito (HS-06);
2. `archiveActive` (que descarta o ativo se estiver vazio, HS-22);
3. reinsere as pessoas em `peopleToSplit` na ordem de `position`;
4. `INSERT OR IGNORE` em `allPeople`: quem foi excluído entre ciclos volta às sugestões (HS-20);
5. reinsere as despesas, remapeando o pagador por `nameKey` para o novo `_id`, e preservando `description`;
6. apaga a foto do retomado;
7. `active = 1` e `SPLIT_RESUMED`.

**`summaries`** (`Daos.kt:228-249`): para o ativo, conta e soma nas tabelas vivas; para os arquivados, na foto. Os totais são agrupados por moeda, sem conversão. Rateios sem pessoas e sem totais saem da lista. `number` = posição entre os listados (mais antigo = 1), então descartes não abrem buraco (HS-23). A lista sai do mais novo para o mais antigo.

### 2.4 Estado e eventos

- `HistoryViewModel(state: SavedStateHandle, ListSplitHistory, GetSplitAudit, ResumeSplit)` (`HistoryViewModel.kt:33-38`).
- `_summaries: MutableStateFlow<List<SplitSummary>>`.
- `expandedId: StateFlow<Long?>`: rateio aberto, salvo no `SavedStateHandle` com a chave `expandedSplit` (`-1` = nenhum), linhas 43-44 e 71-76.
- `_audit: MutableStateFlow<Pair<Long, List<AuditEntry>>?>`: o log fica **amarrado ao id**. `loadAudit` cancela o `auditJob` anterior (78-86), então uma resposta atrasada de outro rateio nunca aparece (HS-26).
- `ui: StateFlow<HistoryUi>` (53-55): estado único da tela (`summaries`, `expandedId`, `audit`, que fica `null` enquanto carrega). `expandedAudit` (48-50) existe em paralelo e é usado só pelos testes.
- `events: SharedFlow<HistoryEvent>` (`extraBufferCapacity = 8`): `Resumed(splitId)` ou `Error(AppError)`.
- `resume` tem trava `resuming` (88-106), que ignora uma segunda chamada enquanto a primeira roda; depois do sucesso, `refresh()` recarrega a lista e o log antes de emitir `Resumed`.
- Carga: `init { load() }` (62-64) **e** `onStart → load()` (`HistoryActivity.kt:63-66`).
- `HistoryActivity` reconstrói `llHistory` inteira a cada emissão de `ui` (`removeAllViews`, linhas 71-113) e devolve o foco de acessibilidade ao cabeçalho tocado por último (`focusedSplit`, 109-111). O cabeçalho anuncia `history_expanded`/`history_collapsed` (85-91); só o cabeçalho é clicável (HS-25).
- Texto do log (`HistoryActivity.kt:125-141`): uma string por `AuditAction`; com descrição, `audit_described` ("texto — descrição"); data em `history_date_pattern` via `RateText.quotedAt`. Log vazio mostra `history_empty_log`.
- O feedback de retomada usa o número atual do rateio na lista (`history_resumed`, 52-55).

## 3. Fluxos

**Abrir o histórico.** Menu → `btnHistory` → `HistoryActivity` (FORWARD) → `load()` → `summaries()`. Sem rateios listáveis (banco novo ou só o ativo vazio) → `tvHistoryEmpty` visível (HS-24).

**Ler o log.** Tocar no cabeçalho → `toggle(id)` → `expandedId` no `SavedStateHandle` → `GetSplitAudit(id)` → `llAudit` com as linhas. Tocar de novo fecha. Rotação e troca de idioma mantêm a linha aberta (HS-16).

**Retomar (feliz).** Rateio arquivado aberto → `btnResume` → `ConfirmDialog(history_resume_message, payload = id)` → Confirmar → `viewModel.resume(id)` → transação de `resume` → `refresh()` → `Resumed` → feedback "Rateio #n retomado"; o selo ATUAL passa para ele.

**Retomar com o ativo vazio.** O ativo vazio é descartado junto com o log (HS-22); só o retomado fica na lista.

**Retomar o ativo ou um id inexistente.** `Success` sem efeito e sem log novo (HS-06). Na UI, o botão só aparece em arquivados (`!split.active`, linha 98).

**Erro ao retomar.** `SQLException` → rollback completo → `Failure(STORAGE_FAILURE)` → `HistoryEvent.Error` → feedback com a mensagem do erro.

**Novo rateio** (disparado em Ratear Conta): com o ativo vazio, no-op; senão, arquiva e cria um ativo vazio (HS-04). Em falha, rollback total (HS-08).

**Rateio vazio descartado.** Um rateio em que alguém entrou e saiu, sem despesas, não aparece no histórico e, ao ser deixado (retomar outro), some com o log.

**Desfazer despesa** (tela Lançar Despesas): X na linha → confirmação → `UndoExpense(id)` → log `EXPENSE_UNDONE` e `DELETE` na mesma transação (HS-03, HS-14).

**Detalhamento por pessoa**: não existe no histórico. O SDD share-breakdown deixou fora do escopo "detalhar no Histórico por pessoa"; o histórico mostra só o log e os totais por moeda.

## 4. Diagramas

### 4.1 Fluxograma: arquivar e retomar no `SplitDao`

```mermaid
flowchart TD
  A["resume(splitId)"] --> B{"splitId existe e está arquivado?"}
  B -- "não" --> Z["Sem efeito, sem log"]
  B -- "sim" --> C["archiveActive()"]
  N["startNew()"] --> N1{"Ativo vazio?"}
  N1 -- "sim" --> Z2["Sem efeito, sem log"]
  N1 -- "não" --> C2["archiveActive()"]
  C2 --> N2["INSERT splits active = 1"]
  N2 --> N3["auditLog SPLIT_STARTED"]
  C --> D{"Ativo vazio?"}
  D -- "sim" --> E["Apaga log, fotos e a linha de splits (descartado)"]
  D -- "não" --> F["Foto: splitPeople e splitExpenses (pagador por nameKey)"]
  F --> G["auditLog SPLIT_ARCHIVED, active = 0"]
  G --> H["Esvazia expenses e peopleToSplit"]
  E --> I["Restaura pessoas por position"]
  H --> I
  I --> J["INSERT OR IGNORE em allPeople"]
  J --> K["Restaura despesas com payerId remapeado"]
  K --> L["Apaga a foto do retomado"]
  L --> M["active = 1 e auditLog SPLIT_RESUMED"]
```

### 4.2 Fluxograma: tela de histórico

```mermaid
flowchart TD
  A["Abrir Histórico de rateios"] --> B["load(): summaries()"]
  B --> C{"Lista vazia?"}
  C -- "sim" --> D["history_empty visível"]
  C -- "não" --> E["Linhas: número, data, pessoas, totais por moeda"]
  E --> F["Toque no cabeçalho"]
  F --> G["toggle(id) e SavedStateHandle"]
  G --> H["GetSplitAudit(id), cancelando a leitura anterior"]
  H --> I{"Log vazio?"}
  I -- "sim" --> J["history_empty_log"]
  I -- "não" --> K["Linhas do log com data no idioma"]
  K --> L{"Rateio arquivado?"}
  J --> L
  L -- "não" --> M["Sem botão de retomar"]
  L -- "sim" --> N["Retomar este rateio"]
  N --> O["ConfirmDialog"]
  O -- "Cancelar" --> P["Nada muda"]
  O -- "Confirmar" --> Q["resume(id)"]
  Q --> R{"Outcome"}
  R -- "Success" --> S["refresh() e feedback history_resumed"]
  R -- "Failure" --> T["feedback com a mensagem do erro"]
```

### 4.3 Sequência: retomar um rateio

```mermaid
sequenceDiagram
  participant U as Pessoa
  participant A as HistoryActivity
  participant D as ConfirmDialog
  participant VM as HistoryViewModel
  participant UC as ResumeSplit
  participant DAO as SplitDao
  participant DB as SQLite
  U->>A: toca Retomar este rateio
  A->>D: show com history_resume_message e payload id
  U->>D: Confirmar
  D-->>A: fragment result resumeSplit com id
  A->>VM: resume(id)
  VM->>UC: invoke(id)
  UC->>DAO: resume(id)
  DAO->>DB: BEGIN TRANSACTION
  DAO->>DB: archiveActive do rateio atual
  DAO->>DB: restaura peopleToSplit, allPeople e expenses
  DAO->>DB: apaga a foto e marca active = 1
  DAO->>DB: auditLog SPLIT_RESUMED
  DAO->>DB: COMMIT
  UC-->>VM: Success
  VM->>VM: refresh() recarrega summaries e log
  VM-->>A: evento Resumed(id)
  A->>A: feedback history_resumed com o número
```

### 4.4 Sequência: abrir o log de um rateio

```mermaid
sequenceDiagram
  participant U as Pessoa
  participant A as HistoryActivity
  participant VM as HistoryViewModel
  participant UC as GetSplitAudit
  participant DAO as SplitDao
  U->>A: toca no cabeçalho do rateio
  A->>VM: toggle(id)
  VM->>VM: expandedId = id e SavedStateHandle
  VM->>VM: cancela auditJob anterior
  VM->>UC: invoke(id)
  UC->>DAO: audit(id)
  DAO-->>UC: entradas ordenadas por _id
  UC-->>VM: lista de AuditEntry
  VM->>VM: _audit = par id e entradas
  VM-->>A: ui emite HistoryUi com audit
  A->>A: reconstrói llHistory com o log aberto
```

### 4.5 Ciclo de vida de um rateio

```mermaid
stateDiagram-v2
  state "Ativo vazio (não listado)" as AtivoVazio
  state "Ativo com conteúdo" as Ativo
  state "Arquivado (foto)" as Arquivado
  [*] --> AtivoVazio: banco novo ou startNew
  [*] --> Ativo: migracao v2 com dados
  AtivoVazio --> Ativo: pessoa entrou ou despesa lancada
  Ativo --> AtivoVazio: todas as pessoas e despesas removidas
  AtivoVazio --> AtivoVazio: startNew sem efeito
  Ativo --> Arquivado: startNew ou retomar outro
  AtivoVazio --> [*]: retomar outro descarta com o log
  Arquivado --> Ativo: retomar este rateio
```

Os rótulos das transições estão sem acento de propósito: no `stateDiagram-v2` não dá para pôr aspas em rótulo de transição sem que elas apareçam na tela.

## 5. Integrações

- **people**: `PersonDao.registerForSplit`/`delete` gravam `PERSON_ADDED`/`PERSON_REMOVED`; a lista "pessoas cadastradas" lê `peopleToSplit`, então zera no novo rateio; as sugestões (`allPeople`) continuam e podem voltar no retomar.
- **expenses**: `ExpenseDao.insert`/`undo` gravam `EXPENSE_ADDED`/`EXPENSE_UNDONE`; `ListExpenseLines` e `UndoExpense` alimentam a lista com desfazer. A descrição (v5) vai para o log e para a foto (DS-04, DS-07).
- **split**: `SplitViewModel.startNew()` usa `StartNewSplit`; depois do sucesso, a tela volta ao menu.
- **menu**: `btnHistory` → `navigateForward(HistoryActivity)` (`MainActivity.kt:36`).
- **motion**: `HistoryActivity` é `MotionActivity` com `configChanges="locale|layoutDirection"` (`AndroidManifest.xml:40-41`): troca de idioma re-renderiza no lugar; o guarda de toque protege cabeçalhos e o botão de retomar.
- **persistence**: schema v3 a v5; `splits`, `splitPeople`, `splitExpenses`, `auditLog`, além de `peopleToSplit`, `expenses` e `allPeople`.
- **ConfirmDialog**: compartilhado com split e expenses. `show` ignora o pedido se já há um diálogo com a tag `confirm` (52-57); o botão confirmar passa por `ClickGuard` (IS-13).

## 6. Invariantes (constituição v5, verificados no código)

| Invariante | Evidência |
|---|---|
| `peopleToSplit` e `expenses` são sempre o rateio ativo | `archiveActive` esvazia e `resume` restaura essas tabelas; HS-04, HS-05 |
| Exatamente um rateio ativo | índice parcial `idx_splits_active` + `INSERT ... active = 1` só depois de `active = 0` (`Daos.kt:278,342`) |
| Banco novo pelo mesmo caminho das migrações; schema idêntico | `onCreate` chama v1..v5 (`BillSplitDbHelper.kt:17-23`); HS-07 |
| Toda ação que muda o rateio grava `auditLog` na mesma transação; falha do log desfaz a ação | `audit()` dentro de cada transação; HS-02, HS-08, HS-18 |
| Rateio vazio nunca vai para o histórico | `startNew` com ativo vazio retorna (`Daos.kt:276`); `archiveActive` descarta (322-327); `summaries` filtra (246); HS-21, HS-22 |
| Arquivar e retomar não perdem pessoa, despesa nem linha de log | foto completa + remapeamento por `nameKey`; HS-05, HS-05b, DS-04. Exceção deliberada: o log do rateio vazio descartado (ver aderência) |
| Ação destrutiva (novo rateio, retomar, desfazer) só após confirmação brutalista | `ConfirmDialog` em `SplitActivity`, `HistoryActivity` e `AddExpenseActivity` |
| Leituras e escritas fora da main thread | casos de uso com `withContext(dispatcher)` = `Dispatchers.IO` |
| Activity só fala com o ViewModel | `HistoryActivity` usa só `viewModel` e `ConfirmDialog` |
| Estado sobrevive a rotação e troca de idioma | `expandedSplit` no `SavedStateHandle`; HS-16 |
| Repetir uma escrita não tem segundo efeito | `startNew`/`resume`/`undo` idempotentes; IS-10 |

## 7. Riscos técnicos

1. **Carga dupla ao abrir** — `init { load() }` + `onStart → load()`: duas leituras de `summaries` ao abrir. Card `2026-12-18-follow-ups-split-history.md`, item 1.
2. **Diálogo com texto já resolvido** — troca de idioma pelo sistema com o `ConfirmDialog` aberto mantém o idioma antigo. Card split-history, item 2 (o mesmo aparece em registered-people-list, item 1).
3. **Rateio migrado da v2** — "Início" = hora da migração e log vazio; ações anteriores à v3 não existem. Card split-history, item 3.
4. **Retomar devolve às sugestões alguém excluído entre ciclos** (HS-20, regra assumida). Card split-history, item 4; PROJECT.md registra o mesmo.
5. **Leituras engolem `SQLException`** — `summaries()`/`audit()` devolvem lista vazia: um erro de leitura aparece como "histórico vazio" ou "log vazio", sem mensagem. Mesmo padrão do card 1 do senior review do bill-split-v1.
6. **Eventos sem replay** — `Resumed`/`Error` emitidos com a Activity parada se perdem (o dado fica certo, só o feedback some). Card seamless-language, item 4; bill-split-v1, item 5.
7. **Lista sem paginação nem limite** — `HistoryActivity` reconstrói todas as linhas a cada emissão, e `summaries()` faz duas consultas por rateio (N+1). O SDD deixou "limite de tamanho do histórico" fora do escopo.
8. **Exclusão de pessoa apaga de `allPeople`** — o nome só volta às sugestões via retomar (efeito colateral de 4).
9. **Guarda compartilhado** — dois X de desfazer tocados em menos de 600 ms: o segundo é ignorado em silêncio. Card input-safety, item 4.

## 8. Aderência ao estado atual

| Fonte | Diz | Código | Situação |
|---|---|---|---|
| `modules/history.md` | `splits` com um ativo, foto por `nameKey`, `auditLog` na mesma transação | `Daos.kt:225-354` | Confere |
| `modules/history.md` | rateio vazio descartado com o log; números = posição entre os listados | `Daos.kt:246-247,322-327` | Confere |
| `modules/history.md` | estado único `HistoryUi`; log amarrado ao id | `HistoryViewModel.kt:47-55` | Confere; também existe `expandedAudit`, redundante e usado só em teste |
| SDD split-history §3 | DDL v3 de `splitExpenses`/`auditLog` sem `description` | v5 acrescenta `description` às duas (`BillSplitDbHelper.kt:164-168`) | Evolução registrada pelo SDD expense-description; o SDD de history não foi reescrito |
| SDD split-history §3 | `AuditEntry` e `ExpenseLine` sem `description` | `History.kt:7-31` com `description` default `null` | Mesma evolução (v5) |
| SDD split-history §5 (`sequenceDiagram`) | termina em "S->>U: Estado vazio" | `SplitActivity` volta ao menu (`navigateBack`) | **Diagrama do SDD desatualizado** em relação ao texto da v3 do próprio SDD; o código segue a v3 |
| SDD split-history §5 (`stateDiagram`) | só Ativo ↔ Arquivado | o código também tem o ativo vazio não listado e o descarte | O diagrama deste documento (4.5) completa o ciclo |
| Constituição | "arquivar e retomar nunca perdem ... linha de log" | o rateio vazio é descartado com o log (`Daos.kt:323`) | **Tensão de redação**: o SDD v3 decidiu o descarte explicitamente; a constituição não ressalva esse caso |
| Constituição | operações que podem falhar retornam `Outcome<T>` | `summaries()`/`audit()` retornam `List` e devolvem vazio em erro | Divergência conhecida (risco 5) |
| SDD split-history | "Histórico ordenado por `_id` decrescente" | `ORDER BY _id` seguido de `.reversed()` | Confere |

## 9. Testes que cobrem o módulo

| Arquivo | IDs |
|---|---|
| `app/src/test/java/br/com/trevisansystems/billsplit/data/SplitHistoryTest.kt` | HS-01, HS-02, HS-03, HS-04, HS-05, HS-05b, HS-05c, HS-06, HS-07, HS-08, HS-18, HS-19, HS-20, HS-21, HS-22, HS-23 |
| `ui/ViewModelsTest.kt` | HS-09, HS-10, HS-11, HS-26 |
| `ui/SplitHistoryScreensTest.kt` | HS-12, HS-13, HS-14, HS-15, HS-16, HS-24, HS-25, DS-07 |
| `data/ExpenseDescriptionDataTest.kt` | DS-04 (descrição preservada ao arquivar e retomar) |
| `data/RegisteredPeopleTest.kt` | RP-21 (excluir a última pessoa mantém as despesas para o próximo rateio) |
| `data/IdempotencyTest.kt` | IS-08 (log gravado uma vez), IS-10 (undo, novo rateio e retomar repetidos) |
| `ui/InputSafetyScreensTest.kt` | IS-02 (duplo toque no menu, inclusive em Histórico), IS-13 (`ConfirmDialog`) |
| `ui/SeamlessLanguageTest.kt` | LC-01 (inclui `HistoryActivity` nas telas com `configChanges`) |

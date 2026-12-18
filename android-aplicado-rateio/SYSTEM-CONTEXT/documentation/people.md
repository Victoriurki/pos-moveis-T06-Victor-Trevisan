# Módulo people — documentação técnica

> Metadados: rito !doc · gerado em 2026-12-18 · base: constitution v5 · fontes: `SYSTEM-CONTEXT/constitution.md`, `SYSTEM-CONTEXT/PROJECT.md`, `SYSTEM-CONTEXT/modules/people.md`, `SYSTEM-CONTEXT/modules/people/sdd/IMPLEMENTED_accent-insensitive-names.md`, `SYSTEM-CONTEXT/modules/people/sdd/IMPLEMENTED_registered-people-list.md`, `SYSTEM-CONTEXT/modules/app/sdd/IMPLEMENTED_bill-split-v1.md`, `SYSTEM-CONTEXT/modules/history/sdd/IMPLEMENTED_split-history.md`, `SYSTEM-CONTEXT/modules/motion/sdd/IMPLEMENTED_input-safety.md`, `SYSTEM-CONTEXT/cards/*.md`, `ui/people/RegisterPersonActivity.kt`, `ui/people/RegisterPersonViewModel.kt`, `ui/people/DeletePersonDialog.kt`, `ui/UiSupport.kt`, `ui/ClickGuard.kt`, `ui/motion/MotionActivity.kt`, `domain/PersonName.kt`, `domain/Models.kt`, `domain/Repositories.kt`, `domain/History.kt`, `domain/usecase/UseCases.kt`, `data/repository/Repositories.kt`, `data/dao/Daos.kt`, `data/db/BillSplitDbHelper.kt`, `di/AppContainer.kt`, `res/layout/activity_register_person.xml`, `res/layout/item_registered_person.xml`, `res/layout/dialog_delete_person.xml`, `res/values/strings.xml`, testes listados na seção 9

Caminhos de código relativos a `app/src/main/java/br/com/trevisansystems/billsplit/`; testes relativos a `app/src/test/java/br/com/trevisansystems/billsplit/`.

## 1. Visão geral

Na tela "Cadastrar pessoa", o usuário:
- digita um nome num `AutoCompleteTextView`, que sugere nomes já vistos (inclusive de rateios anteriores);
- toca **Cadastrar** (ou "Concluído" no teclado) para incluir a pessoa no rateio ativo;
- abre ou fecha a lista **"Ver pessoas cadastradas (N)"**, que mostra quem está no rateio ativo;
- exclui uma pessoa pelo X da linha, depois de confirmar num diálogo brutalista. As despesas que só ela pagou passam a ser compartilhadas, e o total da mesa não muda.

Atende à **Q2** do enunciado:
- cadastro de pessoa com `EditText`/`AutoCompleteTextView`;
- duas tabelas: todas as pessoas (`allPeople`, a tradução de todasAsPessoas) e as pessoas do rateio (`peopleToSplit`, a tradução de pessoaParaRatear).

## 2. Descrição técnica detalhada

### Camada ui

**`RegisterPersonActivity`** (`ui/people/RegisterPersonActivity.kt`) estende `MotionActivity`.
- **Factory** (`:27-31`): `RegisterPersonViewModel(createSavedStateHandle(), container.registerPerson(), container.suggestNames(), container.listRegisteredNames(), container.deletePerson())`.
- **`renderScreen()`** (`:33-84`):
  - `etName.setAdapter(PassThroughAdapter)`: um adapter que nunca filtra, porque o ViewModel já filtra por "contém" (`ui/UiSupport.kt:54-77`).
  - `etName.blockPaste()` descarta o conteúdo que vem da área de transferência ou de arrastar e soltar (`UiSupport.kt:31-36`).
  - `doAfterTextChanged` chama `viewModel.onNameChanged`.
  - A ação `IME_ACTION_DONE` chama `guarded { viewModel.register() }`, e `btnRegister.onSafeClick` chama `viewModel.register()`. Os dois compartilham o mesmo `ClickGuard` (IS-15).
  - `btnShowRegistered.onSafeClick` chama `viewModel.toggleList()`.
  - `setFragmentResultListener(DeletePersonDialog.REQUEST)` chama `viewModel.delete(name)`.
- **Coletores** (`observeWhileStarted`):
  - `name`: reescreve o campo se ele divergir.
  - `suggestions`: chama `replaceAll` e abre o dropdown **só** quando a lista é nova, o campo tem foco e a janela existe. O campo `shownSuggestions` sobrevive a redesenhos (`:24-25`, `:56-65`).
  - `registered` e `listOpen`: chamam `showRegistered`.
  - `events`: trata `Registered`, `Deleted` e `Error`.
- **`showRegistered`** (`:87-104`):
  - texto do botão: `register_list_hide` ou `register_list_show`(N);
  - `tvRegisteredEmpty` visível quando a lista está aberta e vazia;
  - `llRegistered` recriado com `item_registered_person` (faixa de cor alternando ochre, slate e terracotta, `tvName`, `btnDelete` com contentDescription "Excluir {nome}").
- **`confirmDelete`** (`:107-111`): mostra `DeletePersonDialog` só se não houver outro aberto (tag `deletePerson`).

**`DeletePersonDialog`** (`ui/people/DeletePersonDialog.kt`) é um `DialogFragment`, por isso sobrevive à rotação. Ele usa um `ClickGuard` próprio, compartilhado por Excluir e Cancelar.
- A mensagem vem de `register_delete_message`: "Excluir %1$s? As despesas que só essa pessoa pagou passam a ser divididas entre todos."
- Confirmar envia `setFragmentResult(REQUEST, name)` e fecha o diálogo.
- O fundo é `R.color.transparent`, e o painel do layout tem borda de 4dp e nenhum canto arredondado.

**`RegisterPersonViewModel`** (`ui/people/RegisterPersonViewModel.kt`):

| Membro | Tipo | Origem |
|---|---|---|
| `name` | `StateFlow<String>` | `SavedStateHandle` chave `"name"` (`:73`) |
| `listOpen` | `StateFlow<Boolean>` | `SavedStateHandle` chave `"listOpen"` (`:38`) |
| `registered` | `StateFlow<List<String>>` | `MutableStateFlow`, carregado no `init` e depois de cadastrar ou excluir (`:35-42`, `:69-71`) |
| `suggestions` | `StateFlow<List<String>>` | `MutableStateFlow`. Cada tecla cancela o `suggestJob` anterior (`:81-87`) |
| `events` | `SharedFlow<RegisterEvent>` | `MutableSharedFlow(extraBufferCapacity = 8)`, sem replay (`:78-79`) |

- **Eventos** (`:21-25`): `RegisterEvent.Registered(name)`, `Deleted(name)` e `Error(AppError)`.
- **Travas de envio em andamento:**
  - `submitting` em `register()` (`:90-102`): um segundo toque durante a gravação é ignorado (IS-06);
  - `deleting` em `delete()` (`:49-67`).
- **Sucesso no cadastro:** zera `name`, limpa as sugestões, recarrega `registered` e emite `Registered(outcome.value.name)` com o nome normalizado (`:104-114`).

### Camada domain

- **`PersonName`** (`domain/PersonName.kt`):
  - `display(raw)` colapsa `[\s ]+` num espaço e faz `trim`;
  - `key(raw)` aplica `display`, depois NFD, remove `\p{Mn}+` e passa para `lowercase(Locale.ROOT)`. Exemplo: "JOSÉ  Pereira" vira "jose pereira".
- **Casos de uso** (`domain/usecase/UseCases.kt`), todos com `withContext(dispatcher)` (IO, injetado pelo `AppContainer`):
  - `RegisterPerson` (`:28-33`): se `display` ficar vazio, devolve `Failure(EMPTY_NAME)`. Senão, chama `repo.registerForSplit(display)`.
  - `SuggestNames` (`:35-39`): se `key(query)` ficar vazia, devolve `emptyList()`. Senão, chama `repo.suggestNames(display(query))`.
  - `ListRegisteredNames` (`:42-44`): chama `repo.registeredNames()`. É o rateio ativo.
  - `DeletePerson` (`:47-49`): chama `repo.delete(display(name))`.
  - `ListParticipants` (`:78-80`): é consumido pelo módulo expenses e pelo split.
- **`PersonRepository`** (`domain/Repositories.kt:3-9`): `registerForSplit`, `suggestNames`, `participants`, `registeredNames`, `delete`.
- **`AppError`** emitidos pelo módulo, com a mensagem pt-BR via `messageRes()` (`ui/UiSupport.kt:16-24`):

| `AppError` | Recurso | Mensagem |
|---|---|---|
| `EMPTY_NAME` | `error_empty_name` | "Digite um nome." |
| `PERSON_ALREADY_REGISTERED` | `error_person_already_registered` | "Essa pessoa já está no rateio." |
| `STORAGE_FAILURE` | `error_storage_failure` | "Não foi possível salvar. Tente de novo." |

### Camada data

**`PersonRepositoryImpl`** (`data/repository/Repositories.kt:22-60`):
- `registerForSplit`:
  - `SQLiteConstraintException` vira `PERSON_ALREADY_REGISTERED`;
  - outra `SQLException` vira `STORAGE_FAILURE`.
- `delete`: uma `SQLException` vira `STORAGE_FAILURE`.
- `suggestNames`, `participants` e `registeredNames` devolvem `emptyList()` em caso de `SQLException`.
- O limite de sugestões é `MAX_SUGGESTIONS = 10`.

**`PersonDao`** (`data/dao/Daos.kt:52-122`):
- `registerForSplit(name)` (`:58-74`), numa transação:
  - `insertWithOnConflict(allPeople, CONFLICT_IGNORE)`;
  - `insertOrThrow(peopleToSplit)`;
  - linha de `auditLog` `PERSON_ADDED`.
- `suggest(query, limit)` (`:77-84`): `SELECT name FROM allPeople WHERE nameKey LIKE ? ESCAPE '\' ORDER BY nameKey LIMIT ?`, com `%`, `_` e `\` escapados.
- `delete(name)` (`:90-110`), numa transação:
  1. lê o `name` gravado em `peopleToSplit`;
  2. `UPDATE expenses SET shared = 1, payerId = NULL WHERE payerId IN (SELECT _id FROM peopleToSplit WHERE nameKey = ?)`;
  3. `DELETE` em `peopleToSplit` e em `allPeople` pela `nameKey`;
  4. grava `PERSON_REMOVED` só se a pessoa estava no rateio.
- `registeredNames()` (`:113-116`): `SELECT name FROM peopleToSplit ORDER BY nameKey`.
- `participants()` (`:118-121`): `SELECT _id, name FROM peopleToSplit ORDER BY _id`. A ordem de cadastro define quem recebe o centavo de sobra no rateio.
- A função privada `audit` (`:27-41`) usa `COALESCE(?, (SELECT _id FROM splits WHERE active = 1))` para o `splitId`.

**Tabelas** (`data/db/BillSplitDbHelper.kt`):

| Tabela | Colunas | Restrições |
|---|---|---|
| `allPeople` | `_id` INTEGER PK AUTOINCREMENT, `name` TEXT NOT NULL UNIQUE COLLATE NOCASE, `nameKey` TEXT NOT NULL DEFAULT '' (v2) | índice UNIQUE `idx_allPeople_nameKey` |
| `peopleToSplit` | mesmas colunas | índice UNIQUE `idx_peopleToSplit_nameKey`; referenciada por `expenses.payerId` (FK ligada em `onConfigure`) |
| `auditLog` (do history) | `splitId`, `at`, `action`, `personName`, ... | recebe `PERSON_ADDED` e `PERSON_REMOVED` |

- Migração v2 (`:69-95`): preenche `nameKey` pela função Kotlin, deduplica mantendo o menor `_id` e reaponta `expenses.payerId` das duplicatas.
- O banco novo passa pelo mesmo caminho: `onCreate` aplica v1 e depois v2..v5 (`:17-23`).

## 3. Fluxos

**Cadastro (caminho feliz):** o usuário digita "  Maria   da Silva " e toca Cadastrar.
1. O `ClickGuard` aceita o toque, e `submitting` passa a true.
2. `RegisterPerson` gera o nome de exibição "Maria da Silva".
3. O DAO grava, numa só transação, `allPeople` (ou ignora se já existir), `peopleToSplit` e o `auditLog` com `PERSON_ADDED`.
4. O ViewModel limpa o campo, recarrega `registered` e emite `Registered`.
5. A tela fecha o dropdown e mostra "Maria da Silva entrou no rateio." (`register_done`).

**Cadastro (caminhos de erro):**
- Nome em branco ou só com espaços: `EMPTY_NAME`, a mensagem "Digite um nome." e `Motion.shake(etName)`.
- Mesma `nameKey` já em `peopleToSplit` ("Jose Pereira" contra "José Pereira", por exemplo): `insertOrThrow` lança `SQLiteConstraintException`, que vira `PERSON_ALREADY_REGISTERED`. A transação é revertida, inclusive a linha de log.
- Falha de gravação, inclusive do `auditLog` (HS-18): `STORAGE_FAILURE` e nada gravado.
- Toque duplo, ou Concluído seguido de Cadastrar dentro de 600 ms: o guarda descarta o segundo. Se passar do guarda, a trava `submitting` ignora (IS-06, IS-15).

**Sugestão:** cada tecla dispara `onNameChanged`.
1. O texto é salvo no `SavedStateHandle`.
2. A busca anterior é cancelada.
3. `SuggestNames` chama `LIKE %chave%` em `allPeople`, com no máximo 10 resultados ordenados por `nameKey`.
4. O dropdown abre só quando a lista é diferente da anterior.

**Lista:**
- `toggleList()` inverte `listOpen`, que vive no `SavedStateHandle` e por isso sobrevive à rotação e à troca de idioma.
- O conteúdo é `peopleToSplit` ordenado por `nameKey`.

**Exclusão (caminho feliz):**
1. O usuário toca no X e o `DeletePersonDialog` abre.
2. Excluir envia o fragment result, e `viewModel.delete(name)` chama `DeletePerson`.
3. O DAO executa a transação: despesas próprias viram compartilhadas, a pessoa sai de `peopleToSplit` e de `allPeople`, e o log recebe `PERSON_REMOVED`.
4. O ViewModel recarrega `registered` e emite `Deleted`, e a tela mostra "{nome} saiu do rateio.".

**Exclusão (bordas e erros):**
- Cancelar fecha o diálogo sem efeito (RP-16).
- Nome ausente: `Success` sem efeito (RP-19).
- `SQLException`: `STORAGE_FAILURE` com rollback (RP-20). A tela mostra o erro e sacode o **campo de nome** (card RP item 2).
- Toque duplo no X: abre uma única confirmação (RP-23).

## 4. Diagramas

### Fluxograma — cadastro

```mermaid
flowchart TD
  A["Toque em Cadastrar ou Concluído"] --> B{"ClickGuard.accept()?"}
  B -- "não" --> Z["Ignorado"]
  B -- "sim" --> C{"submitting?"}
  C -- "sim" --> Z
  C -- "não" --> D["RegisterPerson: PersonName.display(nome)"]
  D --> E{"display vazio?"}
  E -- "sim" --> F["Failure EMPTY_NAME: 'Digite um nome.' + shake"]
  E -- "não" --> G["PersonDao.registerForSplit (transação)"]
  G --> H["INSERT OR IGNORE allPeople (name, nameKey)"]
  H --> I{"nameKey já em peopleToSplit?"}
  I -- "sim: SQLiteConstraintException" --> J["Rollback + PERSON_ALREADY_REGISTERED"]
  I -- "não" --> K["INSERT peopleToSplit + auditLog PERSON_ADDED"]
  K --> L{"Gravação ok?"}
  L -- "não: SQLException" --> M["Rollback + STORAGE_FAILURE"]
  L -- "sim" --> N["Limpa campo, recarrega lista, evento Registered"]
```

### Fluxograma — exclusão

```mermaid
flowchart TD
  A["Toque no X da linha"] --> B{"Já há DeletePersonDialog aberto?"}
  B -- "sim" --> Z["Nada acontece"]
  B -- "não" --> C["DeletePersonDialog com o nome"]
  C --> D{"Excluir ou Cancelar?"}
  D -- "Cancelar" --> Z
  D -- "Excluir" --> E["Fragment result: viewModel.delete(nome)"]
  E --> F{"deleting?"}
  F -- "sim" --> Z
  F -- "não" --> G["PersonDao.delete (transação)"]
  G --> H["UPDATE expenses: shared = 1, payerId = NULL"]
  H --> I["DELETE peopleToSplit e allPeople por nameKey"]
  I --> J["auditLog PERSON_REMOVED (se estava no rateio)"]
  J --> K{"SQLException?"}
  K -- "sim" --> L["Rollback + STORAGE_FAILURE"]
  K -- "não" --> M["Recarrega lista + evento Deleted"]
```

### Sequência — cadastro com sucesso

```mermaid
sequenceDiagram
  actor U as Usuario
  participant A as RegisterPersonActivity
  participant VM as RegisterPersonViewModel
  participant UC as RegisterPerson
  participant R as PersonRepositoryImpl
  participant D as PersonDao
  participant DB as SQLite
  U->>A: digita o nome e toca Cadastrar
  A->>A: ClickGuard aceita o toque
  A->>VM: register()
  VM->>UC: invoke com name.value em Dispatchers.IO
  UC->>UC: PersonName.display e checa vazio
  UC->>R: registerForSplit(display)
  R->>D: registerForSplit(display)
  D->>DB: BEGIN e INSERT OR IGNORE allPeople
  D->>DB: INSERT peopleToSplit
  D->>DB: INSERT auditLog PERSON_ADDED e COMMIT
  D-->>R: Person(id, name)
  R-->>UC: Outcome.Success
  UC-->>VM: Outcome.Success
  VM->>VM: limpa name e suggestions e recarrega registered
  VM-->>A: RegisterEvent.Registered
  A-->>U: mostra o nome entrou no rateio
```

### Sequência — exclusão confirmada

```mermaid
sequenceDiagram
  actor U as Usuario
  participant A as RegisterPersonActivity
  participant DLG as DeletePersonDialog
  participant VM as RegisterPersonViewModel
  participant UC as DeletePerson
  participant D as PersonDao
  participant DB as SQLite
  U->>A: toca no X da linha
  A->>DLG: showNow com o nome
  U->>DLG: toca Excluir
  DLG->>A: setFragmentResult deletePersonRequest
  A->>VM: delete(nome)
  VM->>UC: invoke(nome)
  UC->>D: delete via PersonRepositoryImpl
  D->>DB: UPDATE expenses vira compartilhada
  D->>DB: DELETE peopleToSplit e allPeople
  D->>DB: INSERT auditLog PERSON_REMOVED e COMMIT
  D-->>VM: Outcome.Success
  VM-->>A: RegisterEvent.Deleted
  A-->>U: mostra o nome saiu do rateio
```

## 5. Integrações

- **expenses:**
  - `ListParticipants` (`peopleToSplit ORDER BY _id`) alimenta o Spinner "Quem Paga";
  - `expenses.payerId` referencia `peopleToSplit._id` (FK);
  - excluir uma pessoa converte as despesas dela em compartilhadas;
  - `ExpenseDao.lines()` faz `LEFT JOIN peopleToSplit` para mostrar o nome do pagador.
- **split:** `CalculateSplit` usa `people.participants()`, e a ordem por `_id` decide quem leva o centavo de sobra.
- **history:**
  - toda escrita grava `PERSON_ADDED` ou `PERSON_REMOVED` em `auditLog`;
  - `startNew` copia `peopleToSplit` para `splitPeople` e esvazia a tabela, mas `allPeople` fica intocada, e as sugestões continuam;
  - `resume` restaura `peopleToSplit` e faz `INSERT OR IGNORE` em `allPeople`, devolvendo às sugestões quem foi excluído entre ciclos (HS-20).
- **motion:** `MotionActivity` cuida de `onSafeClick`, `guarded`, redesenho no lugar (LC-05), teclado fechado ao tocar fora (KB-04) e `Motion.shake`.
- **Banco:** `allPeople`, `peopleToSplit`, `expenses` (UPDATE na exclusão), `auditLog` e `splits` (subconsulta do `splitId` ativo).

## 6. Invariantes (constituição v5, verificados no código)

| Invariante | Evidência |
|---|---|
| Nomes comparados por `nameKey`; o nome exibido mantém a grafia digitada | `PersonName.key`/`display`; DAO grava `name` e `nameKey`; índices UNIQUE em `nameKey` |
| `allPeople` alimenta as sugestões; a lista mostra o rateio ativo; excluir remove das duas tabelas numa única transação | `suggest` lê `allPeople`; `registeredNames` lê `peopleToSplit`; `delete` usa `beginTransaction` |
| Excluir uma pessoa transforma as despesas específicas dela em compartilhadas, com o total preservado | `UPDATE expenses SET shared = 1, payerId = NULL` (`Daos.kt:98-102`); RP-13 |
| Toda ação que muda o rateio grava `auditLog` na mesma transação | `db.audit(...)` dentro das transações de `registerForSplit` e `delete`; HS-18 |
| Ação destrutiva só depois de um diálogo brutalista que explica o efeito | `DeletePersonDialog` com `register_delete_message` |
| Todo botão passa pelo guarda de toque; o campo de nome não aceita colar | `onSafeClick`/`guarded`; `ClickGuard` próprio no diálogo; `etName.blockPaste()` |
| Componente do enunciado: `AutoCompleteTextView` no cadastro | `etName` com `completionThreshold="1"` (CA-31) |
| Estado digitado sobrevive à rotação e à troca de idioma | `name` e `listOpen` no `SavedStateHandle`; `configChanges` + `renderScreen` |
| Repositórios devolvem `Outcome`; exceção SQLite não escapa de `data` | `try/catch` em `PersonRepositoryImpl` |
| Banco fora da main thread | os casos de uso usam `withContext(dispatcher)`, que é `Dispatchers.IO` no `AppContainer` |
| `domain` sem `android.*` | `PersonName` usa `java.text.Normalizer` |

## 7. Riscos técnicos

**Cards abertos que tocam o módulo:**
- `cards/2026-12-18-follow-ups-registered-people-list.md`:
  1. confirmação aberta durante uma troca de idioma pelo sistema mantém o idioma antigo;
  2. erro na exclusão reaproveita `RegisterEvent.Error` e sacode `etName` (confirmado em `RegisterPersonActivity.kt:76-79`);
  3. a lista é reconstruída duas vezes por emissão, porque há dois coletores (`:66-67`);
  4. acessibilidade: o foco do TalkBack volta ao topo depois de `removeAllViews`, e `btnShowRegistered` não tem `stateDescription`;
  5. o evento `Deleted` se perde com a tela parada, porque o `SharedFlow` não tem replay.
- `cards/2026-12-17-follow-ups-accent-insensitive-names.md`:
  - item 1: `\p{Mn}` funde nomes em escritas não latinas;
  - item 2: um nome só de marcas combinantes passa, porque `RegisterPerson` valida só `display`, e a pessoa entra com chave vazia;
  - item 3: espaços Unicode raros (U+2009, U+202F, U+3000, U+200B) não colapsam;
  - itens 4 a 7: migração e `DEFAULT ''`.
- `cards/2026-12-17-follow-ups-do-senior-review-bill-split-v1.md`:
  - item 1: erro de leitura vira lista vazia (`participants`, `registeredNames` e `suggestNames` engolem `SQLException`);
  - item 14 (R2-2): o dropdown pode piscar sugestões antigas;
  - item 16 (CR-2): a coluna `name` mantém `COLLATE NOCASE`, que só vale em ASCII. A unicidade real já vem de `nameKey`.
- `cards/2026-12-17-follow-ups-seamless-language.md` item 3: o dropdown abria sozinho depois do redesenho. Foi tratado por `shownSuggestions` (RP-11).
- `cards/2026-12-18-follow-ups-split-history.md` item 4: retomar devolve às sugestões alguém excluído entre ciclos. É uma regra assumida.
- `cards/2026-12-18-follow-ups-input-safety.md`:
  - item 1: o chip da área de transferência do teclado não é bloqueado;
  - item 2: não há teste de colar abaixo do API 31.

**Observações desta leitura (sem card):**
- **Mapeamento amplo de `SQLiteConstraintException`:** qualquer violação de restrição dentro de `registerForSplit` vira `PERSON_ALREADY_REGISTERED`. Isso inclui um `splitId` NULL no `auditLog` se não houver rateio ativo. O invariante "exatamente um ativo" torna o caso improvável, mas a mensagem ficaria errada.
- **Conversão sem linha própria no log:** a mudança das despesas da pessoa para compartilhadas não ganha linha de log. Só `PERSON_REMOVED` é gravado, e o histórico não mostra quais despesas mudaram.
- **Exclusão fora do rateio:** `delete` de um nome que só existe em `allPeople` apaga a linha sem log. Hoje a UI não chega a esse caminho, porque só lista `peopleToSplit`.
- **Nome sem limite de tamanho:** `etName` não tem `maxLength`, e o domínio não valida o comprimento do nome.

## 8. Aderência ao estado atual

| Fonte | O que diz | Código | Situação |
|---|---|---|---|
| `modules/people.md` (seção "Lista e exclusão") | "lista de `allPeople` por `nameKey`" | `registeredNames()` lê `peopleToSplit` (`Daos.kt:113-116`) | **Divergente**: o doc do módulo ficou desatualizado. A mudança veio do SDD split-history ("a lista pessoas cadastradas passa a mostrar só quem está no rateio atual"; HS-17 ajusta RP-01). Constituição v5 e código concordam |
| SDD registered-people-list §2/§3 e RP-01 | `registeredNames()` = `allPeople ORDER BY nameKey` | idem acima | **Superado** pelo SDD split-history. O teste RP-01 já cadastra via caso de uso e confere a lista do rateio |
| SDD registered-people-list §3 (`delete`) | UPDATE, DELETE e DELETE, sem log | o código também grava `PERSON_REMOVED` (adicionado pelo split-history) | Aderente à constituição v5 |
| `modules/people.md` | `SuggestNames`: contém, sem acento, ordem pela chave, no máximo 10 | `suggest` com `LIKE`, `ORDER BY nameKey`, `MAX_SUGGESTIONS = 10` | Aderente |
| SDD accent-insensitive-names | `display` e `key`; migração v2 com deduplicação | `PersonName.kt`; `upgradeToVersion2` | Aderente. O item 2 do card (chave vazia) segue aberto |
| SDD input-safety | trava de envio em Cadastrar; colar bloqueado em `etName`; Concluído e Cadastrar compartilham o guarda | `submitting`, `blockPaste`, `guarded` | Aderente |
| `modules/people.md` | não cita `PERSON_REMOVED`/`PERSON_ADDED` no log nem o diálogo próprio | os dois existem | Lacuna de documentação (resolvida neste documento) |
| Constituição: literal de dimensão proibido em layout | — | `activity_register_person.xml` tem `72dp`, `24dp`, `32dp`, `16dp`, `4dp` literais | **Divergente** com o invariante de dimensões |

## 9. Testes que cobrem o módulo

| Arquivo | CAs |
|---|---|
| `domain/PersonNameTest.kt` | AN CA-01 (`key`), AN CA-02 (`display`) |
| `data/PeopleTest.kt` | CA-08, CA-09, CA-10, CA-11, CA-12 |
| `data/AccentInsensitiveNamesTest.kt` | AN CA-03, AN CA-04, AN CA-05, AN CA-06 e CA-07, AN CA-08 (migração v1 → v2), AN CA-09 |
| `data/RegisteredPeopleTest.kt` | RP-01, RP-02, RP-13, RP-14, RP-19, RP-20, RP-21 |
| `data/SplitHistoryTest.kt` | HS-02 (log PERSON_ADDED/REMOVED), HS-04 (sugestões mantidas no novo rateio), HS-18 (falha do log desfaz o cadastro), HS-20 (retomar devolve a pessoa às sugestões) |
| `data/IdempotencyTest.kt` | IS-10 (cadastrar de novo e excluir ausente sem segundo efeito) |
| `ui/ViewModelsTest.kt` | CA-26, CA-35, RP-03, RP-04, RP-05, RP-15, IS-06 |
| `ui/RegisteredPeopleScreenTest.kt` | RP-06, RP-07, RP-08, RP-09, RP-10, RP-11, RP-12, RP-16, RP-17, RP-22, RP-23 |
| `ui/ScreensTest.kt` | CA-31 (`AutoCompleteTextView` threshold 1), CA-45 (`PassThroughAdapter` não filtra) |
| `ui/InputSafetyScreensTest.kt` | IS-05 (toque duplo na lista), IS-07 (colar no nome), IS-13 (confirmação dupla no `DeletePersonDialog`), IS-15 (Concluído e Cadastrar compartilham o guarda) |
| `ui/SeamlessLanguageTest.kt` | LC-05 (nome digitado sobrevive à troca de idioma) |
| `ui/TapOutsideKeyboardTest.kt` | KB-04 (toque fora fecha o teclado no cadastro) |

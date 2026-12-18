# Documentação do módulo split (Ratear Conta)

> Metadados: rito !doc · gerado em 2026-12-18 · base: constitution v5 · fontes: `SYSTEM-CONTEXT/constitution.md`, `SYSTEM-CONTEXT/PROJECT.md`, `SYSTEM-CONTEXT/modules/split.md`, `SYSTEM-CONTEXT/modules/split/sdd/IMPLEMENTED_rate-label.md`, `SYSTEM-CONTEXT/modules/split/sdd/IMPLEMENTED_share-breakdown.md`, `SYSTEM-CONTEXT/modules/app/sdd/IMPLEMENTED_bill-split-v1.md`, `SYSTEM-CONTEXT/modules/history/sdd/IMPLEMENTED_split-history.md`, `SYSTEM-CONTEXT/cards/*.md`, `app/src/main/java/br/com/trevisansystems/billsplit/domain/{SplitCalculator,ShareBreakdown,CurrencyConverter,RateText,Models,Repositories,History}.kt`, `domain/usecase/UseCases.kt`, `data/dao/Daos.kt`, `data/db/BillSplitDbHelper.kt`, `data/repository/Repositories.kt`, `data/rates/Rates.kt`, `di/AppContainer.kt`, `ui/split/SplitActivity.kt`, `ui/split/SplitViewModel.kt`, `ui/ConfirmDialog.kt`, `ui/motion/MotionActivity.kt`, `res/layout/{activity_split,item_share_row,item_audit_line}.xml`, `res/values/strings.xml`, `AndroidManifest.xml`, testes em `app/src/test/java/br/com/trevisansystems/billsplit/`

## 1. Visão geral

A tela **Ratear Conta** mostra, numa lista, quanto cada pessoa do rateio ativo deve pagar e o total da mesa. É a resposta à **Q4** do enunciado (lista com o valor devido por pessoa; despesas compartilhadas divididas por todos, despesas específicas cobradas só de quem consumiu).

O que a pessoa usuária faz nesta tela:
- vê a lista "Nome – valor" (RecyclerView) e o total, na moeda escolhida em Configurações;
- quando alguma despesa foi lançada em outra moeda, vê no rodapé a cotação usada ("Cotação usada: US$ 1 = R$ 5,7361 · 17/12/2026 09:05");
- toca no nome de uma pessoa para abrir o **detalhamento** do valor (parte de cada compartilhada, despesas só dela, conversão e ajuste de centavos); só uma pessoa fica aberta por vez;
- toca em **Fazer novo rateio**, confirma num diálogo, e o rateio atual vai para o histórico; a tela fecha e volta ao menu.

## 2. Descrição técnica detalhada

### 2.1 Classes

| Camada | Classe | Papel |
|---|---|---|
| ui | `ui/split/SplitActivity.kt` | Tela (`MotionActivity`). Renderiza estado, lista, rodapé da cotação, detalhamento e o botão `btnNewSplit` |
| ui | `ui/split/SplitViewModel.kt` | `SplitState` (`Loading`/`Empty`/`Error`/`Ready`), `expandedId`, evento `SplitEvent.NewSplitStarted` |
| ui | `ui/ConfirmDialog.kt` | Diálogo brutalista genérico usado para confirmar o novo rateio |
| domain | `domain/usecase/UseCases.kt` → `CalculateSplit` (linhas 108-139), `StartNewSplit` (69-71) | Orquestram cálculo e arquivamento |
| domain | `domain/SplitCalculator.kt` | Divisão em centavos |
| domain | `domain/ShareBreakdown.kt` | Composição do valor de cada pessoa (`ShareItem`) |
| domain | `domain/CurrencyConverter.kt` | Conversão BRL↔USD em aritmética inteira |
| domain | `domain/RateText.kt` | Texto do valor e da data da cotação |
| data | `PersonRepositoryImpl.participants`, `ExpenseRepositoryImpl.all`, `ExchangeRateRepositoryImpl.todayRate`, `SplitHistoryRepositoryImpl.startNew` | Leitura do rateio ativo, cotação e arquivamento |
| di | `di/AppContainer.kt:65,71` | `calculateSplit()` e `startNewSplit()` |

`SplitActivity` cria o ViewModel com `SplitViewModel(createSavedStateHandle(), container.calculateSplit(), container.startNewSplit())` (`SplitActivity.kt:32-34`); não toca em banco, preferências nem rede.

### 2.2 Regras de cálculo

**Dinheiro em centavos.** Todo valor é `Long` em centavos (`Expense.amountCents`, `Share.amountCents`, `ShareItem.amountCents`). A cotação é guardada em micro-unidades (`ExchangeRate.brlPerUsdMicros`, `Models.kt:19`).

**Conversão despesa a despesa, antes do rateio** (`UseCases.kt:116-137`):
1. lê a moeda de exibição (`settings.currency()`) e os participantes (`peopleToSplit ORDER BY _id`, `Daos.kt:118-121`);
2. sem participantes, devolve `SplitResult` vazio (vira `Empty`);
3. só pede a cotação se alguma despesa estiver em moeda diferente da exibida (`UseCases.kt:123`); falha da cotação vira `Outcome.Failure` (`RATE_UNAVAILABLE`);
4. converte cada despesa com `CurrencyConverter.convert` (`CurrencyConverter.kt:8-15`): USD→BRL `(cents * micros + 500_000) / 1_000_000`; BRL→USD `(cents * 1_000_000 * 2 + micros) / (micros * 2)`, ambos arredondando meio-para-cima, sem ponto flutuante;
5. guarda o valor original das convertidas em `originals` (`OriginalAmount`), usado só no detalhamento.

**Divisão e sobra pelo total** (`SplitCalculator.kt:10-27`):
- `sharedTotal` = soma das compartilhadas já convertidas; `base = sharedTotal / n`; `leftover = sharedTotal % n`;
- as `leftover` primeiras pessoas, na ordem de cadastro (`_id`), recebem 1 centavo a mais;
- despesas específicas somam integralmente ao pagador; pagador fora da lista lança `IllegalArgumentException` (`require`, linha 14);
- a soma dos `Share` é exatamente a soma das despesas convertidas.

**Detalhamento** (`ShareBreakdown.kt:39-63`):
- despesas ordenadas por `id` (ordem de lançamento);
- compartilhada vira `SharedPart(total, pessoas, total / pessoas)`: divisão inteira, sem o centavo de sobra, inclusive quando a parte é 0;
- específica da pessoa vira `OwnExpense` com valor integral;
- por último, `RoundingAdjustment = (base + centavo extra da pessoa) − soma das partes inteiras`; só aparece se for maior que zero; valor negativo dispara `check` (linha 60), o que denunciaria quebra do invariante;
- como o ajuste vem do **total** compartilhado, e não despesa a despesa, os itens de cada pessoa somam exatamente o `Share` dela.

### 2.3 Tabelas lidas e escritas

O cálculo só **lê** o rateio ativo:
- `peopleToSplit(_id, name, nameKey)`: participantes, ordenados por `_id`;
- `expenses(_id, amountCents, currency, shared, payerId, requestId, description)`: despesas do rateio ativo (`Daos.kt:198-216`). `description` (schema v5) é levada até o `ShareItem`.

O botão **Fazer novo rateio** escreve, numa única transação de `SplitDao.startNew` (`Daos.kt:274-281`), em `splits`, `splitPeople`, `splitExpenses`, `auditLog`, `peopleToSplit` e `expenses`. O detalhe está em `documentation/history.md`; o resumo:
- se o ativo está vazio (sem pessoas e sem despesas), nada acontece (`Daos.kt:276`);
- senão, `archiveActive` (`Daos.kt:319-345`) apaga a foto antiga do ativo, copia `peopleToSplit` para `splitPeople` (`position` = `_id`) e `expenses` para `splitExpenses` (pagador por `nameKey`), grava `SPLIT_ARCHIVED`, marca `active = 0` e esvazia `expenses` e `peopleToSplit`;
- insere o novo `splits(startedAt, active = 1)` e grava `SPLIT_STARTED`;
- `allPeople` não é tocada (sugestões continuam).

### 2.4 Estado e eventos

- `state: StateFlow<SplitState>` (`SplitViewModel.kt:49-50`). `load()` (66-90) emite `Loading` e depois `Error(error)`, `Empty` (sem `shares`) ou `Ready(rows, formattedTotal, rate)`. `ShareRow` traz `name`, `formattedAmount`, `personId`, `items` e `currency` (23-29).
- `expandedId: StateFlow<Long?>` (52-61): pessoa aberta, salva no `SavedStateHandle` com a chave `expandedPerson` (`-1` = nenhuma). Sobrevive a rotação e morte de processo.
- `events: SharedFlow<SplitEvent>` (63-64, `extraBufferCapacity = 4`, sem replay): `NewSplitStarted` quando `startNew()` dá certo. Em falha, `startNew()` põe `state = Error(STORAGE_FAILURE)` (97).
- `load()` é chamado em todo `onStart` (`SplitActivity.kt:91-94`), não no `init`.
- A Activity coleta com `observeWhileStarted` (`MotionActivity.kt:76-78`), que é refeito a cada `renderScreen()`, inclusive na troca de idioma (`configChanges="locale|layoutDirection"`, `AndroidManifest.xml:36-37`).
- A cascata (`R.anim.layout_cascade`) roda só para um `Ready` novo e com animações ligadas: `state !== animatedState && Motion.enabled(...)` (`SplitActivity.kt:76-80`). O re-render da troca de idioma não repete a cascata; voltar à tela (`onStart`) gera um `Ready` novo e repete.

### 2.5 UI

- `activity_split.xml`: `panelTotal` (`tvTotal`, `tvRateInfo`), `tvState`, `rvShares`, `btnNewSplit`, `btnBack`, `shards`.
- `item_share_row.xml`: cabeçalho clicável `shareHeader` (`strip`, `tvName`, `tvAmount`) e `llBreakdown`, onde cada linha é um `item_audit_line` inflado.
- `ShareAdapter` (`SplitActivity.kt:114-167`) é um adapter simples (sem diff assíncrono). `setExpanded` só re-vincula as linhas que abrem ou fecham, para o TalkBack manter o foco (127-135). O cabeçalho anuncia `stateDescription` aberto/fechado e troca o rótulo da ação de clique (151-157).
- Textos do detalhamento (`SplitActivity.kt:97-111`, `strings.xml:108-112`): `split_item_shared` ("Compartilhada: %1$s ÷ %2$d = %3$s"), `split_item_own` ("Só sua: %1$s"), `split_item_described` ("descrição — item"), `split_amount_converted` (original → convertido), `split_item_rounding` ("Ajuste de centavos da divisão: + %1$s") e `split_item_nothing` ("Nada a pagar neste rateio.").
- Rodapé da cotação: `split_rate_info` com `RateText.brlPerUsd(rate)` (4 casas, HALF_UP, vírgula) e `RateText.quotedAt(raw, rate_date_pattern, locale)`; data que não se consegue interpretar é exibida como veio (`RateText.kt:21-29`).
- Todos os toques passam por `onSafeClick` (guarda de `click_guard_ms`, `MotionActivity.kt:55-57`).

## 3. Fluxos

**Caminho feliz: ver o rateio.** Menu → Ratear Conta → `onStart` → `load()` → `Loading` → `CalculateSplit` → `Ready` → lista "Nome – valor", total e, se houve conversão, rodapé da cotação.

**Rateio sem participantes.** `participants()` vazio → `SplitResult(target, emptyList(), null)` → `Empty` → `tvState = split_empty`; painel e lista ficam ocultos.

**Erro de cotação.** Despesa em outra moeda, sem cache e sem rede → `todayRate()` falha → `Error(RATE_UNAVAILABLE)` → `tvState` mostra a mensagem do erro (`messageRes()`).

**Erro de leitura do banco.** `participants()`/`all()` capturam `SQLException` e devolvem lista vazia (`data/repository/Repositories.kt:38-42,75-79`): o usuário vê `Empty` ou valores incompletos, **não** um erro (card 1 do senior review do bill-split-v1).

**Detalhamento por pessoa.** Tocar no cabeçalho → `viewModel.toggle(personId)` → `expandedId` muda e vai para o `SavedStateHandle` → `adapter.setExpanded` → `llBreakdown` visível com as linhas na ordem de lançamento e o ajuste por último; pessoa sem itens mostra "Nada a pagar neste rateio.". Tocar de novo fecha; tocar em outra pessoa fecha a anterior.

**Novo rateio.** `btnNewSplit` → `ConfirmDialog` com `split_new_message` → Cancelar: nada muda. Confirmar → resultado `newSplit` → `viewModel.startNew()` → `StartNewSplit` → `Success` → `NewSplitStarted` → `navigateBack()` (transição BACK, volta ao menu). Com o ativo vazio, `startNew` é no-op e devolve `Success`: a tela também volta ao menu.

**Erro no novo rateio.** `SQLException` na transação → rollback → `Failure(STORAGE_FAILURE)` → `state = Error`; a lista some até o próximo `onStart`.

**Retomar** não acontece nesta tela (fica em Histórico), mas muda o que esta tela mostra no próximo `onStart`.

## 4. Diagramas

### 4.1 Fluxograma: carregamento do rateio

```mermaid
flowchart TD
  A["onStart chama load()"] --> B["state = Loading"]
  B --> C["CalculateSplit: lê moeda e participantes"]
  C --> D{"Há participantes?"}
  D -- "não" --> E["SplitState.Empty"]
  D -- "sim" --> F["Lê despesas do rateio ativo"]
  F --> G{"Alguma despesa em outra moeda?"}
  G -- "não" --> J["Converte cada despesa (identidade)"]
  G -- "sim" --> H["todayRate()"]
  H --> I{"Cotação disponível?"}
  I -- "não" --> K["SplitState.Error(RATE_UNAVAILABLE)"]
  I -- "sim" --> J2["Converte despesa a despesa e guarda o original"]
  J --> L["SplitCalculator.split"]
  J2 --> L
  L --> M["ShareBreakdown.of"]
  M --> N["SplitState.Ready: linhas, total e cotação"]
```

### 4.2 Fluxograma: detalhamento e novo rateio

```mermaid
flowchart TD
  A["Toque no cabeçalho da pessoa"] --> B{"Guarda de toque aceita?"}
  B -- "não" --> Z["Ignora"]
  B -- "sim" --> C["toggle(personId)"]
  C --> D{"Já estava aberta?"}
  D -- "sim" --> E["expandedId = null"]
  D -- "não" --> F["expandedId = personId"]
  E --> G["SavedStateHandle: expandedPerson"]
  F --> G
  G --> H{"Pessoa tem itens?"}
  H -- "não" --> I["Nada a pagar neste rateio."]
  H -- "sim" --> J["Partes, despesas próprias e ajuste por último"]
  N["Toque em Fazer novo rateio"] --> O["ConfirmDialog com split_new_message"]
  O -- "Cancelar" --> P["Nada muda"]
  O -- "Confirmar" --> Q["startNew()"]
  Q --> R{"Outcome"}
  R -- "Success" --> S["NewSplitStarted: navigateBack para o menu"]
  R -- "Failure" --> T["SplitState.Error(STORAGE_FAILURE)"]
```

### 4.3 Sequência: cálculo com conversão

```mermaid
sequenceDiagram
  participant A as SplitActivity
  participant VM as SplitViewModel
  participant UC as CalculateSplit
  participant P as PersonRepository
  participant E as ExpenseRepository
  participant R as ExchangeRateRepository
  A->>VM: load() no onStart
  VM->>VM: state = Loading
  VM->>UC: invoke()
  UC->>P: participants()
  P-->>UC: pessoas ordenadas por _id
  UC->>E: all()
  E-->>UC: despesas com moeda de lançamento
  UC->>R: todayRate() se houver moeda diferente
  R-->>UC: Outcome com ExchangeRate
  UC->>UC: CurrencyConverter.convert em cada despesa
  UC->>UC: SplitCalculator.split e ShareBreakdown.of
  UC-->>VM: Success com SplitResult
  VM->>VM: state = Ready com ShareRow e total
  VM-->>A: StateFlow emite Ready
  A->>A: lista, total e rodapé com RateText
```

### 4.4 Sequência: fazer novo rateio

```mermaid
sequenceDiagram
  participant U as Pessoa
  participant A as SplitActivity
  participant D as ConfirmDialog
  participant VM as SplitViewModel
  participant UC as StartNewSplit
  participant DAO as SplitDao
  participant DB as SQLite
  U->>A: toca Fazer novo rateio
  A->>D: show com split_new_message
  U->>D: Confirmar
  D-->>A: fragment result newSplit
  A->>VM: startNew()
  VM->>UC: invoke()
  UC->>DAO: startNew()
  DAO->>DB: BEGIN TRANSACTION
  DAO->>DB: archiveActive copia para splitPeople e splitExpenses
  DAO->>DB: auditLog SPLIT_ARCHIVED e active = 0
  DAO->>DB: apaga expenses e peopleToSplit
  DAO->>DB: novo split ativo e auditLog SPLIT_STARTED
  DAO->>DB: COMMIT
  UC-->>VM: Success
  VM-->>A: evento NewSplitStarted
  A->>A: navigateBack com transição BACK
```

## 5. Integrações

- **people**: participantes vêm de `peopleToSplit` (`PersonRepository.participants`); a ordem de cadastro (`_id`) decide quem recebe o centavo de sobra. Excluir uma pessoa transforma as despesas específicas dela em compartilhadas (`Daos.kt:98-102`), mudando o rateio no próximo `onStart`.
- **expenses**: despesas vêm de `expenses` (`ExpenseRepository.all`), com moeda e descrição de lançamento; desfazer despesa tira o item do cálculo.
- **exchange-rate**: `ExchangeRateRepository.todayRate()` (cache diário em SharedPreferences `exchange_rate`, rede AwesomeAPI fora da main thread, fallback para a última cotação). O split só chama quando há conversão.
- **settings**: `SettingsRepository.currency()` define a moeda de exibição a cada `load()`.
- **history**: `StartNewSplit` usa `SplitHistoryRepository.startNew()`; o histórico mostra o rateio arquivado. O padrão visual da linha expansível veio do histórico (SDD share-breakdown).
- **motion**: `MotionActivity` (transições FORWARD/BACK, re-render no lugar na troca de idioma, guarda de toque, shards).
- **persistence**: leitura de `peopleToSplit`/`expenses`; escrita em `splits`, `splitPeople`, `splitExpenses`, `auditLog` via `SplitDao`.

## 6. Invariantes (constituição v5, verificados no código)

| Invariante | Evidência |
|---|---|
| Dinheiro é `Long` em centavos; nunca `Double`/`Float` | `Models.kt:7-19`; `CurrencyConverter.kt` só usa `Long`; `RateText.brlPerUsd` usa `BigDecimal` só para texto |
| Soma exibida = soma das despesas (sobra distribuída) | `SplitCalculator.kt:17-26`; testes CA-04, CA-05, SB-03 |
| Compartilhada dividida por todos de `peopleToSplit`; específica só para quem consumiu | `SplitCalculator.kt:17-25` |
| Detalhamento soma exatamente o valor; sobra vem do total compartilhado | `ShareBreakdown.kt:44-61`; SB-02, SB-03 |
| Conversão só na exibição, despesa a despesa, antes do rateio | `UseCases.kt:129-136`; SB-04, CA-23 |
| Novo rateio só depois de confirmação brutalista | `SplitActivity.kt:43-46`; HS-13 |
| Ação que muda o rateio grava `auditLog` na mesma transação | `Daos.kt:274-281` (`inTransaction`); HS-08 |
| `domain` sem `android.*` | `SplitCalculator`, `ShareBreakdown`, `CurrencyConverter`, `RateText` importam só `java.*` |
| Activity só fala com o ViewModel; casos de uso criados no `AppContainer` | `SplitActivity.kt:32-34`; `AppContainer.kt:65,71` |
| Banco e rede fora da main thread | `CalculateSplit` e `StartNewSplit` usam `withContext(dispatcher)` = `Dispatchers.IO` (`AppContainer.kt:43`) |
| Estado sobrevive a rotação e troca de idioma | `expandedId` no `SavedStateHandle`; re-render no lugar; SB-05, SB-08, LC-04 |
| RecyclerView no rateio (componente do enunciado) | `rvShares`; CA-30 |

## 7. Riscos técnicos

1. **Erro de leitura vira rateio vazio ou zerado** — `participants()`/`all()` devolvem lista vazia em `SQLException`; a tela mostra `Empty` ou valores errados em vez de erro. Conflita com o invariante de `Outcome<T>` para operações que podem falhar. Card `2026-12-17-follow-ups-do-senior-review-bill-split-v1.md`, item 1.
2. **Recarga em todo `onStart`** — pisca "Carregando" e repete a cascata ao voltar da Home. Cards `2026-12-18-follow-ups-share-breakdown.md`, item 1, e bill-split-v1, item 4 (`load()` não cancela o anterior: dois `onStart` seguidos podem buscar a cotação em paralelo).
3. **Evento perdido** — `NewSplitStarted` é `SharedFlow` sem replay; se a Activity parar entre a confirmação e a emissão, o rateio é arquivado mas a tela não volta ao menu. Cards bill-split-v1, item 5, e `2026-12-17-follow-ups-seamless-language.md`, item 4.
4. **Falha no novo rateio apaga a lista da tela** — `startNew()` com `Failure` põe `state = Error`, escondendo as linhas até o próximo `onStart` (`SplitViewModel.kt:97`). Os dados continuam no banco.
5. **Confirmação com texto resolvido** — `ConfirmDialog` guarda a string já traduzida; se o sistema trocar o idioma com o diálogo aberto, o texto fica no idioma antigo. Card `2026-12-18-follow-ups-split-history.md`, item 2.
6. **Cabeçalho expansível sem fundo de pressionado.** Card share-breakdown, item 2.
7. **Cotação** — sem teto de sanidade para `bid`; rótulo com `create_date` vazia; cotação de cache antigo não é sinalizada. Card bill-split-v1, item 6. Sem certificate pinning (item 11, risco baixo).
8. **Exceções de domínio fora de `Outcome`** — `require` em `SplitCalculator` e `check` em `ShareBreakdown` lançariam exceção não capturada em `CalculateSplit`. Hoje são inalcançáveis: a FK de `expenses.payerId` e a exclusão de pessoa, que vira a despesa compartilhada, impedem pagador fora da lista.
9. **Guarda de toque compartilhado** — dois controles diferentes tocados em menos de 600 ms: o segundo é ignorado em silêncio. Card `2026-12-18-follow-ups-input-safety.md`, item 4.

## 8. Aderência ao estado atual

| Fonte | Diz | Código | Situação |
|---|---|---|---|
| `modules/split.md` (cabeçalho) | base constitution v3, SDD `modules/app/sdd/bill-split-v1.md` v3 | constituição está na v5; SDD se chama `IMPLEMENTED_bill-split-v1.md` | **Desatualizado** (metadados); linha `atualizado` acrescentada neste rito |
| `modules/split.md` | `SplitViewModel` (Loading/Empty/Error/Ready) e RecyclerView "Nome - valor" | Confere; também há `expandedId`, `SavedStateHandle` e o evento `NewSplitStarted` | Parcial: não cita o botão "Fazer novo rateio" nem o evento |
| `modules/split.md` | "resto de centavos aos primeiros; soma exata" | `SplitCalculator.kt:18-24` | Confere |
| SDD rate-label | `Ready.rate: ExchangeRate?`; formatação na Activity | `SplitViewModel.kt:35`, `SplitActivity.kt:69-74` | Confere |
| SDD share-breakdown | `ShareRow(personId, name, formattedAmount, items, currency)` | `ShareRow(name, formattedAmount, personId, items, currency)` | Só a ordem dos parâmetros difere |
| SDD share-breakdown | `SharedPart`/`OwnExpense` com `original: Money?` | `original: OriginalAmount?` | O próprio SDD esclarece "`Money?` = `OriginalAmount?`"; confere |
| SDD share-breakdown | parte aparece mesmo quando é R$ 0,00 | `ShareBreakdown.kt:50-52` não filtra zeros | Confere |
| SDD bill-split-v1 CA-27/CA-34 | `rateQuotedAt` | campo virou `rate` (RL-05) | Superado pelo SDD rate-label; SDD original não foi reescrito |
| SDD split-history | após confirmar, Ratear Conta fecha com BACK e cai no menu | `SplitActivity.kt:56` | Confere. O `sequenceDiagram` do SDD ainda termina em "Estado vazio" (texto da v2) |
| Constituição | "Toda operação de repositório que pode falhar retorna `Outcome<T>`" | `participants()`/`all()` retornam `List` e engolem `SQLException` | **Divergência** conhecida (risco 1) |

## 9. Testes que cobrem o módulo

| Arquivo | IDs |
|---|---|
| `app/src/test/java/br/com/trevisansystems/billsplit/domain/SplitCalculatorTest.kt` | CA-04, CA-05, CA-06 |
| `domain/CurrencyConverterTest.kt` | CA-07 |
| `domain/ShareBreakdownTest.kt` | SB-01, SB-02, SB-03 |
| `domain/RateTextTest.kt` | RL-01, RL-02 |
| `data/CalculateSplitTest.kt` | CA-22, CA-23, CA-24 |
| `ui/ViewModelsTest.kt` | CA-27, CA-34 (com RL-03), HS-09, SB-04, SB-05 |
| `ui/ScreensTest.kt` | CA-30 |
| `ui/SplitHistoryScreensTest.kt` | HS-13, SB-06, SB-07, SB-08, SB-10 |
| `ui/SeamlessLanguageTest.kt` | LC-04 (linhas e cascata na troca de idioma), RL-04 |
| `ui/InputSafetyScreensTest.kt` | IS-13 (duplo toque no confirmar do `ConfirmDialog`, aberto sobre a `SplitActivity`) |
| `data/IdempotencyTest.kt` | IS-10 (`StartNewSplit` repetido não tem segundo efeito) |

# Módulo expenses — documentação técnica

> Metadados: rito !doc · gerado em 2026-12-18 · base: constitution v5 · fontes: `SYSTEM-CONTEXT/constitution.md`, `SYSTEM-CONTEXT/PROJECT.md`, `SYSTEM-CONTEXT/modules/expenses.md`, `SYSTEM-CONTEXT/modules/expenses/sdd/IMPLEMENTED_amount-mask.md`, `SYSTEM-CONTEXT/modules/expenses/sdd/IMPLEMENTED_expense-description.md`, `SYSTEM-CONTEXT/modules/app/sdd/IMPLEMENTED_bill-split-v1.md`, `SYSTEM-CONTEXT/modules/history/sdd/IMPLEMENTED_split-history.md`, `SYSTEM-CONTEXT/modules/motion/sdd/IMPLEMENTED_input-safety.md`, `SYSTEM-CONTEXT/modules/people/sdd/IMPLEMENTED_registered-people-list.md`, `SYSTEM-CONTEXT/cards/*.md`, `ui/expense/AddExpenseActivity.kt`, `ui/expense/AddExpenseViewModel.kt`, `ui/ConfirmDialog.kt`, `ui/UiSupport.kt`, `ui/ClickGuard.kt`, `ui/motion/MotionActivity.kt`, `domain/AmountMask.kt`, `domain/Money.kt`, `domain/ExpenseDescription.kt`, `domain/Models.kt`, `domain/History.kt`, `domain/Repositories.kt`, `domain/usecase/UseCases.kt`, `data/repository/Repositories.kt`, `data/dao/Daos.kt`, `data/db/BillSplitDbHelper.kt`, `di/AppContainer.kt`, `res/layout/activity_add_expense.xml`, `res/layout/item_expense_line.xml`, `res/values/strings.xml`, `res/values/integers.xml`, testes listados na seção 9

Caminhos de código relativos a `app/src/main/java/br/com/trevisansystems/billsplit/`; testes relativos a `app/src/test/java/br/com/trevisansystems/billsplit/`.

## 1. Visão geral

Na tela "Lançar despesa", o usuário:
- digita o **Valor** com máscara de centavos na moeda atual (BRL "4,50" ou USD "4.50");
- escreve uma **Descrição (opcional)** de até 140 caracteres, como numa transferência Pix;
- marca **Despesa Compartilhada** (`CheckBox`), que desabilita o Spinner, ou escolhe **Quem Paga** (`Spinner`);
- toca **Adicionar Despesa**;
- vê a lista "Despesas lançadas:" do rateio ativo, em que cada linha tem um X para **desfazer** a despesa, depois de confirmar.

Atende à **Q3** do enunciado: lançamento de despesa com `CheckBox` "Despesa Compartilhada" e `Spinner` "Quem Paga", persistido na tabela `expenses` (a tradução de Despesas). Desfazer e descrição são extras, vindos dos SDDs split-history e expense-description.

## 2. Descrição técnica detalhada

### Camada ui

**`AddExpenseActivity`** (`ui/expense/AddExpenseActivity.kt`) estende `MotionActivity`.
- **Factory** (`:31-40`): `AddExpenseViewModel(createSavedStateHandle(), container.addExpense(), container.listParticipants(), container.getCurrency(), container.listExpenseLines(), container.undoExpense())`.
- **`renderScreen()`** (`:45-133`) liga os controles:
  - **`spPayer`:** um `ArrayAdapter` com `item_choice`. `onItemSelected` chama `viewModel.onPayerSelected(people[pos].id)`, e `onNothingSelected` chama `onPayerSelected(null)`.
  - **Colar bloqueado:** `etAmount.blockPaste()` e `etDescription.blockPaste()`.
  - **`etDescription`:** `doAfterTextChanged` chama `onDescriptionChanged`.
  - **`etAmount`:** `doAfterTextChanged` chama `onAmountChanged`, que devolve o texto mascarado. Se ele for diferente do digitado, `showAmount` reescreve o campo com o cursor no fim.
  - **`cbShared`:** muda `onSharedChanged`.
  - **`btnAdd`:** `onSafeClick` chama `viewModel.add()`.
  - **Desfazer:** `setFragmentResultListener("undoExpense")` chama `viewModel.undo(payload)`.
- **Coletores:**
  - `amount`, `description` e `shared` sincronizam os campos;
  - `payerEnabled` controla `spPayer.isEnabled` e alterna o rótulo entre `expense_payer_label` e `expense_payer_ignored`;
  - `currency` define o símbolo (`tvCurrency`) e o hint ("0,00" ou "0.00");
  - `participants` preenche o Spinner, mostra `tvNoPeople` quando não há ninguém e restaura a seleção pelo `payerId`;
  - `expenses` chama `showExpenses`;
  - `events` trata `Added`, `Undone` e `Error`.
- **Feedback de erro** (`:114-128`):
  - `DESCRIPTION_TOO_LONG` formata a mensagem com `ExpenseDescription.MAX_LENGTH`;
  - o `Motion.shake` vai para `spPayer` (`PAYER_REQUIRED`), `etDescription` (`DESCRIPTION_TOO_LONG`) ou `etAmount` (os demais).
- **`showExpenses`** (`:142-164`) monta cada linha:
  - texto `expense_line_shared` ("%1$s · compartilhada") ou `expense_line_paid` ("%1$s · paga por %2$s");
  - quando há descrição, `expense_line_described` acrescenta " — descrição";
  - faixa de cor alternada;
  - `btnUndo.onSafeClick` chama `ConfirmDialog.show(..., expense_undo_message, expense_undo_confirm, "undoExpense", line.id)`.
- **`onStart()`** chama `viewModel.load()` (`:171-174`).

**`AddExpenseViewModel`** (`ui/expense/AddExpenseViewModel.kt`):

| Membro | Tipo | Origem |
|---|---|---|
| `amount` | `StateFlow<String>` | `SavedStateHandle` `"amount"` (`:56`) |
| `shared` | `StateFlow<Boolean>` | `SavedStateHandle` `"shared"` (`:57`) |
| `description` | `StateFlow<String>` | `SavedStateHandle` `"description"` (`:60`) |
| `payerId` | `StateFlow<Long>` | `SavedStateHandle` `"payerId"`, `NO_PAYER = -1` (`:61`) |
| `requestId` | `String` | `SavedStateHandle` `"requestId"`; cria um UUID se faltar (`:53-54`) |
| `payerEnabled` | `StateFlow<Boolean>` | `shared.map { !it }`, `SharingStarted.Eagerly` (`:64-65`) |
| `participants`, `expenses`, `currency` | `StateFlow` | `MutableStateFlow`, preenchidos em `load()` (`:100-107`) |
| `events` | `SharedFlow<ExpenseEvent>` | `extraBufferCapacity = 8`, sem replay (`:73-74`) |

- **Eventos** (`:29-33`): `ExpenseEvent.Added`, `Undone` e `Error(AppError)`.
- **`changeForm(key, current, next)`** (`:94-98`): grava o novo valor e **troca o `requestId`** sempre que o conteúdo muda. Os setters `onAmountChanged`, `onSharedChanged`, `onPayerSelected` e `onDescriptionChanged` passam por ele.
- **`load()`** é chamado no `init` e em cada `onStart`:
  - relê a moeda;
  - reaplica a máscara, o que troca a chave se os separadores mudarem;
  - recarrega os participantes e as linhas.
- **`add()`** (`:112-132`), com a trava `submitting`:
  - sucesso: limpa `amount` e `description`, gera um novo `requestId`, recarrega as linhas e emite `Added`. `shared` e `payerId` são mantidos;
  - falha: emite `Error` e **mantém** a chave, para que o retry a reuse.
- **`undo(id)`** (`:137-153`), com a trava `undoing`: no sucesso, recarrega as linhas e emite `Undone`.

### Camada domain

- **`AmountMask.apply(raw, currency)`** (`domain/AmountMask.kt`):
  - mantém só os dígitos;
  - remove zeros à esquerda;
  - corta em `MAX_DIGITS = 11`;
  - formata com `Money.formatNumber`.
- **`Money`** (`domain/Money.kt`):
  - `parse(text, currency): Long?` devolve centavos e **null** quando o valor é inválido, zero ou tem mais de 9 dígitos inteiros;
  - `format` mostra "R$ 1.234,56" ou "$1,234.56";
  - `formatNumber` dá o valor sem símbolo.
- **`ExpenseDescription`** (`domain/ExpenseDescription.kt`):
  - `MAX_LENGTH = 140`;
  - `normalize(raw)` colapsa `[\s\p{Z}]+`, faz `trim` e transforma texto em branco em null.
- **Modelos** (`domain/Models.kt`, `domain/History.kt`):
  - `Expense(id, amountCents, currency, shared, payerId, description)`;
  - `ExpenseLine(id, amountCents, currency, shared, payerName, description)`.
- **`AddExpense`** (`domain/usecase/UseCases.kt:82-106`) roda em `withContext(dispatcher)` e valida **nesta ordem**:
  1. `Money.parse(amountText, settings.currency())` null → `INVALID_AMOUNT`;
  2. descrição normalizada com mais de 140 unidades UTF-16 → `DESCRIPTION_TOO_LONG`;
  3. `!shared && payerId == null` → `PAYER_REQUIRED`;
  4. se tudo passar, chama `repo.add(cents, currency, shared, if (shared) null else payerId, requestId, text)`. O pagador é descartado em despesa compartilhada.
- **Outros casos de uso:**
  - `ListExpenseLines` (`:51-53`);
  - `UndoExpense` (`:56-58`);
  - `ListParticipants` (`:78-80`);
  - `GetCurrency` (`:141-143`), que é síncrono e lê SharedPreferences.
- **`AppError`** do módulo, com mensagens pt-BR (`ui/UiSupport.kt:16-24` e `strings.xml`):

| `AppError` | Mensagem |
|---|---|
| `INVALID_AMOUNT` | "Valor inválido. Use, por exemplo, 45,00." |
| `DESCRIPTION_TOO_LONG` | "A descrição pode ter até %1$d caracteres." (com 140) |
| `PAYER_REQUIRED` | "Escolha quem paga, ou marque Despesa Compartilhada." |
| `STORAGE_FAILURE` | "Não foi possível salvar. Tente de novo." |

### Camada data

**`ExpenseRepositoryImpl`** (`data/repository/Repositories.kt:62-93`):
- **`add`:**
  - chama `dao.insert` e devolve `dao.find(id)`, ou seja, **os dados gravados**, não os reenviados;
  - em caso de `SQLiteConstraintException` (corrida na mesma chave), devolve `dao.findByRequest(requestId)`. Se não encontrar, devolve `STORAGE_FAILURE`;
  - outra `SQLException` vira `STORAGE_FAILURE`.
- **Leituras:** `all` e `lines` devolvem `emptyList()` em caso de `SQLException`.
- **`undo`:** uma `SQLException` vira `STORAGE_FAILURE`.

**`ExpenseDao`** (`data/dao/Daos.kt:124-217`):
- **`insert(...)`** (`:130-154`), numa transação:
  - se `requestId` já existe, devolve o `_id` existente **sem gravar nem logar**;
  - senão, faz `insertOrThrow` e grava `auditLog EXPENSE_ADDED` com o nome do pagador, valor, moeda, compartilhada e descrição.
- **`lines()`** (`:164-175`): `expenses LEFT JOIN peopleToSplit` em ordem de `_id`.
- **`undo(id)`** (`:178-190`), numa transação: lê a linha, grava `EXPENSE_UNDONE` com os dados dela e faz o `DELETE`. Um id inexistente não tem efeito.
- **`all()`** (`:198-216`): lida pelo `CalculateSplit`.

**Tabela `expenses`** (`data/db/BillSplitDbHelper.kt`):

| Coluna | Tipo e restrição | Versão |
|---|---|---|
| `_id` | INTEGER PK AUTOINCREMENT | v1 |
| `amountCents` | INTEGER NOT NULL CHECK (> 0) | v1 |
| `currency` | TEXT NOT NULL CHECK IN ('BRL','USD') | v1 |
| `shared` | INTEGER NOT NULL CHECK IN (0,1) | v1 |
| `payerId` | INTEGER REFERENCES `peopleToSplit(_id)`; CHECK (shared = 1 e payerId NULL) ou (shared = 0 e payerId NOT NULL) | v1 |
| `requestId` | TEXT, índice UNIQUE `idx_expenses_requestId` (NULLs podem se repetir) | v4 |
| `description` | TEXT (também em `splitExpenses` e `auditLog`) | v5 |

## 3. Fluxos

**Lançar (caminho feliz):** o usuário digita "4500", e o campo mostra "45,00".
1. Ele marca Compartilhada, e o Spinner fica desabilitado com o rótulo "Quem Paga: (ignorado, todos dividem)".
2. Escreve "Jantar" e toca Adicionar.
3. O `ClickGuard` aceita o toque, e `submitting` passa a true.
4. `AddExpense` valida o valor, a descrição e o pagador.
5. O DAO verifica a chave e grava `INSERT` e `EXPENSE_ADDED` numa transação.
6. O ViewModel limpa o valor e a descrição, troca a chave e recarrega a lista.
7. A tela mostra "Despesa adicionada." e a linha "R$ 45,00 · compartilhada — Jantar".

**Lançar despesa individual:** o Spinner fica habilitado.
- Ao carregar, o Spinner seleciona a primeira pessoa, e `onItemSelected` grava esse `payerId`.
- A despesa é gravada com `shared = 0` e `payerId`.

**Lançar (caminhos de erro):**
- Valor vazio ou zero: `INVALID_AMOUNT`, e o campo de valor sacode.
- Descrição longa (só alcançável sem o `LengthFilter`, por exemplo chamando o caso de uso direto): `DESCRIPTION_TOO_LONG`.
- Despesa individual sem ninguém cadastrado: `PAYER_REQUIRED`, e o Spinner sacode. Nesse caso, `tvNoPeople` mostra "Cadastre pessoas para lançar despesas individuais."
- Falha de gravação ou do log: `STORAGE_FAILURE`, com rollback e a chave mantida.
- Toque duplo: o guarda ou a trava `submitting` deixam passar uma única despesa (CA-42, IS-04).
- Mesmo `requestId` reenviado (processo morto antes de receber o sucesso): o DAO devolve o id existente, e nada é duplicado (IS-08). Se o usuário mudar o formulário, a chave troca, e a nova despesa é gravada (IS-14, DS-09).

**Desfazer:**
1. O usuário toca no X da linha, e o `ConfirmDialog` mostra "Desfazer a despesa {texto}? Ela sai do rateio e continua registrada no Histórico de rateios."
2. Confirmar envia o fragment result com o `line.id`, e `UndoExpense` é chamado.
3. O DAO grava `EXPENSE_UNDONE` e faz o `DELETE` numa transação.
4. A tela recarrega a lista e mostra "Despesa desfeita."

**Desfazer (bordas):**
- Cancelar não tem efeito.
- Id inexistente: `Success` sem efeito (IS-10).
- Falha: `STORAGE_FAILURE`, e o shake cai em `etAmount` (o ramo `else` da Activity).

**Rotação e troca de idioma:** valor, descrição, compartilhada, pagador e chave ficam no `SavedStateHandle` (CA-25, CA-46, LC-03, DS-05).

**Troca de moeda em Configurações:** ao voltar, `onStart` chama `load()`, que reformata o valor com os novos separadores ("12,34" vira "12.34", AM-07) e troca a chave.

## 4. Diagramas

### Fluxograma — lançar despesa

```mermaid
flowchart TD
  A["Toque em Adicionar Despesa"] --> B{"ClickGuard.accept()?"}
  B -- "não" --> Z["Ignorado"]
  B -- "sim" --> C{"submitting?"}
  C -- "sim" --> Z
  C -- "não" --> D["AddExpense: Money.parse(valor, moeda atual)"]
  D --> E{"Valor válido (> 0)?"}
  E -- "não" --> F["INVALID_AMOUNT: shake em etAmount"]
  E -- "sim" --> G["ExpenseDescription.normalize(descrição)"]
  G --> H{"Mais de 140 unidades UTF-16?"}
  H -- "sim" --> I["DESCRIPTION_TOO_LONG: shake em etDescription"]
  H -- "não" --> J{"Não compartilhada e sem pagador?"}
  J -- "sim" --> K["PAYER_REQUIRED: shake em spPayer"]
  J -- "não" --> L["ExpenseDao.insert (transação)"]
  L --> M{"requestId já gravado?"}
  M -- "sim" --> N["Devolve a despesa existente (sem gravar nem logar)"]
  M -- "não" --> O["INSERT expenses + auditLog EXPENSE_ADDED"]
  O --> P{"SQLException?"}
  P -- "sim" --> Q["Rollback + STORAGE_FAILURE (chave mantida)"]
  P -- "não" --> R["Limpa valor e descrição, nova chave, recarrega lista, evento Added"]
  N --> R
```

### Fluxograma — desfazer despesa

```mermaid
flowchart TD
  A["Toque no X da linha"] --> B{"ClickGuard.accept()?"}
  B -- "não" --> Z["Ignorado"]
  B -- "sim" --> C{"ConfirmDialog já aberto?"}
  C -- "sim" --> Z
  C -- "não" --> D["ConfirmDialog: 'Desfazer a despesa ...?'"]
  D --> E{"Desfazer ou Cancelar?"}
  E -- "Cancelar" --> Z
  E -- "Desfazer" --> F["viewModel.undo(line.id)"]
  F --> G{"undoing?"}
  G -- "sim" --> Z
  G -- "não" --> H["ExpenseDao.undo (transação)"]
  H --> I{"Id existe?"}
  I -- "não" --> J["Success sem efeito"]
  I -- "sim" --> K["auditLog EXPENSE_UNDONE + DELETE expenses"]
  K --> L["Recarrega lista + evento Undone"]
  J --> L
```

### Sequência — lançar despesa com idempotência

```mermaid
sequenceDiagram
  actor U as Usuario
  participant A as AddExpenseActivity
  participant VM as AddExpenseViewModel
  participant UC as AddExpense
  participant R as ExpenseRepositoryImpl
  participant D as ExpenseDao
  participant DB as SQLite
  U->>A: digita 4500 e Jantar e marca Compartilhada
  A->>VM: onAmountChanged e onDescriptionChanged e onSharedChanged
  VM->>VM: AmountMask.apply e troca o requestId a cada mudanca
  U->>A: toca Adicionar Despesa
  A->>VM: add()
  VM->>UC: invoke com amount, shared, payer, requestId e description
  UC->>UC: valida valor, descricao e pagador nessa ordem
  UC->>R: add(4500, BRL, true, null, requestId, Jantar)
  R->>D: insert
  D->>DB: BEGIN e SELECT _id WHERE requestId
  DB-->>D: nenhuma linha
  D->>DB: INSERT expenses e INSERT auditLog EXPENSE_ADDED e COMMIT
  D-->>R: id
  R->>D: find(id)
  D-->>R: Expense gravada
  R-->>VM: Outcome.Success
  VM->>VM: limpa amount e description e gera novo requestId
  VM->>UC: ListExpenseLines
  VM-->>A: ExpenseEvent.Added e nova lista
  A-->>U: Despesa adicionada e linha com a descricao
```

### Sequência — desfazer despesa

```mermaid
sequenceDiagram
  actor U as Usuario
  participant A as AddExpenseActivity
  participant CD as ConfirmDialog
  participant VM as AddExpenseViewModel
  participant UC as UndoExpense
  participant D as ExpenseDao
  participant DB as SQLite
  U->>A: toca no X da linha
  A->>CD: show com a mensagem e o payload line.id
  U->>CD: toca Desfazer
  CD->>A: setFragmentResult undoExpense
  A->>VM: undo(id)
  VM->>UC: invoke(id)
  UC->>D: undo(id) via ExpenseRepositoryImpl
  D->>DB: SELECT da linha com o nome do pagador
  D->>DB: INSERT auditLog EXPENSE_UNDONE
  D->>DB: DELETE expenses e COMMIT
  D-->>VM: Outcome.Success
  VM-->>A: ExpenseEvent.Undone e nova lista
  A-->>U: Despesa desfeita
```

## 5. Integrações

- **people:**
  - `ListParticipants` (`peopleToSplit ORDER BY _id`) alimenta o Spinner;
  - `payerId` é FK para `peopleToSplit._id`;
  - excluir uma pessoa converte as despesas dela em compartilhadas (`PersonDao.delete`);
  - `lines()` e `undo()` resolvem o nome do pagador por `LEFT JOIN`.
- **settings:**
  - `GetCurrency` define a moeda do parse, da máscara e da gravação;
  - trocar de moeda reformata o campo no `load()` seguinte.
- **split:**
  - `CalculateSplit` lê `expenses.all()`;
  - cada despesa guarda a moeda em que foi lançada, e a conversão acontece só na exibição, despesa a despesa.
- **history:**
  - `EXPENSE_ADDED` e `EXPENSE_UNDONE`, com a descrição, entram em `auditLog`;
  - `startNew` e `resume` copiam e restauram `expenses` com `splitExpenses`, sem o `requestId`, que fica NULL nas despesas restauradas.
- **motion:**
  - `onSafeClick`, `ConfirmDialog` com guarda próprio, `blockPaste`, teclado fechado ao tocar fora (KB-01..03), redesenho no lugar (LC-03) e `Motion.shake`.
- **Banco:**
  - `expenses` (escrita e leitura);
  - `peopleToSplit` (join);
  - `auditLog` e `splits` (subconsulta do rateio ativo).

## 6. Invariantes (constituição v5, verificados no código)

| Invariante | Evidência |
|---|---|
| Dinheiro em `Long` centavos, nunca `Double` | `Money.parse` devolve `Long`; coluna `amountCents INTEGER`; `AmountMask` trabalha com dígitos |
| Toda despesa guarda a moeda em que foi lançada | `currency` gravada a partir de `settings.currency()` em `AddExpense`; CHECK BRL/USD |
| Compartilhada é dividida entre todos; específica é cobrada só de quem consumiu | `repo.add(..., if (shared) null else payerId, ...)`; CHECK de consistência `shared`/`payerId` |
| Toda mudança no rateio grava `auditLog` na mesma transação | `insert` e `undo` usam `inTransaction { ... audit(...) }`; HS-18 |
| Cada envio leva um `requestId`; a mesma chave nunca grava duas vezes; a chave muda quando o conteúdo muda | `changeForm` troca a chave; DAO consulta a chave antes do INSERT; índice UNIQUE; IS-08, IS-09, IS-14, DS-09 |
| Descrição opcional, normalizada, com até 140 unidades UTF-16 | `ExpenseDescription.normalize` + `MAX_LENGTH`; `android:maxLength="@integer/expense_description_max"` (140) |
| Botões passam pelo guarda; valor e descrição não aceitam colar | `onSafeClick` em `btnAdd` e `btnUndo`; `blockPaste` nos dois campos |
| Ação destrutiva (desfazer) só depois de um diálogo que explica o efeito | `ConfirmDialog` com `expense_undo_message` |
| Componentes do enunciado: `CheckBox` e `Spinner` no lançamento | `cbShared`, `spPayer`; CA-29 |
| Estado digitado sobrevive à rotação e à troca de idioma | todos os campos no `SavedStateHandle` |
| `Outcome<T>` nas operações que podem falhar; banco fora da main thread | `ExpenseRepositoryImpl`; `withContext(dispatcher)` nos casos de uso |

## 7. Riscos técnicos

**Cards abertos que tocam o módulo:**
- `cards/2026-12-17-follow-ups-do-senior-review-bill-split-v1.md`:
  - item 1: `all()`/`lines()` engolem `SQLException` e devolvem lista vazia;
  - item 2: uma despesa compartilhada lançada sem participantes não aparece no rateio. O código não bloqueia, porque `AddExpense` não consulta os participantes;
  - item 3: o Spinner pré-seleciona a primeira pessoa, e uma despesa individual pode cair em quem não pediu (confirmado: o adapter preenchido dispara `onItemSelected(0)`);
  - item 4: `load()` não cancela a chamada anterior;
  - item 5: eventos se perdem com a Activity parada (`SharedFlow` sem replay);
  - item 7: a moeda é lida na main thread (`MutableStateFlow(getCurrency())` no construtor do ViewModel, `:70`).
- `cards/2026-12-18-follow-ups-split-history.md`:
  - item 1: carga dupla, porque `load()` roda no `init` (`:76-78`) e em `onStart` (`AddExpenseActivity.kt:171-174`);
  - item 2: o `ConfirmDialog` guarda o texto já resolvido, então uma troca de idioma pelo sistema mantém o idioma antigo.
- `cards/2026-12-18-follow-ups-expense-description.md`:
  - item 1: repetir a chave com outra descrição, chamando o caso de uso direto, devolve a descrição gravada, e não há teste dedicado;
  - item 2: não há edição de descrição.
- `cards/2026-12-18-follow-ups-input-safety.md`:
  - item 1: o chip da área de transferência do teclado não é bloqueado. No valor, a máscara descarta o que não é dígito; na descrição, o texto entra;
  - item 2: não há teste de colar abaixo do API 31;
  - item 4: dois X de desfazer tocados em menos de 600 ms, e o segundo é ignorado em silêncio.

**Observações desta leitura (sem card):**
- **Shake no alvo errado:** uma falha em `undo` cai no ramo `else` e sacode `etAmount`. É o mesmo padrão do card RP item 2 no módulo people.
- **Leitura extra no `find`:** `find(id)` lê `all()` inteiro para achar uma linha. É linear no número de despesas do rateio, sem impacto prático no tamanho de uma mesa.
- **Desfazer só pela tela:** não há "refazer". A despesa desfeita só aparece no log do histórico.

## 8. Aderência ao estado atual

| Fonte | O que diz | Código | Situação |
|---|---|---|---|
| `modules/expenses.md` | Valor, CheckBox (desabilita o Spinner), Spinner Quem Paga, Adicionar; `AddExpense` com `Money.parse` na moeda atual; estado em SavedStateHandle | igual | Aderente |
| `modules/expenses.md` | não cita a lista "Despesas lançadas" com desfazer nem o `requestId` | `showExpenses` + `UndoExpense`; `requestId` + índice UNIQUE (v4) | **Lacuna** no doc do módulo (vindos dos SDDs split-history e input-safety) |
| SDD amount-mask | `inputType="number"`, máscara, `MAX_DIGITS = 11`, reaplicada em `load()` | `activity_add_expense.xml:81`; `AmountMask`; `load()` | Aderente |
| SDD expense-description | ordem de validação valor, descrição, pagador; v5 em `expenses`, `splitExpenses` e `auditLog`; linha " — descrição" | `AddExpense`; `upgradeToVersion5`; `expense_line_described` | Aderente |
| SDD input-safety §2 | colar bloqueado em `etName` e `etAmount` | também em `etDescription` (estendido pelo SDD expense-description) | Aderente (ampliado) |
| SDD input-safety §2 | a chave muda quando muda "valor, compartilhada, pagador, moeda" | a moeda troca a chave indiretamente, via a reformatação do valor em `load()`. Com o valor vazio não há troca, mas também não há envio válido | Aderente na prática |
| SDD split-history §3 `undo` | grava `EXPENSE_UNDONE` (valor, moeda, compartilhada, pagador) e apaga | igual, mais a descrição (v5) | Aderente |
| Constituição: literal de dimensão proibido em layout | — | `activity_add_expense.xml` tem `72dp`, `66dp`, `64dp`, `20dp`, `24dp`, `18sp`, `15sp`, `14sp` etc. literais | **Divergente** com o invariante de dimensões |

## 9. Testes que cobrem o módulo

| Arquivo | CAs |
|---|---|
| `domain/MoneyTest.kt` | CA-01, CA-02, CA-03 |
| `domain/AmountMaskTest.kt` | AM-01, AM-02, AM-03, AM-04, AM-05 |
| `domain/ExpenseDescriptionTest.kt` | DS-01 |
| `data/ExpensesTest.kt` | CA-13, CA-14, CA-15, CA-16 (schema, CHECK e FK) |
| `data/ExpenseDescriptionDataTest.kt` | DS-02, DS-03, DS-04 |
| `data/IdempotencyTest.kt` | IS-08 (mesma chave grava e loga uma vez), IS-10 (desfazer duas vezes) |
| `data/SplitHistoryTest.kt` | HS-02 (EXPENSE_ADDED no log), HS-03 (desfazer), HS-05b (desfazer, arquivar, retomar), HS-18 (falha do log desfaz o desfazer) |
| `data/RegisteredPeopleTest.kt` | RP-13, RP-21 (despesas da pessoa excluída viram compartilhadas) |
| `ui/ViewModelsTest.kt` | CA-25, CA-36, CA-42, AM-06, AM-07, HS-10, IS-09, IS-14, DS-05, DS-09 |
| `ui/ScreensTest.kt` | CA-29 (CheckBox desabilita o Spinner), CA-46 (pagador escolhido sobrevive à recriação), AM-08 (campo só de dígitos, mascarado, cursor no fim) |
| `ui/InputSafetyScreensTest.kt` | IS-04 (toque duplo em Adicionar), IS-07 (colar no valor), IS-13 (confirmação dupla no `ConfirmDialog`) |
| `ui/SplitHistoryScreensTest.kt` | HS-14 (desfazer pela lista), DS-06 (campo, limite 140, linha com descrição, colar bloqueado), DS-07 (descrição no log) |
| `ui/SeamlessLanguageTest.kt` | LC-03 (formulário mantém o estado na troca de idioma) |
| `ui/TapOutsideKeyboardTest.kt` | KB-01, KB-02, KB-03 |

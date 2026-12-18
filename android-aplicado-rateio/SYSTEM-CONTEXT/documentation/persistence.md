# Módulo persistence — SQLite (schema v5) e SharedPreferences

> Metadados: rito !doc · gerado em 2026-12-18 · base: constitution v5 · fontes: `app/src/main/java/br/com/trevisansystems/billsplit/data/db/BillSplitDbHelper.kt`, `data/dao/Daos.kt`, `data/repository/Repositories.kt`, `data/rates/Rates.kt` (`PrefsRateCache`), `di/AppContainer.kt`, `BillSplitApp.kt`, `domain/Repositories.kt`, `domain/History.kt`, `domain/Models.kt`, `domain/usecase/UseCases.kt`, `ui/menu/MainViewModel.kt`, `app/src/main/AndroidManifest.xml`, `res/xml/data_extraction_rules.xml`, testes `data/TestSupport.kt`, `data/ExpensesTest.kt`, `data/PeopleTest.kt`, `data/AccentInsensitiveNamesTest.kt`, `data/SplitHistoryTest.kt`, `data/IdempotencyTest.kt`, `data/RegisteredPeopleTest.kt`, `data/ExpenseDescriptionDataTest.kt`, `data/SettingsAndRatesTest.kt`; contexto `SYSTEM-CONTEXT/constitution.md`, `PROJECT.md`, `modules/persistence.md`, SDDs `modules/app/sdd/IMPLEMENTED_bill-split-v1.md`, `modules/people/sdd/IMPLEMENTED_accent-insensitive-names.md`, `modules/people/sdd/IMPLEMENTED_registered-people-list.md`, `modules/history/sdd/IMPLEMENTED_split-history.md`, `modules/motion/sdd/IMPLEMENTED_input-safety.md`, `modules/expenses/sdd/IMPLEMENTED_expense-description.md`, cards `SYSTEM-CONTEXT/cards/*.md`

Caminhos de código abaixo são relativos a `app/src/main/java/br/com/trevisansystems/billsplit/`.

## 1. Visão geral

O app guarda tudo no aparelho:
- **SQLite** `billsplit.db`, versão **5**, via `SQLiteOpenHelper` puro, com SQL explícito, `ContentValues` e `Cursor`, sem Room. As tabelas do enunciado (`allPeople`, `peopleToSplit`, `expenses`) são sempre o rateio **ativo**. O histórico vive em `splits`, `splitPeople`, `splitExpenses` e `auditLog`.
- **SharedPreferences** em dois arquivos: `settings` (moeda e marca de idioma padrão aplicado) e `exchange_rate` (cache da cotação).

A camada é `data.db` (helper), `data.dao` (`PersonDao`, `ExpenseDao`, `SplitDao`) e `data.repository` (`*RepositoryImpl`, `PrefsSettingsRepository`). Os repositórios implementam as interfaces do `domain` e são criados só pelo `AppContainer`. O backup em nuvem e a transferência entre aparelhos estão desligados: `allowBackup="false"` (`AndroidManifest.xml:10`) e `data_extraction_rules.xml` exclui `database` e `sharedpref`.

## 2. Descrição técnica detalhada

### 2.1 `BillSplitDbHelper` (`data/db/BillSplitDbHelper.kt`)
- Construtor `BillSplitDbHelper(context, dbName: String? = "billsplit.db")`. Com `null`, o banco fica em memória (testes: `data/TestSupport.kt:15`). `DB_VERSION = 5` (linha 172).
- `onConfigure`: `setForeignKeyConstraintsEnabled(true)` (linhas 12-14).
- **Caminho único**: `onCreate` executa `createVersion1` e depois `upgradeToVersion2` a `upgradeToVersion5` (linhas 17-23). `onUpgrade` aplica só os passos com `oldVersion < n` (linhas 25-30). Assim, um banco novo e um banco migrado chegam ao mesmo schema, o que é verificado comparando o `sqlite_master` em AN CA-08 e HS-07.
- **Não** sobrescreve `onDowngrade`, então o padrão do Android lança `SQLiteException`.
- `NOW = strftime('%Y-%m-%d %H:%M:%S', 'now', 'localtime')` (linha 182) é o relógio local do aparelho, usado em `splits.startedAt` e `auditLog.at`.

### 2.2 Migrações
| Passo | Linhas | O que faz |
|---|---|---|
| v1 | 32-61 | cria `allPeople`, `peopleToSplit` (`name TEXT NOT NULL UNIQUE COLLATE NOCASE`) e `expenses` com CHECKs e FK de `payerId` |
| v2 (accent-insensitive-names) | 69-95 | `ADD COLUMN nameKey TEXT NOT NULL DEFAULT ''` nas duas tabelas de pessoas; preenche com `PersonName.key(name)` em Kotlin; apaga duplicatas de `allPeople` mantendo `MIN(_id)` por `nameKey`; reaponta `expenses.payerId` para o `MIN(_id)` da mesma chave; apaga duplicatas de `peopleToSplit`; cria os índices UNIQUE `idx_allPeople_nameKey` e `idx_peopleToSplit_nameKey` |
| v3 (split-history) | 102-152 | só cria `splits` (+ índice parcial `idx_splits_active ... WHERE active = 1`), `splitPeople`, `splitExpenses` e `auditLog`; insere o rateio ativo #1 com `startedAt = NOW`. Os dados existentes viram esse rateio |
| v4 (input-safety) | 158-161 | `expenses.requestId TEXT` + `CREATE UNIQUE INDEX idx_expenses_requestId` (NULLs repetem livremente) |
| v5 (expense-description) | 164-168 | `description TEXT` em `expenses`, `splitExpenses` e `auditLog` |

Todos os passos rodam dentro da transação que o `SQLiteOpenHelper` abre para `onCreate`/`onUpgrade`. Se um passo falha, o banco fica na versão anterior (KDoc da linha 67).

### 2.3 Schema v5 completo (estado após `onCreate`)
| Tabela | Colunas (tipo, restrições) | Índices | CHECKs / FKs |
|---|---|---|---|
| `allPeople` | `_id INTEGER PRIMARY KEY AUTOINCREMENT`; `name TEXT NOT NULL UNIQUE COLLATE NOCASE`; `nameKey TEXT NOT NULL DEFAULT ''` | autoíndice do `UNIQUE(name)`; `idx_allPeople_nameKey` UNIQUE(`nameKey`) | — |
| `peopleToSplit` | `_id INTEGER PRIMARY KEY AUTOINCREMENT`; `name TEXT NOT NULL UNIQUE COLLATE NOCASE`; `nameKey TEXT NOT NULL DEFAULT ''` | autoíndice do `UNIQUE(name)`; `idx_peopleToSplit_nameKey` UNIQUE(`nameKey`) | — |
| `expenses` | `_id INTEGER PRIMARY KEY AUTOINCREMENT`; `amountCents INTEGER NOT NULL`; `currency TEXT NOT NULL`; `shared INTEGER NOT NULL`; `payerId INTEGER`; `requestId TEXT`; `description TEXT` | `idx_expenses_requestId` UNIQUE(`requestId`) | `amountCents > 0`; `currency IN ('BRL','USD')`; `shared IN (0,1)`; `(shared = 1 AND payerId IS NULL) OR (shared = 0 AND payerId IS NOT NULL)`; FK `payerId` para `peopleToSplit(_id)` |
| `splits` | `_id INTEGER PRIMARY KEY AUTOINCREMENT`; `startedAt TEXT NOT NULL`; `active INTEGER NOT NULL` | `idx_splits_active` UNIQUE(`active`) `WHERE active = 1` (no máximo um ativo) | `active IN (0,1)` |
| `splitPeople` | `splitId INTEGER NOT NULL`; `position INTEGER NOT NULL`; `name TEXT NOT NULL`; `nameKey TEXT NOT NULL` | `PRIMARY KEY (splitId, nameKey)` | FK `splitId` para `splits(_id)` |
| `splitExpenses` | `_id INTEGER PRIMARY KEY AUTOINCREMENT`; `splitId INTEGER NOT NULL`; `amountCents INTEGER NOT NULL`; `currency TEXT NOT NULL`; `shared INTEGER NOT NULL`; `payerKey TEXT`; `description TEXT` | — | `amountCents > 0`; `currency IN ('BRL','USD')`; `shared IN (0,1)`; `(shared = 1 AND payerKey IS NULL) OR (shared = 0 AND payerKey IS NOT NULL)`; FK `splitId` para `splits(_id)` |
| `auditLog` | `_id INTEGER PRIMARY KEY AUTOINCREMENT`; `splitId INTEGER NOT NULL`; `at TEXT NOT NULL`; `action TEXT NOT NULL`; `personName TEXT`; `amountCents INTEGER`; `currency TEXT`; `shared INTEGER`; `description TEXT` | — | `action IN ('SPLIT_STARTED','SPLIT_ARCHIVED','SPLIT_RESUMED','PERSON_ADDED','PERSON_REMOVED','EXPENSE_ADDED','EXPENSE_UNDONE')`; FK `splitId` para `splits(_id)` |

Observações:
- `description` não tem CHECK de tamanho no banco. O limite de 140 unidades UTF-16 é imposto só no domínio (`AddExpense`, `UseCases.kt:101`).
- `auditLog.currency` e `auditLog.shared` também não têm CHECK; só o código grava ali.
- `splitExpenses.payerKey` aponta logicamente para `splitPeople.nameKey`, sem FK.

### 2.4 DAOs (`data/dao/Daos.kt`)
Utilitários privados:
- `SQLiteDatabase.audit(...)` (linhas 27-41) insere em `auditLog` com `splitId = COALESCE(?, (SELECT _id FROM splits WHERE active = 1))` e `at = NOW`. Sempre roda dentro da transação de quem chama.
- `inTransaction` (linhas 43-50) segue o padrão `beginTransaction`, `setTransactionSuccessful`, `endTransaction`.

| Operação | Linhas | Transação e efeito |
|---|---|---|
| `PersonDao.registerForSplit(name)` | 58-74 | uma transação: `insertWithOnConflict(allPeople, CONFLICT_IGNORE)`, `insertOrThrow(peopleToSplit)` (lança `SQLiteConstraintException` se o nome ou a `nameKey` já está no rateio) e `audit(PERSON_ADDED)` |
| `PersonDao.suggest(query, limit)` | 77-84 | `allPeople WHERE nameKey LIKE %key% ESCAPE '\' ORDER BY nameKey LIMIT ?`, com escape de `\`, `%` e `_` |
| `PersonDao.delete(name)` | 90-110 | uma transação: as despesas específicas da pessoa viram compartilhadas (`shared = 1, payerId = NULL`), depois apaga de `peopleToSplit` e de `allPeople` por `nameKey` e grava `audit(PERSON_REMOVED)` só se a pessoa existia. Nome ausente: nada muda |
| `PersonDao.registeredNames()` / `participants()` | 113-121 | `peopleToSplit` por `nameKey` (lista) e por `_id` (ordem de cadastro, usada no centavo de sobra) |
| `ExpenseDao.insert(..., requestId, description)` | 130-154 | uma transação: se `requestId` já existe, devolve o `_id` existente sem gravar nem logar; senão faz `insertOrThrow` e `audit(EXPENSE_ADDED, nome do pagador, valor, moeda, shared, description)` |
| `ExpenseDao.find` / `findByRequest` | 156-161 | `find` filtra `all()` em memória |
| `ExpenseDao.lines()` | 164-175 | `expenses LEFT JOIN peopleToSplit` por `_id` |
| `ExpenseDao.undo(id)` | 178-190 | uma transação: lê a linha, grava `audit(EXPENSE_UNDONE)` e depois `delete`. Id inexistente: nada muda |
| `ExpenseDao.all()` | 198-216 | despesas do rateio ativo por `_id` |
| `SplitDao.summaries()` | 228-249 | para cada `splits`, conta pessoas e totaliza por moeda (do ativo nas tabelas vivas, dos arquivados nas fotos). Filtra os rateios vazios, numera de 1..n sem lacunas e inverte (mais novo primeiro). **Sem transação** (várias leituras soltas) |
| `SplitDao.audit(splitId)` | 251-271 | log do rateio por `_id` |
| `SplitDao.startNew()` | 274-281 | uma transação: se o ativo está vazio, nada muda. Senão `archiveActive()`, `INSERT splits(NOW, 1)` e `audit(SPLIT_STARTED)` |
| `SplitDao.resume(splitId)` | 284-310 | uma transação: só para um id arquivado existente. `archiveActive()`, restaura `peopleToSplit` (`ORDER BY position`), `INSERT OR IGNORE` em `allPeople`, restaura `expenses` com `payerId` resolvido por `nameKey`, apaga as fotos do rateio restaurado, marca `active = 1` e grava `audit(SPLIT_RESUMED)` |
| `archiveActive()` | 319-345 | ativo vazio: apaga o rateio e o log dele. Senão substitui a foto (`splitPeople.position = _id` original; `splitExpenses.payerKey = nameKey`), grava `audit(SPLIT_ARCHIVED)`, marca `active = 0` e esvazia `expenses` e depois `peopleToSplit` |

As despesas restauradas ganham `_id` novo e `requestId = NULL` (SDD input-safety §3).

### 2.5 Repositórios (`data/repository/Repositories.kt`)
| Classe | Escrita (devolve `Outcome`) | Leitura |
|---|---|---|
| `PersonRepositoryImpl` (22-60) | `registerForSplit`: `SQLiteConstraintException` vira `PERSON_ALREADY_REGISTERED`; outra `SQLException` vira `STORAGE_FAILURE`. `delete`: `SQLException` vira `STORAGE_FAILURE` | `suggestNames` (máximo 10), `participants` e `registeredNames` devolvem **lista vazia** em `SQLException` |
| `ExpenseRepositoryImpl` (62-93) | `add`: sucesso devolve a despesa **gravada** (`dao.find(id)`), o que importa no replay da chave. Uma `SQLiteConstraintException` com `requestId` relê `findByRequest` (corrida de dois escritores); senão `STORAGE_FAILURE`. `undo` segue o mesmo padrão | `all`, `lines` devolvem lista vazia em erro |
| `SplitHistoryRepositoryImpl` (95-122) | `startNew`, `resume` devolvem `Outcome<Unit>` | `summaries`, `audit` devolvem lista vazia em erro |

### 2.6 SharedPreferences
| Arquivo | Classe | Chaves | Observação |
|---|---|---|---|
| `settings` (`AppContainer.kt:45,77`) | `PrefsSettingsRepository` (`Repositories.kt:124-144`) | `currency` (String `BRL`/`USD`; valor ausente ou desconhecido vira `BRL`); `languageDefaulted` (Boolean) | `markLanguageDefaulted()` lê e marca numa só chamada, com `apply()` assíncrono |
| `exchange_rate` (`AppContainer.kt:55,78`) | `PrefsRateCache` (`data/rates/Rates.kt:26-48`) | `brlPerUsdMicros` (Long), `quotedAt`, `fetchedOn` | detalhado em `documentation/exchange-rate.md` |

### 2.7 Ordem de ciclo de vida
1. `BillSplitApp.onCreate` cria o `AppContainer` na main thread. O container já chama `getSharedPreferences("settings")` no construtor (linha 45; a carga do arquivo é assíncrona no Android). `dbHelper` e os repositórios são `lazy`.
2. A primeira chamada de caso de uso roda em `withContext(io)` (`Dispatchers.IO`). O primeiro `helper.writableDatabase` ou `readableDatabase` abre o arquivo e executa `onConfigure` (FK ON), depois `onCreate` (banco novo, v1 a v5) ou `onUpgrade` (versão menor que 5), dentro da transação do helper, e por fim `onOpen`.
3. Cada escrita abre a própria transação no DAO. O `SQLiteOpenHelper` mantém uma conexão compartilhada durante toda a vida do processo, e nada chama `close()` fora dos testes.
4. Exceção: as preferências são lidas na main thread por `GetCurrency` (construtores de `AddExpenseViewModel`/`SettingsViewModel`) e por `MainViewModel.shouldApplyDefaultLanguage()` no `MainActivity.onCreate`.

## 3. Fluxos

**Cadastrar pessoa.**
- Feliz: o nome normalizado entra em `allPeople` (se a chave for nova) e em `peopleToSplit`, com a linha `PERSON_ADDED` no log.
- Erro: chave repetida no rateio gera `SQLiteConstraintException`, rollback e `PERSON_ALREADY_REGISTERED`. Qualquer outra falha gera `STORAGE_FAILURE`.

**Lançar despesa.**
- Feliz: uma linha em `expenses` e `EXPENSE_ADDED`.
- Replay da mesma `requestId`: devolve a despesa já gravada, sem linha nova nem log (IS-08).
- Violação de CHECK ou FK sem chave conhecida: rollback e `STORAGE_FAILURE`.

**Excluir pessoa.** As despesas específicas dela viram compartilhadas, a pessoa sai de `peopleToSplit` e de `allPeople` e o log recebe `PERSON_REMOVED`, tudo numa transação. Uma falha em qualquer passo desfaz tudo (RP-20).

**Desfazer despesa.** `EXPENSE_UNDONE` e `delete` na mesma transação. Um id ausente é no-op.

**Novo rateio.** Com o ativo vazio, nada muda (HS-21). Senão, o app tira a foto, grava `SPLIT_ARCHIVED`, desativa, esvazia, cria o novo ativo e grava `SPLIT_STARTED`. Uma falha em qualquer ponto desfaz tudo (HS-08).

**Retomar.** O ativo atual é arquivado (ou descartado, se estiver vazio, HS-22) e o escolhido é restaurado com `SPLIT_RESUMED`. Um id ativo ou desconhecido é no-op (HS-06).

**Falha do log.** Um log que falha aborta a ação (HS-18, com trigger `RAISE(ABORT)`).

**Leitura com erro.** Uma `SQLException` numa leitura vira lista vazia, sem erro visível (ver riscos).

**Abrir banco de versão maior (downgrade).** A abertura lança `SQLiteException`, que os repositórios convertem em `STORAGE_FAILURE` ou em listas vazias.

## 4. Diagramas

### 4.1 Criação e migração (flowchart)
```mermaid
flowchart TD
  O["getWritableDatabase()"] --> CF["onConfigure: foreign keys ON"]
  CF --> Q{"arquivo existe?"}
  Q -- "não" --> C["onCreate (v1 a v5)"]
  C --> V1["createVersion1: allPeople, peopleToSplit, expenses"]
  V1 --> V2["upgradeToVersion2: nameKey, funde grafias, índices UNIQUE"]
  V2 --> V3["upgradeToVersion3: splits, splitPeople, splitExpenses, auditLog e rateio #1"]
  V3 --> V4["upgradeToVersion4: requestId + índice UNIQUE"]
  V4 --> V5["upgradeToVersion5: description em 3 tabelas"]
  Q -- "sim" --> VQ{"versão gravada?"}
  VQ -- "igual a 5" --> OP["onOpen"]
  VQ -- "menor que 5" --> U["onUpgrade: só os passos com oldVersion menor que n"]
  VQ -- "maior que 5" --> DG["onDowngrade padrão: SQLiteException"]
  U --> OP
  V5 --> OP
```

### 4.2 Novo rateio e retomada (flowchart)
```mermaid
flowchart TD
  S["startNew()"] --> E{"ativo vazio?"}
  E -- "sim" --> N["nada muda"]
  E -- "não" --> AA["archiveActive()"]
  AA --> NS["INSERT splits(NOW, 1) + SPLIT_STARTED"]
  R["resume(splitId)"] --> X{"splitId arquivado existe?"}
  X -- "não" --> N
  X -- "sim" --> AA2["archiveActive()"]
  AA2 --> RP["restaura peopleToSplit por position + INSERT OR IGNORE allPeople"]
  RP --> RE["restaura expenses com payerId por nameKey"]
  RE --> DF["apaga as fotos do rateio restaurado"]
  DF --> AC["active = 1 + SPLIT_RESUMED"]
  subgraph arq["archiveActive()"]
    A0{"ativo vazio?"} -- "sim" --> A1["apaga o rateio e o log dele"]
    A0 -- "não" --> A2["foto em splitPeople e splitExpenses"]
    A2 --> A3["SPLIT_ARCHIVED, active = 0"]
    A3 --> A4["esvazia expenses e peopleToSplit"]
  end
```

### 4.3 Lançar despesa com idempotência (sequenceDiagram)
```mermaid
sequenceDiagram
  participant UC as AddExpense
  participant R as ExpenseRepositoryImpl
  participant D as ExpenseDao
  participant DB as SQLite
  UC->>R: "add(cents, moeda, shared, payerId, requestId, description)"
  R->>D: "insert(...)"
  D->>DB: beginTransaction
  D->>DB: "SELECT _id FROM expenses WHERE requestId = ?"
  alt chave já gravada
    DB-->>D: id existente
  else chave nova
    D->>DB: "insertOrThrow(expenses)"
    D->>DB: "INSERT auditLog EXPENSE_ADDED"
  end
  D->>DB: "setTransactionSuccessful e endTransaction"
  D-->>R: id
  R->>D: "find(id)"
  D-->>R: despesa gravada
  R-->>UC: "Outcome.Success(despesa)"
  Note over R,DB: "SQLiteConstraintException: relê findByRequest ou STORAGE_FAILURE"
```

### 4.4 Schema v5 (erDiagram)
```mermaid
erDiagram
  allPeople {
    int id PK "coluna _id"
    text name UK "COLLATE NOCASE"
    text nameKey UK
  }
  peopleToSplit {
    int id PK "coluna _id"
    text name UK "COLLATE NOCASE"
    text nameKey UK
  }
  expenses {
    int id PK "coluna _id"
    int amountCents "CHECK maior que 0"
    text currency "BRL ou USD"
    int shared "0 ou 1"
    int payerId FK "nulo se shared"
    text requestId UK "nulo permitido"
    text description
  }
  splits {
    int id PK "coluna _id"
    text startedAt
    int active "um unico ativo"
  }
  splitPeople {
    int splitId PK, FK
    text nameKey PK
    int position
    text name
  }
  splitExpenses {
    int id PK "coluna _id"
    int splitId FK
    int amountCents
    text currency
    int shared
    text payerKey "nulo se shared"
    text description
  }
  auditLog {
    int id PK "coluna _id"
    int splitId FK
    text at
    text action "7 acoes"
    text personName
    int amountCents
    text currency
    int shared
    text description
  }
  peopleToSplit ||--o{ expenses : "payerId"
  splits ||--o{ splitPeople : "splitId"
  splits ||--o{ splitExpenses : "splitId"
  splits ||--o{ auditLog : "splitId"
  allPeople |o..o| peopleToSplit : "nameKey logico"
  splitPeople |o..o{ splitExpenses : "payerKey logico"
```

## 5. Integrações
- **domain**: implementa `PersonRepository`, `ExpenseRepository`, `SplitHistoryRepository`, `SettingsRepository` e `RateCache` (este em `data.rates`). Usa `PersonName.key` também na migração v2.
- **di**: `AppContainer` é o único lugar que instancia helper, DAOs e repositórios (`AppContainer.kt:45-57`). O despacho para `io` fica nos casos de uso.
- **people**: cadastro, sugestão, lista e exclusão.
- **expenses**: lançamento com `requestId` e `description`, linhas e desfazer.
- **history**: resumos, log, novo rateio e retomada.
- **split**: `participants()` (ordem de `_id`) e `all()`.
- **settings / menu**: moeda e marca de idioma padrão.
- **exchange-rate**: cache em `exchange_rate`.
- **Plataforma**: backup e transferência excluídos (`data_extraction_rules.xml`).

## 6. Invariantes (constituição v5 verificada no código)
| Invariante | Evidência |
|---|---|
| Dinheiro em `Long` centavos no banco | `amountCents INTEGER` com `CHECK > 0`; `getLong` nos cursores |
| Tabelas do enunciado `allPeople`, `peopleToSplit` e `expenses`; `peopleToSplit` e `expenses` são o rateio ativo | constantes `TABLE_*` (linhas 173-179); `archiveActive` esvazia as duas |
| Histórico em `splits` (um ativo), fotos com pagador por `nameKey` e `auditLog`; banco novo pelo mesmo caminho das migrações | índice parcial `idx_splits_active`; `onCreate` igual a v1..v5; `sqlite_master` comparado em AN CA-08 e HS-07 |
| Excluir pessoa remove das duas tabelas numa transação; despesas específicas viram compartilhadas | `PersonDao.delete` (90-110) |
| Toda ação que muda o rateio grava `auditLog` na mesma transação; se o log falha, a ação não acontece | `audit(...)` dentro das transações de `registerForSplit`, `delete`, `insert`, `undo`, `startNew`, `resume`, `archiveActive`; HS-18 |
| Rateio vazio nunca vai para o histórico; arquivar e retomar não perdem dados | `activeIsEmpty` em `startNew` e `archiveActive`; HS-05, HS-05b, HS-22 |
| Nomes comparados por `nameKey` | índices UNIQUE de `nameKey`; `suggest`/`delete` por chave |
| `requestId` repetido nunca grava duas vezes | consulta prévia na transação + índice UNIQUE + releitura no repositório |
| Toda despesa guarda a moeda | `currency NOT NULL CHECK IN ('BRL','USD')` em `expenses` e `splitExpenses` |
| SharedPreferences só para moeda, idioma padrão e cache da cotação | únicas chaves: `currency`, `languageDefaulted`, `brlPerUsdMicros`, `quotedAt`, `fetchedOn` |
| Exceção de SQLite não escapa da camada `data` | todos os métodos dos repositórios capturam `SQLException` |
| **Toda operação de repositório que pode falhar retorna `Outcome<T>`** | **Não cumprido nas leituras**: devolvem lista vazia (ver aderência) |
| Banco nunca na main thread | casos de uso com `withContext(io)`; preferências são lidas na main (não é banco, mas ver riscos) |

## 7. Riscos técnicos
1. **Erro de leitura vira dado vazio.** `participants()`/`all()` devolvem `[]` em `SQLException`. Com `participants` vazio, `CalculateSplit` responde "ninguém no rateio". Com `all` vazio, todos aparecem devendo R$ 0,00, sem erro visível. Card `2026-12-17-follow-ups-do-senior-review-bill-split-v1.md` item 1.
2. **Classificação imprecisa de `SQLiteConstraintException` no cadastro.** Qualquer violação dentro de `registerForSplit` vira `PERSON_ALREADY_REGISTERED`, inclusive uma falha no `auditLog`. No HS-18 o trigger `RAISE(ABORT)` produz exatamente essa exceção, e o teste só confere que é `Failure`.
3. **Sem `onDowngrade`.** Instalar um build antigo por cima quebra a abertura. Card `2026-12-17-follow-ups-accent-insensitive-names.md` item 5.
4. **`nameKey DEFAULT ''`.** Um INSERT futuro sem a chave colide no índice UNIQUE. Card accent-insensitive item 6.
5. **Migração v2.** Um `payerId` órfão devolveria NULL e abortaria o `onUpgrade` a cada abertura (card accent-insensitive item 7; a FK do v1 torna isso improvável). A chave é calculada pelo `PersonName.key` da versão do código; mudar a regra depois não recalcula chaves e pode fundir escritas não latinas em silêncio (card accent-insensitive item 1).
6. **Sem CHECK de tamanho para `description`** nem de domínio para `auditLog.currency`. A garantia depende só do código. `Currency.valueOf` e `AuditAction.valueOf` na leitura lançariam `IllegalArgumentException`, que não é `SQLException` e não é capturada.
7. **`summaries()` sem transação.** Várias leituras soltas podem ver um estado intermediário se houver escrita concorrente (o dispatcher IO é multithread).
8. **Rateio migrado da v2** mostra início igual à hora da migração e log vazio. Card `2026-12-18-follow-ups-split-history.md` item 3.
9. **Preferências na main thread** (`GetCurrency` no construtor do VM, `markLanguageDefaulted` no `onCreate` do menu) e `markLanguageDefaulted` faz teste e marca numa só chamada. Cards bill-split-v1 itens 7, 13 e 15.
10. **`ExpenseDao.find` faz O(n)**, lendo todas as despesas para achar uma. É irrelevante no tamanho atual.
11. **Retomar devolve às sugestões alguém excluído entre ciclos** (regra assumida, HS-20). Card split-history item 4.

## 8. Aderência ao estado atual
| Fonte | Diz | Código | Situação |
|---|---|---|---|
| `modules/persistence.md` | "`billsplit.db` **v2**"; descreve v2 e v3; nada de v4/v5 nem de `SplitDao` | `DB_VERSION = 5`; `requestId` (v4), `description` (v5) e `SplitDao` existem | **desatualizado** (só o cabeçalho foi atualizado neste rito) |
| SDD accent-insensitive-names | v2: chave por NFD sem `\p{Mn}`, fusão mantendo `MIN(_id)`, reaponta `payerId` | idêntico (69-95) | aderente |
| SDD split-history §3 | DDL do v3 e `onCreate = v1+v2+v3` | DDL idêntica (102-152); `onCreate` hoje vai até v5 | aderente |
| SDD input-safety §3 | v4: `requestId` + índice UNIQUE; chave existente devolve o id sem gravar nem logar; fotos sem chave | idêntico (158-161; `ExpenseDao.insert` 146-153; `resume` sem `requestId`) | aderente |
| SDD expense-description | v5: `description` em `expenses`, `splitExpenses` e `auditLog`; `onCreate = v1..v5` | idêntico (164-168) | aderente |
| SDD registered-people-list v2 | exclusão nas duas tabelas e despesas específicas viram compartilhadas | idêntico (`PersonDao.delete`) | aderente |
| Constituição v5: "Toda operação de repositório que pode falhar retorna `Outcome<T>`" | — | leituras (`suggestNames`, `participants`, `registeredNames`, `all`, `lines`, `summaries`, `audit`) devolvem `List` e engolem `SQLException` | **divergência aberta**, registrada no card bill-split-v1 item 1 |
| SDD bill-split-v1 §3 (linha 117) | `BillSplitDbHelper(context, dbName: String? = "billsplit.db")`, `null` = memória | idêntico | aderente |
| `PROJECT.md` | "Banco: schema v5" | idêntico | aderente |

## 9. Testes que cobrem o módulo
| Arquivo (`app/src/test/java/br/com/trevisansystems/billsplit/`) | IDs |
|---|---|
| `data/ExpensesTest.kt` | CA-13, CA-14, CA-15, CA-16 (tabelas, CHECK e FK) |
| `data/PeopleTest.kt` | CA-08, CA-09, CA-10, CA-11, CA-12 |
| `data/AccentInsensitiveNamesTest.kt` | AN CA-03, AN CA-04, AN CA-05, AN CA-06/CA-07, AN CA-08 (migração v1 para v5 e schema igual ao novo), AN CA-09 |
| `data/SplitHistoryTest.kt` | HS-01..HS-08, HS-05b, HS-05c, HS-18..HS-23 (HS-07: migração v2 para v5) |
| `data/IdempotencyTest.kt` | IS-08, IS-10 |
| `data/RegisteredPeopleTest.kt` | RP-01, RP-02, RP-13, RP-14, RP-19, RP-20, RP-21 |
| `data/ExpenseDescriptionDataTest.kt` | DS-02, DS-03, DS-04 |
| `data/SettingsAndRatesTest.kt` | CA-17 (moeda), CA-44 (`languageDefaulted`), CA-18 (gravação do cache da cotação) |

Lacunas de teste: não há teste de downgrade, de leitura com `SQLException` (o comportamento de lista vazia não é verificado), de migração v3 para v5 ou v4 para v5 isoladamente (cobertas indiretamente por v1 e v2 para v5), nem de CHECK de `splitExpenses`.

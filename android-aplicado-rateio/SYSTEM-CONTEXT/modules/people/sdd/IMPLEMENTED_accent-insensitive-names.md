# SDD — Nomes iguais ignorando acento, cedilha, caixa e espacos

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 10:20 -0300 · **versao 2** (corrigido em 2026-12-17 10:40 -0300) · tokens: ~4300
> Categoria: **Evolucao** · Nivel: **SDD-L2**
> Classificacao: escopo = modulos people e persistence; impacto = cadastro, sugestoes e schema; risco = medio (duplicata altera o valor que cada um paga); reversibilidade = migracao de schema v1 -> v2 com deduplicacao de dados persistidos (irreversivel pelo checklist) -> L2 minimo. Sem integracao externa nova, sem modulo protegido.
> Aprovacoes: pre-aprovadas pelo desenvolvedor (entrevista de bootstrap, 2026-12-17). Decisao do desenvolvedor nesta conversa: **"José Pereira" e "Jose Pereira" contam como a mesma pessoa**. Assinatura HMAC pendente, executada pelo desenvolvedor.
> SDD de origem (contexto obrigatorio, ciclo encerrado): `modules/app/sdd/IMPLEMENTED_bill-split-v1.md` (CA-08..CA-12, CA-16). Cards relacionados: CR-2 de `cards/2026-12-17-follow-ups-do-senior-review-bill-split-v1.md`.
> Discovery: `discovery/2026-12-17-rateio-de-contas.md` (risco R4 duplicidade; hipotese H3)
> Correcao v2: test-review REPROVADO (`.sea-runtime/runs/accent-insensitive-names/test-review.result.md`): CA-07 com nome sem a letra buscada; estrategia de ALTER indefinida; sondas e bordas faltando. Historico: `history/accent-insensitive-names.v1.md`.
> altera-ui: nao

## 1. Contexto e delta
O bill-split-v1 compara nomes com `COLLATE NOCASE` e `LIKE` do SQLite, que so ignoram caixa em ASCII. Medido no codigo: buscar "jose" nao sugere "José Pereira"; "goncalves" nao acha "Gonçalves"; cadastrar "Jose Pereira" com "José Pereira" ja no rateio cria uma segunda pessoa, e o rateio passa a dividir por uma pessoa a mais; espacos internos repetidos tambem criam duplicata. O trim nas pontas ja existe e continua.

## 2. Escopo
Dentro: chave de comparacao normalizada para cadastro (unicidade nas duas tabelas) e para sugestao; nome exibido com espacos colapsados; migracao do banco existente com deduplicacao.
Fora: transliteracao alem de diacriticos (ex.: "ß", "æ"), fonetica ("Luiz"/"Luis"), apelidos, mudanca de UI.

## 3. Contrato tecnico
```kotlin
// domain (Kotlin puro; java.text.Normalizer e JDK, nao android)
object PersonName {
  fun display(raw: String): String   // trim + espacos internos colapsados: "  Maria   da Silva " -> "Maria da Silva". Espaco = qualquer `\s` mais NBSP (U+00A0); vira um espaco simples
  fun key(raw: String): String       // display + NFD sem marcas combinantes (\p{Mn}) + lowercase(Locale.ROOT): "JOSÉ  Pereira" -> "jose pereira"; "Gonçalves" -> "goncalves"; entrada ja decomposta da o mesmo resultado; independe do locale do aparelho
}
```
- `RegisterPerson` valida vazio sobre `PersonName.display` e repassa o nome exibivel ao repositorio.
- `SuggestNames` busca por `PersonName.key(query)`; vazio -> lista vazia.
- Schema v2 (`BillSplitDbHelper.DB_VERSION = 2`): `allPeople` e `peopleToSplit` ganham `nameKey TEXT NOT NULL DEFAULT ''` (o SQLite exige DEFAULT para ADD COLUMN NOT NULL) e indice UNIQUE (`idx_allPeople_nameKey`, `idx_peopleToSplit_nameKey`). **Caminho unico**: `onCreate` cria o schema v1 e aplica os mesmos passos de `onUpgrade`, entao banco novo e banco migrado tem schema identico por construcao. A coluna `name` mantem o `UNIQUE COLLATE NOCASE` do v1 (igualdade NOCASE implica chave igual, entao nao rejeita nada a mais).
- `PersonDao.registerForSplit(name)`: grava `name` e `nameKey`; `allPeople` com `INSERT OR IGNORE` pela chave; `peopleToSplit` com `insertOrThrow` (duplicata de chave -> `SQLiteConstraintException` -> `PERSON_ALREADY_REGISTERED`), na mesma transacao.
- `PersonDao.suggest(query, limit)`: `WHERE nameKey LIKE ?` (com escape), `ORDER BY nameKey`, limite 10; devolve o `name` exibivel.
- Migracao v1 -> v2 (`onUpgrade`, uma transacao): adiciona `nameKey`; preenche pela funcao Kotlin; em `allPeople`, remove duplicatas de chave mantendo o menor `_id`; em `peopleToSplit`, para cada grupo de chave mantem o menor `_id`, **reaponta `expenses.payerId` das duplicatas para o mantido** e remove as duplicatas; cria os indices UNIQUE.

## 4. Criterios de aceite
| ID | Trilha | Precondicao | Gatilho | Postcondicao observavel |
|---|---|---|---|---|
| CA-01 | logica | — | `PersonName.key` de "  José   Pereira ", "Gonçalves", "JOSÉ", "Ação", "   ", "Jose\u0301" (NFD), "Ana\tMaria", "Ana\u00A0Maria"; e "IGOR" com locale padrao turco | "jose pereira", "goncalves", "jose", "acao", "", "jose", "ana maria", "ana maria"; "igor" |
| CA-02 | logica | — | `PersonName.display("  Maria   da  Silva ")` | "Maria da Silva" |
| CA-03 | logica | "José Pereira" no rateio | `RegisterPerson("Jose Pereira")`, `("JOSÉ PEREIRA")`, `("  josé   pereira ")` | Failure PERSON_ALREADY_REGISTERED nas tres; cada tabela segue so com "José Pereira" |
| CA-04 | logica | banco vazio | `RegisterPerson("  Maria   da  Silva ")` | Success com nome "Maria da Silva"; as duas tabelas guardam "Maria da Silva" e chave "maria da silva" |
| CA-05 | logica | "José Pereira" so em `allPeople` | `RegisterPerson("Jose Pereira")` | Success; `allPeople` segue com 1 linha ("José Pereira"); `peopleToSplit` com "Jose Pereira" e chave "jose pereira" |
| CA-06 | logica | `allPeople` = José Pereira, Gonçalves Lima, Maria | `SuggestNames("jose")`, `("JOSÉ")`, `("gonc")`, `("çal")`, `("  jose ")` | ["José Pereira"] x2, ["Gonçalves Lima"] x2, ["José Pereira"] |
| CA-07 | logica | `allPeople` = Bruna, Ágata, alice | `SuggestNames("a")` | ["Ágata", "alice", "Bruna"] (ordem pela chave) |
| CA-08 | logica | banco v1 em arquivo com `peopleToSplit` = José Pereira (1), Jose Pereira (2), Ana (3); `allPeople` = José Pereira, Jose Pereira; despesas: individual de 2, individual de 3, individual de 1, compartilhada | abrir com o helper v2 | `db.version == 2`; `peopleToSplit` = José Pereira (1), Ana (3); a despesa de 2 passa a ter payerId 1; as de 3, 1 e a compartilhada intactas; `allPeople` com 1 "José Pereira"; chaves preenchidas; inserir "jose pereira" direto em `peopleToSplit` e em `allPeople` viola UNIQUE; o `sqlite_master` (tabelas e indices) e identico ao de um banco novo |
| CA-09 | logica | banco novo | inserir duas linhas com a mesma `nameKey` em cada tabela | a segunda e rejeitada |
| CA-10 | logica | (preservacao) suite do bill-split-v1 | `./gradlew testDebugUnitTest` | os 44 testes anteriores seguem verdes (fixtures que inserem nomes por SQL cru passam a gravar `nameKey`; mudanca tecnica, nao enfraquece assercao) |

## 5. Diagramas
```mermaid
flowchart TD
  A["Nome digitado"] --> B["PersonName.display: trim + espacos colapsados"]
  B --> C{"Vazio?"}
  C -- "sim" --> E["EMPTY_NAME"]
  C -- "nao" --> D["PersonName.key: sem acento, minusculas"]
  D --> F{"Chave ja em peopleToSplit?"}
  F -- "sim" --> G["PERSON_ALREADY_REGISTERED"]
  F -- "nao" --> H["Grava name + nameKey nas duas tabelas"]
```
```mermaid
sequenceDiagram
  participant H as BillSplitDbHelper
  participant DB as SQLite v1
  H->>DB: "ALTER TABLE ... ADD COLUMN nameKey"
  H->>DB: "UPDATE nameKey (PersonName.key)"
  H->>DB: "UPDATE expenses SET payerId = mantido"
  H->>DB: "DELETE duplicatas"
  H->>DB: "CREATE UNIQUE INDEX nameKey"
```

## 6. Riscos
- Migracao com dado real: transacao unica; falha desfaz tudo e o app segue no v1 (teste CA-08)
- Nome "canonico" no rateio e o primeiro cadastrado; o segundo jeito de escrever passa a ser rejeitado (decisao do desenvolvedor)
- Diacriticos fora de NFD (ß, æ, ø) nao sao unificados (fora do escopo)

## 7. Decisoes
- Chave calculada em Kotlin, nao em SQL (SQLite nao tem unaccent)
- `nameKey` sem COLLATE: ja vem minusculo e sem acento
- Exibicao guarda a grafia digitada (com espacos colapsados); so a comparacao usa a chave

## Decisoes de corte de escopo (pos-senior)
Pivo: senior SIM COM CONDICOES (2026-12-17). Code-review pos-senior: 5 nits, todos card (`cards/2026-12-17-follow-ups-accent-insensitive-names.md`, itens 2 a 7); nenhum virou criterio.

# SDD — Histórico de rateios, novo rateio, retomada e desfazer despesa

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-18 · **versao 3** (pedido do desenvolvedor: rateio vazio fora do historico; novo rateio volta ao menu)
> Categoria: **Mudanca arquitetural / novo modulo (history)** · Nivel: **SDD-L3**
> Classificacao: escopo = novo modulo history + persistence (schema v3) + people, expenses, split, menu; risco alto (arquivar/restaurar dados do rateio; auditoria nao pode perder acao); reversibilidade: migracao v3 so cria tabelas (dados existentes intactos), mas arquivar/restaurar movimenta dados -> L3.
> Aprovacoes: pre-aprovadas (bootstrap). Pedido do desenvolvedor: "Devemos poder desfazer o lançamento de uma despesa tambem e o ciclo todo ser recomeçavel, sem perder a auditoria do ultimo ciclo, entao devemos ter uma aba "Histórico de rateios" no menu onde a gente pode ver todas as ações. Na pagina "Ratear conta" devemos ter um botao, "Fazer novo rateio" em que começa um novo rateio zerando os valores e cadastro de pessoas. Mas todo o rateio anterior pode ser encontrado no historico e retomado se desejado. Apos clicar em "Fazer novo rateio" devemos exibir um dialogo de confirmacao explicando o que esse botao faz".
> Decisoes do desenvolvedor (2026-12-18): desfazer = **lista de despesas com desfazer** (qualquer uma, com confirmacao); novo rateio **mantem as sugestoes** (allPeople) e a lista "pessoas cadastradas" passa a mostrar so quem esta no rateio atual; retomar **reabre o rateio** (o atual vai intacto para o historico); tela de historico **segue o visual aprovado** (sem prototipo). Assinatura HMAC pendente, pelo desenvolvedor.
> Relacionados: `modules/app/sdd/IMPLEMENTED_bill-split-v1.md`, `modules/people/sdd/IMPLEMENTED_registered-people-list.md` (muda a fonte da lista), `modules/motion/sdd/IMPLEMENTED_seamless-language.md` (nova tela segue o re-render).
> Pedido v3 (2026-12-18): "Um rateio sem pessoas e sem valores nao deve ser salvo no historico e apos clicar em \"Fazer novo rateio\" o destino final deve ser o menu".
> altera-ui: sim (tela nova + botoes e listas em 3 telas; componentes aprovados)

## 1. Contexto e delta
O app tem um unico rateio implicito: `peopleToSplit` e `expenses` acumulam para sempre. Nao ha como desfazer uma despesa, comecar de novo nem consultar o que foi feito.

## 2. Escopo
Dentro:
- Rateios numerados (`splits`), exatamente um ativo. `peopleToSplit` e `expenses` continuam sendo o rateio ATIVO (semantica do enunciado).
- Log de auditoria por rateio, escrito na mesma transacao de cada acao: pessoa entrou, pessoa saiu (excluida), despesa lancada, despesa desfeita, rateio iniciado, rateio arquivado, rateio retomado.
- Lancar Despesas lista as despesas do rateio atual; cada uma pode ser desfeita (confirmacao). Desfeita sai do calculo e fica no log.
- Ratear Conta ganha "Fazer novo rateio" com confirmacao explicativa: arquiva o atual (foto de pessoas e despesas + log) e comeca um rateio vazio. Sugestoes de nome continuam.
- Menu ganha "Histórico de rateios": lista de rateios (mais novo primeiro, ATUAL marcado, data de inicio, pessoas, total por moeda); tocar abre o log do rateio; "Retomar este rateio" (confirmacao) arquiva o atual e restaura o escolhido.
- A lista "pessoas cadastradas" (Cadastro) mostra os participantes do rateio atual.
Decisao: acoes anteriores a v3 nao tem auditoria (o rateio migrado aparece com o log vazio); nao ha como reconstruir o que nunca foi registrado.
Fora: apagar rateio do historico; editar despesa; exportar historico; limite de tamanho do historico.

## 3. Contrato tecnico
Schema v3 (so cria tabelas; onCreate = v1 + v2 + v3):
```sql
CREATE TABLE splits (_id INTEGER PRIMARY KEY AUTOINCREMENT, startedAt TEXT NOT NULL, active INTEGER NOT NULL CHECK (active IN (0,1)));
CREATE UNIQUE INDEX idx_splits_active ON splits(active) WHERE active = 1;
CREATE TABLE splitPeople (splitId INTEGER NOT NULL REFERENCES splits(_id), position INTEGER NOT NULL, name TEXT NOT NULL, nameKey TEXT NOT NULL, PRIMARY KEY (splitId, nameKey));
CREATE TABLE splitExpenses (_id INTEGER PRIMARY KEY AUTOINCREMENT, splitId INTEGER NOT NULL REFERENCES splits(_id), amountCents INTEGER NOT NULL CHECK (amountCents > 0), currency TEXT NOT NULL CHECK (currency IN ('BRL','USD')), shared INTEGER NOT NULL CHECK (shared IN (0,1)), payerKey TEXT, CHECK ((shared = 1 AND payerKey IS NULL) OR (shared = 0 AND payerKey IS NOT NULL)));
CREATE TABLE auditLog (_id INTEGER PRIMARY KEY AUTOINCREMENT, splitId INTEGER NOT NULL REFERENCES splits(_id), at TEXT NOT NULL, action TEXT NOT NULL CHECK (action IN ('SPLIT_STARTED','SPLIT_ARCHIVED','SPLIT_RESUMED','PERSON_ADDED','PERSON_REMOVED','EXPENSE_ADDED','EXPENSE_UNDONE')), personName TEXT, amountCents INTEGER, currency TEXT, shared INTEGER);
INSERT INTO splits (startedAt, active) VALUES (<agora local>, 1);   -- dados existentes viram o rateio #1
```
```kotlin
// domain
enum class AuditAction { SPLIT_STARTED, SPLIT_ARCHIVED, SPLIT_RESUMED, PERSON_ADDED, PERSON_REMOVED, EXPENSE_ADDED, EXPENSE_UNDONE }
data class AuditEntry(val at: String, val action: AuditAction, val personName: String?, val amountCents: Long?, val currency: Currency?, val shared: Boolean?)
data class SplitSummary(val id: Long, val number: Int, val startedAt: String, val active: Boolean, val people: Int, val totals: Map<Currency, Long>)
data class ExpenseLine(val id: Long, val amountCents: Long, val currency: Currency, val shared: Boolean, val payerName: String?)
interface SplitHistoryRepository { suspend fun summaries(): List<SplitSummary>; suspend fun audit(splitId: Long): List<AuditEntry>; suspend fun startNew(): Outcome<Unit>; suspend fun resume(splitId: Long): Outcome<Unit> }
interface ExpenseRepository { ...; suspend fun lines(): List<ExpenseLine>; suspend fun undo(id: Long): Outcome<Unit> }
// casos de uso: ListSplitHistory, GetSplitAudit, StartNewSplit, ResumeSplit, ListExpenseLines, UndoExpense
```
- **Rateio vazio** (sem pessoas e sem despesas) nunca vai para o historico: ao sair dele (novo rateio ou retomar outro) ele e descartado com o seu log; `startNew` com o ativo vazio nao faz nada; `summaries` nao lista o ativo enquanto vazio. O numero exibido e a posicao entre os listados (mais antigo = 1), entao descartes nao abrem buraco na numeracao.
- Depois de confirmar "Fazer novo rateio", Ratear Conta fecha com a transicao de volta (BACK) e o usuario cai no menu.
- Toda escrita (cadastrar, excluir pessoa, lancar, desfazer, iniciar, retomar) grava a linha de `auditLog` do rateio ativo na MESMA transacao; falha -> rollback de tudo e `STORAGE_FAILURE`.
- `startNew`: foto do ativo (apaga foto antiga dele; copia `peopleToSplit` por `_id` e `expenses` por `_id`, pagador por `nameKey`) -> log SPLIT_ARCHIVED -> active=0 -> limpa `expenses` e `peopleToSplit` -> cria rateio ativo -> log SPLIT_STARTED. `allPeople` intocada.
- `resume(id)`: id ativo ou inexistente -> Success sem efeito. Senao: arquiva o ativo como acima -> restaura a foto de id (pessoas na ordem `position`, `allPeople` INSERT OR IGNORE — quem foi excluido entre ciclos volta as sugestoes, despesas na ordem com pagador mapeado por `nameKey`) -> apaga a foto de id -> active=1 -> log SPLIT_RESUMED.
- `undo(id)`: grava EXPENSE_UNDONE (valor, moeda, compartilhada, nome do pagador) e apaga a despesa; id inexistente -> Success sem efeito.
- Resumo do ativo vem das tabelas vivas; dos arquivados, da foto. Totais por moeda sem conversao. Historico ordenado por `_id` decrescente.
- UI: `ConfirmDialog` (DialogFragment brutalista generico: mensagem, rotulo, chave de resultado, id). Menu: "04 Histórico de rateios", "05 Configurações". `HistoryActivity` (MotionActivity, configChanges locale) com linhas expansiveis (expandido no SavedStateHandle), log formatado por idioma (`history_date_pattern`), botao "Retomar este rateio" so em arquivados. `SplitActivity`: `btnNewSplit` "Fazer novo rateio" sempre visivel. `AddExpenseActivity`: lista `llExpenses` com X por linha.

## 4. Criterios de aceite
| ID | Trilha | Precondicao | Gatilho | Postcondicao observavel |
|---|---|---|---|---|
| HS-01 | logica | banco novo | abrir | exatamente 1 rateio, ativo; log vazio; historico vazio (o ativo vazio nao e listado) |
| HS-02 | logica | rateio ativo | cadastrar Maria, Jose; lancar 45,00 compartilhada e 10,00 paga por Jose; excluir Maria | log do ativo em ordem: PERSON_ADDED Maria, PERSON_ADDED Jose, EXPENSE_ADDED 4500 BRL shared, EXPENSE_ADDED 1000 BRL Jose, PERSON_REMOVED Maria |
| HS-03 | logica | exemplo do enunciado (Maria, Jose, Pedro; 45 + 15 compartilhadas; 10 do Jose) | desfazer a de 10,00 | rateio 20,00/20,00/20,00; `lines()` sem ela; log EXPENSE_UNDONE 1000 BRL Jose; desfazer id inexistente -> Success |
| HS-04 | logica | exemplo do enunciado | `startNew()` | pessoas e despesas atuais vazias; lista de cadastradas vazia; `SuggestNames("ma")` = [Maria]; historico: so o anterior (o novo, vazio, nao e listado); o anterior com 3 pessoas e total {BRL: 7000}; log do anterior termina em SPLIT_ARCHIVED; log do novo = [SPLIT_STARTED] |
| HS-05 | logica | HS-04 seguido de cadastrar Ana e lancar 5,00 do Ana | `resume(anterior)` | participantes Maria, Jose, Pedro (mesma ordem); rateio 20/30/20; o de Ana arquivado com 1 pessoa e {BRL: 500}; log do retomado preserva as entradas antigas e termina em SPLIT_RESUMED |
| HS-06 | logica | — | `resume(ativo)`; `resume(999)` | Success; nada muda; nenhum log novo |
| HS-07 | logica | banco v2 em arquivo com pessoas e despesas | abrir com helper v3 | versao 3; 1 rateio ativo; dados intactos; schema identico ao de um banco novo |
| HS-05b | logica | exemplo; desfazer 10,00 | novo; retomar; novo de novo | 20/20/20 apos retomar; foto do anterior com 3 pessoas e {BRL: 6000}, sem duplicar; EXPENSE_UNDONE segue no log |
| HS-05c | logica | despesas 10,00 BRL e 3,50 USD | novo | totais do arquivado {BRL: 1000, USD: 350} |
| HS-08 | logica | exemplo; falha forcada no ultimo passo (criar o rateio novo) | `startNew()` | Failure STORAGE_FAILURE; pessoas, despesas, rateio ativo e log intactos; nenhuma foto gravada |
| HS-18 | logica | exemplo; gravacao do log falhando | cadastrar Ana; desfazer 10,00 | as duas falham; Ana nao entra e a despesa fica |
| HS-19 | logica | 3 rateios | `summaries()` | mais novo primeiro (id decrescente) |
| HS-21 | logica | rateio ativo vazio | `startNew()` | Success; continua 1 rateio, o mesmo ativo; nenhuma foto; nenhum log novo |
| HS-22 | logica | exemplo arquivado; ativo novo onde Ana entrou e saiu (vazio) | retomar o exemplo | o rateio vazio e descartado com o log; historico lista so o retomado |
| HS-23 | logica | rateios com conteudo #1 e #2; um vazio descartado entre eles | `summaries()` | numeros 2 e 1 (sem buraco), mais novo primeiro |
| HS-24 | ui | banco novo | abrir o Historico | `history_empty` visivel |
| HS-25 | ui | Historico com um rateio | ler o cabecalho da linha; tocar; tocar numa linha do log | so o cabecalho e clicavel; stateDescription `history_collapsed` -> `history_expanded`; tocar no log nao recolhe |
| HS-26 | logica | VM de Historico; log de A demora mais que o de B | `toggle(A)` e logo `toggle(B)` | o log exibido e sempre o de B, nunca o de A |
| HS-20 | logica | Maria arquivada no rateio 1; no 2 Maria entra e e excluida (sai das sugestoes) | retomar o 1 | Maria volta aos participantes e as sugestoes |
| HS-09 | logica | VM de Ratear com o exemplo | `startNew()` | evento NewSplitStarted |
| HS-10 | logica | VM de Lancar | adicionar 10,00; desfazer | `expenses` com 1 linha e depois vazia; evento Undone |
| HS-11 | logica | VM de Historico com 2 rateios | init; `toggle(id)`; `resume(id)` | resumos carregados; log do id carregado; evento Resumed e o ativo muda |
| HS-12 | ui | menu | tocar "Histórico de rateios" | abre HistoryActivity (FORWARD) |
| HS-13 | ui | Ratear com o exemplo | "Fazer novo rateio"; Cancelar; de novo e Confirmar | dialogo com `split_new_message`; Cancelar mantem as linhas; Confirmar fecha a tela com a transicao BACK (volta ao menu) e o historico tem o anterior |
| HS-14 | ui | Lancar com 2 despesas | tocar X da de 10,00; Confirmar | dialogo com o valor e o pagador; linha some; feedback `expense_undone` |
| HS-15 | ui | Historico com 2 rateios | tocar no arquivado; "Retomar este rateio"; Confirmar | log aparece ("Maria entrou no rateio"); depois o marcador ATUAL passa para ele |
| HS-16 | ui | Historico com uma linha expandida | rotacao e troca de idioma | linha segue expandida; textos no idioma novo |
| HS-17 | logica | (preservacao) suite atual | `./gradlew testDebugUnitTest` | verde; ajustes tecnicos: AN CA-08 espera versao 3; RP-01 cadastra via caso de uso (a lista agora vem do rateio atual); LC-01 inclui HistoryActivity |

## 5. Diagramas
```mermaid
sequenceDiagram
  participant U as Usuario
  participant S as Ratear Conta
  participant R as SplitHistoryRepository
  participant DB as SQLite
  U->>S: Fazer novo rateio
  S->>U: Dialogo explicativo
  U->>S: Confirmar
  S->>R: startNew()
  R->>DB: BEGIN
  R->>DB: foto peopleToSplit/expenses -> splitPeople/splitExpenses
  R->>DB: log SPLIT_ARCHIVED; active=0
  R->>DB: DELETE expenses, peopleToSplit
  R->>DB: novo split active=1; log SPLIT_STARTED
  R->>DB: COMMIT
  S->>U: Estado vazio
```
```mermaid
stateDiagram-v2
  [*] --> Ativo: banco novo / migracao
  Ativo --> Arquivado: Fazer novo rateio / Retomar outro
  Arquivado --> Ativo: Retomar este rateio
```

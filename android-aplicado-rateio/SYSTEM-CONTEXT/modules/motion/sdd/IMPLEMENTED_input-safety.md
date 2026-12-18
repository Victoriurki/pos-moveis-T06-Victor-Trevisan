# SDD — Clique duplo, colar e idempotência

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-18 · **versao 3** (ajustes do test-review e condicoes do senior)
> Categoria: **Correcao/Evolucao em multiplos modulos** · Nivel: **SDD-L2**
> Classificacao: escopo = base de telas (motion), todos os botoes, campos de nome e valor, expenses (chave de idempotencia, schema v4); risco medio (gravacao duplicada de despesa; navegacao duplicada); reversivel (v4 so acrescenta coluna e indice) -> L2.
> Aprovacoes: pre-aprovadas (bootstrap). Pedidos do desenvolvedor: "devemos proteger contra clique duplo e \"colar\" nos campos"; "coloque idempotencia". Assinatura HMAC pendente, pelo desenvolvedor.
> Relacionados: `modules/history/sdd/IMPLEMENTED_split-history.md`, `modules/app/sdd/IMPLEMENTED_bill-split-v1.md` (CA-42 duplo toque em Adicionar), `modules/expenses/sdd/IMPLEMENTED_amount-mask.md`.
> altera-ui: sim (comportamento; nada visual)

## 1. Contexto e delta
Medido no codigo: um toque duplo num botao do menu abre a mesma tela duas vezes (nada impede o segundo `startActivity`); "Cadastrar" nao tem trava de envio em andamento (o segundo toque devolve "ja esta no rateio" logo depois do sucesso); "Ver pessoas cadastradas" com toque duplo abre e fecha. Os campos aceitam colar (menu de contexto, arrastar e soltar). A protecao de "Adicionar Despesa" e so em memoria: nao ha chave que impeca gravar duas vezes o mesmo envio.

## 2. Escopo
Dentro:
- **Clique duplo**: em cada tela, um toque aceito bloqueia qualquer outro toque protegido da mesma tela por `click_guard_ms` (600 ms): botoes, setas de voltar, X de excluir/desfazer, cabecalhos do historico, botoes dos dialogos.
- **Envio em andamento**: Cadastrar ganha a mesma trava de Adicionar (um envio por vez).
- **Colar bloqueado** em `etName` e `etAmount`: conteudo vindo da area de transferencia ou de arrastar e soltar e descartado (OnReceiveContentListener). Digitar segue normal.
- **Idempotencia**: cada envio de despesa leva uma chave (`requestId`, UUID guardado no SavedStateHandle, trocado a cada sucesso e sempre que o conteudo do formulario muda: valor, compartilhada, pagador, moeda). Reenviar a mesma chave devolve a despesa ja gravada (os dados gravados, nao os reenviados), sem segunda linha nem segundo registro no log. As demais escritas ja sao idempotentes por regra e passam a ter isso testado: cadastrar o mesmo nome (rejeitado pela chave do nome), excluir quem nao existe, desfazer o que nao existe, novo rateio com o atual vazio, retomar o ativo.
Risco residual aceito: o chip de area de transferencia do teclado (ex.: Gboard) envia texto comum e NAO e bloqueado; no valor, a mascara limpa o que nao for digito.
Fora: o voltar do sistema (gesto/botao) nao entra no guarda — o sistema ja serializa; colar em API < 31 passa pelo helper do AppCompat e nao tem teste dedicado (exigiria baixar outro runtime do Robolectric); distinguir sugestao de area de transferencia digitada pelo teclado (chega como texto comum); chave de idempotencia para cadastro de pessoa (a unicidade do nome ja garante).

## 3. Contrato tecnico
```kotlin
class ClickGuard(private val windowMs: Long, private val now: () -> Long = SystemClock::uptimeMillis) { fun accept(): Boolean }
// MotionActivity: protected fun View.onSafeClick(block: () -> Unit)  — um ClickGuard por tela; setas de voltar tambem
// ConfirmDialog/DeletePersonDialog: o proprio ClickGuard
fun TextView.blockPaste()  // ViewCompat.setOnReceiveContentListener(text/*): descarta SOURCE_CLIPBOARD e SOURCE_DRAG_AND_DROP
interface ExpenseRepository { suspend fun add(amountCents, currency, shared, payerId, requestId: String? = null): Outcome<Expense> }
class AddExpense { suspend operator fun invoke(amountText, shared, payerId, requestId: String? = null) }
```
- Schema v4: `ALTER TABLE expenses ADD COLUMN requestId TEXT` + `CREATE UNIQUE INDEX idx_expenses_requestId ON expenses(requestId)` (NULL nao conflita). `onCreate` = v1+v2+v3+v4.
- `ExpenseDao.insert(..., requestId)`: na transacao, se a chave ja existe devolve o id existente sem gravar nem logar; senao grava e loga.
- Fotos e restauracao nao carregam a chave (despesas restauradas ficam com NULL).

## 4. Criterios de aceite
| ID | Trilha | Precondicao | Gatilho | Postcondicao observavel |
|---|---|---|---|---|
| IS-01 | logica | ClickGuard 600 ms | aceitar em t=0, t=300, t=700 | true, false, true |
| IS-02 | ui | menu | dois toques seguidos em Configuracoes; depois Configuracoes e Historico seguidos | uma unica tela aberta em cada caso |
| IS-03 | ui | menu | toque; passar 1 s; toque | duas telas abertas (o guarda nao trava para sempre) |
| IS-04 | ui | Lancar com valor e compartilhada | dois toques em Adicionar | uma despesa |
| IS-05 | ui | Cadastro com Maria e Pedro | dois toques em "Ver pessoas cadastradas" | lista aberta |
| IS-06 | logica | VM de Cadastro com "Ana" digitado e IO lento | `register()` duas vezes | um evento Registered, nenhum Error; uma pessoa |
| IS-07 | ui | area de transferencia com "Maria" / "1234" | colar em `etName` e `etAmount` vazios; depois com "Ana" e "4,50"; arrastar "Pedro" para o nome | campos vazios seguem vazios; "Ana" e "4,50" nao mudam |
| IS-08 | logica | — | `AddExpense("10,00", shared, null, "req-1")` duas vezes | as duas Success com o mesmo id; uma despesa; um EXPENSE_ADDED |
| IS-09 | logica | VM de Lancar com repositorio que registra a chave | recriar o VM; adicionar com falha; adicionar com sucesso | a chave chega ao repositorio; sobrevive a recriacao; a falha mantem a chave (o retry reusa); o sucesso troca a chave |
| IS-10 | logica | exemplo do enunciado | cadastrar Maria de novo; excluir "Ninguem" duas vezes; desfazer a mesma despesa duas vezes; novo rateio duas vezes; retomar o ativo | uma Maria; Success sem efeito; um EXPENSE_UNDONE; um unico arquivado; nada muda |
| IS-12 | ui | Ratear Conta | seta de voltar e, na mesma janela, "Fazer novo rateio" | a tela fecha e nenhuma confirmacao abre |
| IS-13 | ui | ConfirmDialog e DeletePersonDialog abertos | dois toques em confirmar | um unico resultado em cada |
| IS-14 | logica | despesa gravada com a chave K e o processo morreu antes da chave nova | o formulario volta com K; o usuario muda o valor e adiciona | a chave troca; as duas despesas ficam gravadas |
| IS-15 | ui | Cadastro com "Ana" | "Concluido" do teclado e logo o botao Cadastrar | um cadastro, feedback de sucesso (sem "nome vazio") |
| IS-11 | logica | (preservacao) suite atual | `./gradlew testDebugUnitTest` | verde; ajuste tecnico: AN CA-08 e HS-07 esperam versao 4 |

# SDD — Detalhamento do valor de cada pessoa em Ratear Conta

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-18 · **versao 2** (ajustes do test-review)
> Categoria: **Feature nova dentro de modulo existente** · Nivel: **SDD-L2**
> Classificacao: escopo = split (dominio do calculo, caso de uso, VM, tela); risco medio (o detalhamento precisa somar exatamente o valor exibido; centavos de sobra); sem persistencia nova; reversivel -> L2.
> Aprovacoes: pre-aprovadas (bootstrap). Pedido do desenvolvedor: "Ao clicar no nome de cada pessoa na pagina ratear conta, devemos mostrar tudo o que compoe o valor da mesma forma que fizemos no historico de rateios". Visual: mesmo padrao do Historico (linha expansivel, cabecalho clicavel). Assinatura HMAC pendente, pelo desenvolvedor.
> Relacionados: `modules/app/sdd/IMPLEMENTED_bill-split-v1.md` (regra do rateio e dos centavos), `modules/history/sdd/IMPLEMENTED_split-history.md` (padrao de linha expansivel), `modules/expenses/sdd/IMPLEMENTED_expense-description.md`, `modules/split/sdd/IMPLEMENTED_rate-label.md`.
> altera-ui: sim (linhas expansiveis na lista do rateio)

## 1. Contexto e delta
Ratear Conta mostra so o total de cada pessoa. A regra (compartilhadas divididas igualmente; sobra de centavos do TOTAL compartilhado vai, um centavo cada, aos primeiros cadastrados; individuais integralmente ao pagador; conversao despesa a despesa) nao fica visivel.

## 2. Escopo
Dentro:
- Tocar no cabecalho da linha de uma pessoa abre/fecha o detalhamento (uma pessoa aberta por vez; estado anunciado; aberto sobrevive a rotacao e troca de idioma; toque protegido pelo guarda da tela).
- Itens, na ordem de lancamento das despesas:
  - compartilhada: valor da despesa ÷ numero de pessoas = parte (parte = divisao inteira, sem o centavo de sobra; aparece mesmo quando a parte e R$ 0,00, para explicar o ajuste);
  - so dela: valor integral;
  - com descricao: "descricao — item";
  - em outra moeda: "valor original → valor convertido" (mesma cotacao do rateio);
  - por ultimo, se houver: "Ajuste de centavos da divisão: + X" = (parte compartilhada da pessoa no rateio) − (soma das partes inteiras).
- Pessoa sem nada a pagar: "Nada a pagar neste rateio."
- **Invariante**: a soma dos itens de cada pessoa e exatamente o valor exibido para ela.
Fora: mudar a regra de distribuicao de centavos; detalhar no Historico por pessoa.

## 3. Contrato tecnico
```kotlin
// domain (puro)
sealed interface ShareItem {
  val amountCents: Long
  data class SharedPart(val expenseId: Long, val description: String?, val original: Money?, val totalCents: Long, val people: Int, override val amountCents: Long) : ShareItem
  data class OwnExpense(val expenseId: Long, val description: String?, val original: Money?, override val amountCents: Long) : ShareItem
  data class RoundingAdjustment(override val amountCents: Long) : ShareItem
}
data class OriginalAmount(val cents: Long, val currency: Currency)   // presente so quando houve conversao
object ShareBreakdown { fun of(participants, expenses /*ja convertidas*/, originals: Map<Long, OriginalAmount>): Map<Long, List<ShareItem>> }
data class SplitResult(..., val breakdown: Map<Long, List<ShareItem>> = emptyMap())
```
(`Money?` acima = `OriginalAmount?`.)
- `CalculateSplit` monta o detalhamento a partir das despesas convertidas e guarda o original das convertidas.
- `SplitViewModel(state: SavedStateHandle, calculateSplit, startNewSplit)`: `ShareRow(personId, name, formattedAmount, items, currency)`; `expandedId: StateFlow<Long?>` (SavedStateHandle); `toggle(personId)`.
- Tela: `item_share_row` vira cabecalho (`shareHeader`) + `llBreakdown`; textos `split_item_*` em pt/en.

## 4. Criterios de aceite
| ID | Trilha | Precondicao | Gatilho | Postcondicao observavel |
|---|---|---|---|---|
| SB-01 | logica | exemplo do enunciado com descricoes ("Jantar" 45,00 e 15,00 compartilhadas; "Bebida" 10,00 do José) | `ShareBreakdown.of` | Maria: [Jantar 4500÷3=1500, 1500÷3=500] = 2000; José: os mesmos + OwnExpense Bebida 1000 = 3000; Pedro = 2000 |
| SB-02 | logica | 3 pessoas; compartilhadas 10,00 e 10,00 | `of` | partes 333+333 para todos; ajuste +1 para as duas primeiras e nenhum para a terceira; somas = 667, 667, 666 |
| SB-03 | logica | 300 rateios aleatorios (1–6 pessoas, 0–8 despesas, valores 1–99999, compartilhadas e individuais) | `of` e `SplitCalculator.split` | para cada pessoa, soma dos itens == valor do split; ajuste nunca negativo; itens na ordem de lancamento com o ajuste por ultimo |
| SB-04 | logica | moeda BRL; Maria e Ana; compartilhadas US$ 3,50, US$ 0,01, US$ 0,01 e R$ 10,00; cotacao 5,7361 | `CalculateSplit` | original US$ 3,50 e total 2008; cada US$ 0,01 vira 6 (conversao despesa a despesa); a de R$ sem original; somas == valores |
| SB-05 | logica | VM com o exemplo | carregar; `toggle(José)`; recriar com o mesmo SavedStateHandle; `toggle(José)` | linhas trazem os itens; José aberto; continua aberto apos recriar; fecha no segundo toggle |
| SB-06 | ui | Ratear com o exemplo | tocar no cabecalho do José | detalhamento visivel com 3 linhas na ordem ("Jantar — Compartilhada: R$ 45,00 ÷ 3 = R$ 15,00", ..., "Bebida — Só sua: R$ 10,00"); stateDescription aberto; tocar de novo fecha |
| SB-07 | ui | Ratear com 3 pessoas e 10,00 + 10,00 compartilhadas | abrir a primeira pessoa | ultima linha "Ajuste de centavos da divisão: + R$ 0,01" |
| SB-08 | ui | José aberto | rotacao; troca para `en` | continua aberto; textos em ingles |
| SB-10 | ui | Ana sem despesas; Bia com uma so dela | abrir a Ana | "Nada a pagar neste rateio." |
| SB-09 | logica | (preservacao) | `./gradlew testDebugUnitTest` | verde; ajuste tecnico: construtor do SplitViewModel com SavedStateHandle |

# SDD — Campo de valor com máscara de centavos por moeda

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 · **versao 1**
> Categoria: **Correcao** · Nivel: **SDD-L1**
> Classificacao: escopo = modulo expenses (campo de valor da tela Lancar Despesas); risco = baixo; sem persistencia nova, sem integracao externa; reversivel (so UI + funcao pura) -> L1.
> Aprovacoes: pre-aprovadas pelo desenvolvedor (entrevista de bootstrap). Relato do desenvolvedor: "O campo de valor em reais nao se adapta corretamente ao local currency e permite a digitacao livre de caracteres , e . indiscriminadamente e permite zero a esquerda". Assinatura HMAC pendente, executada pelo desenvolvedor.
> SDD relacionado: `modules/app/sdd/IMPLEMENTED_bill-split-v1.md` (CA-13..CA-15, CA-25; `Money.parse` segue inalterado).
> altera-ui: sim (comportamento de digitacao; nenhum token visual novo)

## 1. Contexto e delta
O `etAmount` usa `inputType="numberDecimal"`: o teclado oferece `,` e `.` livremente, aceita "0012", "1,,2", "1.2.3", e o texto exibido nao segue os separadores da moeda escolhida (BRL `1.234,56`, USD `1,234.56`). Erros so aparecem ao tocar em Adicionar.

## 2. Escopo
Dentro: mascara de centavos (estilo caixa eletronico) no campo de valor: o usuario digita apenas digitos, e o campo mostra sempre o valor formatado com os separadores da moeda atual; reformatar o valor digitado quando a moeda muda.
Fora: conversao de valor ao trocar moeda (os digitos sao mantidos, so os separadores mudam), valores negativos, mudanca visual.

## 3. Contrato tecnico
```kotlin
// domain (Kotlin puro)
object AmountMask {
  const val MAX_DIGITS = 11                         // 999.999.999,99 = teto do Money.parse (9 inteiros + 2 centavos)
  fun apply(raw: String, currency: Currency): String
  // 1. mantem so os digitos de raw; 2. remove zeros a esquerda; 3. corta em MAX_DIGITS (descarta os excedentes do fim);
  // 4. vazio -> ""; senao Money.formatNumber(digitos.toLong(), currency) (centavos, sem simbolo)
}
object Money { fun formatNumber(cents: Long, currency: Currency): String } // "1.234,56" / "1,234.56"; format() passa a usa-la
```
- `AddExpenseViewModel.onAmountChanged(text): String` grava e devolve `AmountMask.apply(text, currency.value)`.
- `AddExpenseViewModel.load()` reaplica a mascara ao valor salvo com a moeda recarregada.
- `etAmount`: `inputType="number"` (teclado so de digitos); a Activity regrava o texto mascarado e poe o cursor no fim. Colar "12,50" vira "12,50" (digitos 1250).
- Saida sempre aceita por `Money.parse` com o mesmo valor em centavos (BRL e USD).

## 4. Criterios de aceite
| ID | Trilha | Gatilho | Postcondicao observavel |
|---|---|---|---|
| AM-01 | logica | `apply` BRL de "", "0", "000", "abc", "5", "45", "450", "0450", "123456" | "", "", "", "", "0,05", "0,45", "4,50", "4,50", "1.234,56" |
| AM-02 | logica | `apply` USD de "5", "123456", "0450" | "0.05", "1,234.56", "4.50" |
| AM-03 | logica | `apply` BRL de "1,2.3.4,5", "R$ 12,50", "1.234,5" | "123,45", "12,50", "123,45" |
| AM-04 | logica | `apply` BRL de 12 digitos "999999999999" | "999.999.999,99" (12o digito descartado) |
| AM-05 | logica | para varias entradas e as duas moedas | `apply` e idempotente e `Money.parse(apply(x))` = centavos dos digitos |
| AM-06 | logica | VM em BRL: `onAmountChanged("4,5.")` | devolve e expoe "0,45" |
| AM-07 | logica | VM em BRL com "12,34"; moeda vira USD; `load()` | `amount` = "12.34" |
| AM-08 | ui | tela Lancar Despesas | `etAmount` aceita so digitos (classe numero sem flag decimal); digitar "0450" mostra "4,50" com cursor no fim |
| AM-09 | logica | (preservacao) suite atual | `./gradlew testDebugUnitTest` verde |

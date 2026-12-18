# Modulo expenses (Q3)
atualizado: 2026-12-18 · documentação técnica: [../documentation/expenses.md](../documentation/expenses.md)
> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · atualizado em 2026-12-17 11:25 -0300 · base: constitution v3 · SDD `modules/app/sdd/bill-split-v1.md` v3 · tokens: ~5200
- `ui.expense.AddExpenseActivity` + `AddExpenseViewModel`: Valor, CheckBox Despesa Compartilhada (desabilita o Spinner), Spinner Quem Paga, botao Adicionar Despesa
- `AddExpense`: parse na moeda atual (`Money.parse`), grava `expenses` com a moeda do lancamento
- Estado do formulario em SavedStateHandle (rotacao)

## Campo de valor (SDD `expenses/sdd/IMPLEMENTED_amount-mask.md`)
- Mascara de centavos `domain.AmountMask`: so digitos, sem zero a esquerda, ate 11 digitos, separadores da moeda atual ("450" -> "4,50" / "4.50"); reaplicada quando a moeda muda. `etAmount` usa `inputType="number"`.

## Descricao opcional (SDD `expenses/sdd/IMPLEMENTED_expense-description.md`)
- Campo "Descricao (opcional)" ate 140 unidades UTF-16 (limite do Pix), normalizada (espacos colapsados; em branco = NULL); aparece na lista, no log do historico e na foto/retomada; schema v5.

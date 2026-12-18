# Modulo split (Q4)
> atualizado: 2026-12-18 · documentação detalhada: [../documentation/split.md](../documentation/split.md)
> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · atualizado em 2026-12-17 11:25 -0300 · base: constitution v3 · SDD `modules/app/sdd/bill-split-v1.md` v3 · tokens: ~5200
- `ui.split.SplitActivity` + `SplitViewModel` (Loading/Empty/Error/Ready) + RecyclerView "Nome - valor"
- `CalculateSplit`: converte cada despesa para a moeda de exibicao (`CurrencyConverter`) e chama `SplitCalculator` (resto de centavos aos primeiros; soma exata)
- Exemplo do enunciado: Maria R$ 20,00 · Jose R$ 30,00 · Pedro R$ 20,00

## Rotulo da cotacao (SDD `split/sdd/IMPLEMENTED_rate-label.md`)
- Quando ha conversao, o rodape do total mostra "Cotação usada: US$ 1 = R$ 5,7361 · 17/12/2026 09:05" (`domain.RateText`; padrao de data em `rate_date_pattern` por idioma).

## Detalhamento por pessoa (SDD `split/sdd/IMPLEMENTED_share-breakdown.md`)
- Tocar no nome abre o que compoe o valor (`domain.ShareBreakdown`): parte inteira de cada compartilhada, despesas so da pessoa, conversao (original -> convertido) e, por ultimo, o ajuste de centavos da divisao; a soma e exatamente o valor exibido.

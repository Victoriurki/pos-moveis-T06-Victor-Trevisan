# SDD — Cotação usada: valor e data no formato do idioma

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 · **versao 1**
> Categoria: **Correcao** · Nivel: **SDD-L1**
> Classificacao: escopo = tela Ratear Conta (modulo split) + funcao pura de formatacao; risco baixo; sem rede/persistencia nova; reversivel -> L1.
> Aprovacoes: pre-aprovadas (bootstrap). Relatos do desenvolvedor: "Nao achei a cotacao utilizada em nenhum lugar"; "o formato de data tambem esta incorreto no sumario de total amount"; "o valor utilizado R$5,00 / dolar tambem nao aparece, devemos mostra-lo". Assinatura HMAC pendente, pelo desenvolvedor.
> SDD relacionado: `modules/app/sdd/IMPLEMENTED_bill-split-v1.md` (CA-17..CA-21, CA-34).
> altera-ui: sim (texto do rotulo; sem token visual novo)

## 1. Contexto e delta
O rodape do total mostra "Cotação USD-BRL usada: 2026-12-17 09:00:00": a `create_date` crua da AwesomeAPI (formato ISO, igual em pt e en) e nenhum valor da cotacao. O rotulo so aparece quando ha despesa em moeda diferente da exibida (so entao a cotacao e usada).

## 2. Escopo
Dentro: mostrar o valor (BRL por 1 USD, 4 casas, separadores do real) e a data/hora no formato do idioma; reformatar ao trocar idioma.
Fora: mostrar cotacao quando nenhuma conversao foi feita; conversao de fuso (a data e exibida no horario informado pela fonte, Brasilia).

## 3. Contrato tecnico
```kotlin
object RateText {                                   // domain, Kotlin puro
  fun brlPerUsd(rate: ExchangeRate): String         // 5_736_100 micros -> "R$ 5,7361" (4 casas, HALF_UP)
  fun quotedAt(raw: String, pattern: String, locale: Locale): String  // "yyyy-MM-dd HH:mm:ss" -> pattern; invalido -> raw
}
```
- `SplitState.Ready.rateQuotedAt: String?` vira `rate: ExchangeRate?` (formatacao na Activity, com recursos do idioma atual).
- Strings: `split_rate_info` = "Cotação usada: US$ 1 = %1$s · %2$s" / "Rate used: US$1 = %1$s · %2$s"; `rate_date_pattern` = "dd/MM/yyyy HH:mm" / "MMM d, yyyy h:mm a".

## 4. Criterios de aceite
| ID | Trilha | Gatilho | Postcondicao observavel |
|---|---|---|---|
| RL-01 | logica | `brlPerUsd` de 5_736_100, 5_000_000, 5_736_150 micros | "R$ 5,7361", "R$ 5,0000", "R$ 5,7362" |
| RL-02 | logica | `quotedAt("2026-12-17 09:05:00", "dd/MM/yyyy HH:mm", pt-BR)`, `(..., "MMM d, yyyy h:mm a", en)`, `("x", ...)`, `("", ...)` | "17/12/2026 09:05", "Dec 17, 2026 9:05 AM", "x", "" |
| RL-03 | logica | split com conversao (CA-34) | `Ready.rate` = a cotacao usada; sem conversao, `rate` = null |
| RL-04 | ui | moeda BRL, despesa em USD, cotacao 5,7361 de 2026-12-17 09:05:00 em cache do dia, tela em pt-BR; depois troca para en | rotulo "Cotação usada: US$ 1 = R$ 5,7361 · 17/12/2026 09:05"; apos troca "Rate used: US$1 = R$ 5,7361 · Dec 17, 2026 9:05 AM" |
| RL-05 | logica | (preservacao) suite atual | verde; CA-34 passa a ler `rate` em vez de `rateQuotedAt` (mesma assercao) |

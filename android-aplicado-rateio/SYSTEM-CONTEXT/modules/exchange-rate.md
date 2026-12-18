# Modulo exchange-rate (integracao externa)
atualizado: 2026-12-18 · documentação: [../documentation/exchange-rate.md](../documentation/exchange-rate.md)
> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · atualizado em 2026-12-17 11:25 -0300 · base: constitution v3 · SDD `modules/app/sdd/bill-split-v1.md` v3 · tokens: ~5200
- Fonte: AwesomeAPI `GET https://economia.awesomeapi.com.br/json/last/USD-BRL` (`USDBRL.bid`, `create_date`), HTTPS, timeout 10 s, sem chave, sem dado do usuario
- `AwesomeApiRateSource` (HttpURLConnection + org.json) -> `ExchangeRateRepositoryImpl` (cache de hoje evita rede; falha usa cache antigo; sem cache -> RATE_UNAVAILABLE) -> `PrefsRateCache`
- Taxa em micro-unidades (`brlPerUsdMicros: Long`); permissao INTERNET
- Criticidade: periferica (sem ela o app funciona na moeda das despesas)

# Módulo exchange-rate — cotação USD-BRL do dia

> Metadados: rito !doc · gerado em 2026-12-18 · base: constitution v5 · fontes: `app/src/main/java/br/com/trevisansystems/billsplit/data/rates/Rates.kt`, `domain/CurrencyConverter.kt`, `domain/RateText.kt`, `domain/Models.kt`, `domain/Repositories.kt`, `domain/usecase/UseCases.kt` (`CalculateSplit`), `di/AppContainer.kt`, `ui/split/SplitActivity.kt`, `ui/split/SplitViewModel.kt`, `ui/UiSupport.kt`, `app/src/main/AndroidManifest.xml`, `res/values/strings.xml`, `res/values-en/strings.xml`, testes `domain/CurrencyConverterTest.kt`, `domain/RateTextTest.kt`, `data/SettingsAndRatesTest.kt`, `data/CalculateSplitTest.kt`, `ui/ViewModelsTest.kt`, `ui/SeamlessLanguageTest.kt`; contexto `SYSTEM-CONTEXT/constitution.md`, `PROJECT.md`, `modules/exchange-rate.md`, SDDs `modules/app/sdd/IMPLEMENTED_bill-split-v1.md`, `modules/split/sdd/IMPLEMENTED_rate-label.md`, `modules/split/sdd/IMPLEMENTED_share-breakdown.md`, cards `SYSTEM-CONTEXT/cards/*.md`

Caminhos de código abaixo são relativos a `app/src/main/java/br/com/trevisansystems/billsplit/`.

## 1. Visão geral

O módulo traz a cotação do dólar em reais (USD-BRL) para converter despesas lançadas numa moeda diferente da moeda de exibição escolhida em Configurações. A cotação é a única chamada de rede do app (`AndroidManifest.xml:4-5`). O módulo é periférico: se todas as despesas estão na moeda de exibição, ele nem é consultado; se a rede falha, vale a última cotação guardada; sem nenhuma cotação, o rateio mostra um erro explícito e o app segue funcionando.

Peças:
- **Fonte remota**: `AwesomeApiRateSource` (HttpURLConnection + org.json da plataforma).
- **Cache**: `PrefsRateCache` em SharedPreferences, guardando a data em que o aparelho buscou.
- **Repositório**: `ExchangeRateRepositoryImpl`, com no máximo uma busca por dia do aparelho e fallback para o cache.
- **Domínio puro**: `ExchangeRate` em micro-unidades `Long`, `CurrencyConverter` (aritmética inteira, meio para cima) e `RateText` (rótulo "Cotação usada").

## 2. Descrição técnica detalhada

### 2.1 Modelo
- `ExchangeRate(brlPerUsdMicros: Long, quotedAt: String)` (`domain/Models.kt:19`). Exemplo: 5,7209 BRL por USD é `5_720_900`. `quotedAt` é o `create_date` cru da API, no formato `yyyy-MM-dd HH:mm:ss`.
- `AppError.RATE_UNAVAILABLE` (`domain/Models.kt:40`) é mapeado para `R.string.error_rate_unavailable` (`ui/UiSupport.kt:22`): "Sem cotação do dólar. Conecte-se à internet para converter as despesas."
- Contratos de domínio (`domain/Repositories.kt:26-33`): `ExchangeRateRepository.todayRate(): Outcome<ExchangeRate>` e `fun interface RateSource { suspend fun fetch(): ExchangeRate }`. A fonte pode lançar exceção e o repositório converte em `Outcome`.

### 2.2 Endpoint e campos (`data/rates/Rates.kt:51-86`)
| Item | Valor no código |
|---|---|
| URL | `https://economia.awesomeapi.com.br/json/last/USD-BRL` (`URL_USD_BRL`, linha 70) |
| Método | `GET`, cabeçalho `Accept: application/json` (linhas 56 e 59) |
| Timeouts | `connectTimeout` e `readTimeout` de 10 000 ms (`TIMEOUT_MS`, linhas 57-58 e 71) |
| Status aceito | só `HTTP_OK`; qualquer outro lança `IOException("HTTP <código>")` (linhas 60-62) |
| Corpo | lido inteiro com `readText()` (linha 63) |
| Campo usado | `USDBRL.bid` (string decimal) convertido por `BigDecimal.movePointRight(6)` com `HALF_UP` (linhas 75-81) |
| Validação | `bid` não numérico lança `JSONException("bid is not a number")`; `micros <= 0` lança `JSONException("bid must be positive")` (linhas 76-82) |
| Data | `USDBRL.create_date` via `optString("create_date", "")`, ou seja, pode vir vazia (linha 83) |
| Dados enviados | nenhum: a URL é fixa e não tem query nem corpo |

A conexão é sempre fechada em `finally { connection.disconnect() }` (linhas 64-66). `fetch` é `suspend`, mas faz I/O bloqueante sem trocar de dispatcher. O KDoc da linha 50 deixa a thread por conta de quem chama, e o único chamador é `CalculateSplit`, que roda em `withContext(dispatcher)` com `Dispatchers.IO` (`di/AppContainer.kt:43`).

### 2.3 Cache (`data/rates/Rates.kt:18-48`)
- `CachedRate(rate, fetchedOn)` guarda a data do **aparelho** em que a cotação foi buscada (`yyyy-MM-dd`), e não a `create_date` da API, que fica parada no último dia útil (KDoc da linha 18; CA-41).
- `PrefsRateCache` usa o arquivo de SharedPreferences `exchange_rate` (`di/AppContainer.kt:55,78`) com três chaves: `brlPerUsdMicros` (Long), `quotedAt` (String) e `fetchedOn` (String) (linhas 44-46).
- `read()` devolve `null` se faltar qualquer uma das três chaves (linhas 28-33). `write()` grava as três com `apply()`, de forma assíncrona (linhas 35-41).

### 2.4 Repositório e fallback (`data/rates/Rates.kt:89-108`)
`ExchangeRateRepositoryImpl(source, cache, today)`, montado em `di/AppContainer.kt:52-57` com `today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())`:
1. Lê o cache. Se `cached.fetchedOn == today()`, devolve `Success(cached.rate)` sem rede (linha 98).
2. Caso contrário, chama `source.fetch()`. Em caso de sucesso, grava `CachedRate(fresh, today)` e devolve `Success(fresh)` (linhas 100-102).
3. `CancellationException` é relançada (linhas 103-104).
4. Qualquer outra `Exception` (`IOException`, `JSONException`, `ClassCastException`...) devolve `Success(cached.rate)` se houver cache de outro dia, ou `Failure(RATE_UNAVAILABLE)` (linhas 105-106).

### 2.5 Conversão (`domain/CurrencyConverter.kt:8-15`)
- Mesma moeda: devolve `cents` sem precisar de taxa (linha 9).
- Moedas diferentes sem taxa: `null` (linha 10).
- Para USD: `(cents * 1_000_000 * 2 + micros) / (micros * 2)`, que é o arredondamento meio para cima de `cents * 1e6 / micros` (linha 12).
- Para BRL: `(cents * micros + 500_000) / 1_000_000` (linha 13).
- Só usa `Long`: nenhum `Double` toca o valor.

### 2.6 Uso no rateio (`domain/usecase/UseCases.kt:108-138`)
`CalculateSplit` lê a moeda de exibição e os participantes. Só pede `rates.todayRate()` quando existe despesa com `currency != target` (linha 123). Se o repositório falha, propaga o `Failure` (linha 125). Converte **despesa a despesa** antes do rateio (linhas 130-135), guarda o valor original das convertidas em `OriginalAmount` para a composição (share-breakdown) e devolve `SplitResult(target, shares, rate, breakdown)`. `rateUsed` só é preenchido se houve conversão.

### 2.7 Rótulo "Cotação usada" (`domain/RateText.kt`, `ui/split/SplitActivity.kt:69-74`)
- `RateText.brlPerUsd`: micros, depois 4 casas com `HALF_UP` e vírgula decimal, em qualquer idioma (5_736_100 vira "R$ 5,7361") (linhas 15-18).
- `RateText.quotedAt(raw, pattern, locale)`: faz o parse estrito (`isLenient = false`) de `yyyy-MM-dd HH:mm:ss` em `Locale.US` e formata no padrão do idioma (`rate_date_pattern`: `dd/MM/yyyy HH:mm` em pt, `MMM d, yyyy h:mm a` em en). Se não conseguir ler, devolve o texto cru (linhas 21-29).
- A Activity monta `split_rate_info` ("Cotação usada: US$ 1 = %1$s · %2$s") a cada render, com o locale corrente. Assim, a troca de idioma reformata o rótulo sem refazer a busca (RL-04).

### 2.8 Ordem no ciclo de vida
`BillSplitApp.onCreate` cria o `AppContainer`. O `rateRepository` é `lazy` e só nasce no primeiro `calculateSplit()`. `SplitActivity.onStart` chama `viewModel.load()` (`ui/split/SplitActivity.kt:91-93`), que lança `CalculateSplit` no `viewModelScope`. Daí vêm `withContext(IO)`, `todayRate()` e, se preciso, a rede. O `StateFlow` emite `Loading` e depois `Ready`, `Error` ou `Empty`, coletado por `observeWhileStarted`. Cada `onStart` repete a carga, mas a rede só é tocada uma vez por dia, porque o cache do dia faz curto-circuito.

## 3. Fluxos

**Caminho feliz, primeira busca do dia.** A moeda é BRL e existe uma despesa em USD. Não há cache de hoje, então o app faz GET, recebe 200 e um `bid` válido, grava o cache com `fetchedOn = hoje` e converte cada despesa. A lista aparece com o rótulo "Cotação usada: US$ 1 = R$ 5,7361 · 17/12/2026 09:05".

**Caminho feliz, cache do dia.** O cache tem `fetchedOn == hoje`, então nenhuma chamada de rede acontece (CA-18).

**Sem conversão.** Todas as despesas estão na moeda de exibição. `todayRate()` não é chamado, `rateUsed = null` e o rótulo fica `GONE` (CA-22, RL-03).

**Erro com fallback.** Pode haver falta de rede, HTTP diferente de 200, JSON sem `USDBRL`, `bid` não numérico ou `bid <= 0`. Com cache de outro dia, o app usa a cotação antiga. O rótulo mostra a data dela, que é o único sinal de que é antiga (CA-19, CA-41).

**Erro terminal.** A mesma falha sem nenhum cache resulta em `Failure(RATE_UNAVAILABLE)`. `SplitState.Error` mostra o texto de erro na tela Ratear Conta (CA-20, CA-24, CA-34).

**Cancelamento.** Se o `viewModelScope` é cancelado, a `CancellationException` é relançada e o resultado não é gravado. A chamada HTTP bloqueante em curso, porém, não é interrompida (ver riscos).

## 4. Diagramas

### 4.1 Decisão de `todayRate()` (flowchart)
```mermaid
flowchart TD
  A["todayRate()"] --> B["cache.read()"]
  B --> C{"cache com fetchedOn igual a hoje?"}
  C -- "sim" --> S1["Success(cotação em cache)"]
  C -- "não" --> D["source.fetch(): GET USD-BRL"]
  D --> E{"HTTP 200 e bid válido e positivo?"}
  E -- "sim" --> F["cache.write(fresh, hoje)"]
  F --> S2["Success(fresh)"]
  E -- "não: exceção" --> G{"CancellationException?"}
  G -- "sim" --> X["relança"]
  G -- "não" --> H{"existe cache de outro dia?"}
  H -- "sim" --> S3["Success(cotação antiga)"]
  H -- "não" --> F1["Failure(RATE_UNAVAILABLE)"]
```

### 4.2 Conversão dentro do `CalculateSplit` (flowchart)
```mermaid
flowchart TD
  A["CalculateSplit()"] --> B{"há participantes?"}
  B -- "não" --> E1["Success(lista vazia, rate null)"]
  B -- "sim" --> C{"alguma despesa em moeda diferente da exibida?"}
  C -- "não" --> D["converte: mesma moeda devolve cents"]
  C -- "sim" --> R["rates.todayRate()"]
  R -- "Failure" --> E2["Failure(RATE_UNAVAILABLE)"]
  R -- "Success" --> D2["CurrencyConverter.convert por despesa (meio para cima)"]
  D --> S["SplitCalculator.split + ShareBreakdown.of"]
  D2 --> S
  S --> OK["Success(SplitResult com rateUsed)"]
```

### 4.3 Abertura de Ratear Conta com conversão (sequenceDiagram)
```mermaid
sequenceDiagram
  participant A as SplitActivity
  participant VM as SplitViewModel
  participant UC as CalculateSplit
  participant R as ExchangeRateRepositoryImpl
  participant C as PrefsRateCache
  participant API as AwesomeAPI
  A->>VM: "onStart: load()"
  VM->>UC: "invoke() no viewModelScope"
  UC->>UC: "withContext(IO), lê moeda, pessoas e despesas"
  UC->>R: "todayRate()"
  R->>C: "read()"
  C-->>R: "CachedRate ou null"
  alt cache de hoje
    R-->>UC: "Success(cache)"
  else sem cache de hoje
    R->>API: "GET /json/last/USD-BRL"
    alt 200 com bid válido
      API-->>R: "USDBRL.bid e create_date"
      R->>C: "write(fresh, hoje)"
      R-->>UC: "Success(fresh)"
    else falha
      R-->>UC: "Success(cache antigo) ou Failure(RATE_UNAVAILABLE)"
    end
  end
  UC-->>VM: "Outcome de SplitResult"
  VM-->>A: "SplitState.Ready com rate, ou Error"
  A->>A: "RateText.brlPerUsd e quotedAt no idioma atual"
```

## 5. Integrações
- **AwesomeAPI** (externa, HTTPS, sem chave), com permissão `INTERNET` declarada (`AndroidManifest.xml:5`). Não há `networkSecurityConfig` nem pinning.
- **SharedPreferences** `exchange_rate` (via persistence/`AppContainer`).
- **split**: `CalculateSplit`, `SplitViewModel` (`SplitState.Ready.rate`) e `SplitActivity` (rótulo), além de `ShareBreakdown`, que recebe os `OriginalAmount` das despesas convertidas.
- **settings**: a moeda de exibição vem de `PrefsSettingsRepository.currency()`.
- **expenses**: cada despesa grava sua `currency` (`CHECK IN ('BRL','USD')`). A conversão só acontece na exibição.
- **history**: totais do histórico ficam separados por moeda, sem conversão (`SplitDao.summaries`). O módulo não é usado ali.

## 6. Invariantes (constituição v5 verificada no código)
| Invariante | Evidência |
|---|---|
| Dinheiro sempre em `Long`; `Double`/`Float` nunca representa valor monetário | `ExchangeRate.brlPerUsdMicros: Long`; `CurrencyConverter` só usa `Long`; `parse` usa `BigDecimal` para `Long` |
| A única chamada de rede é a cotação USD-BRL, sem dado do usuário | só `AwesomeApiRateSource` abre `HttpURLConnection`, e a URL é constante |
| A rede não roda na main thread | `CalculateSplit` usa `withContext(dispatcher)` com `Dispatchers.IO` (`AppContainer.kt:43,65`) |
| A falha nunca derruba o app | `catch (e: Exception)` vira `Outcome` (`Rates.kt:105-106`); a tela mostra `Error` |
| Exceção de rede não escapa da camada `data` | só `CancellationException` é relançada, de propósito |
| Toda despesa guarda a moeda; a conversão acontece só na exibição, despesa a despesa, antes do rateio | `UseCases.kt:130-136` |
| `domain` é Kotlin puro | `CurrencyConverter`/`RateText` só importam `java.*` |
| Instanciação exclusiva no `AppContainer` | `AppContainer.kt:52-57` |

## 7. Riscos técnicos
1. **Estouro de `Long` com `bid` alto.** Não existe teto de sanidade para o `bid` (só `> 0`). O valor máximo de uma despesa é 99 999 999 999 centavos (`Money.MAX_INTEGER_DIGITS = 9`, `AmountMask.MAX_DIGITS = 11`). Em USD para BRL, `cents * micros` passa de `Long.MAX_VALUE` com micros acima de cerca de 92 000 000, ou seja, `bid` acima de 92. Uma resposta anômala da API geraria valores negativos ou errados em silêncio. Card `2026-12-17-follow-ups-do-senior-review-bill-split-v1.md` item 6 ("teto de sanidade para bid").
2. **Corpo HTTP sem limite.** `readText()` lê tudo e um `OutOfMemoryError` não é `Exception`, então não é capturado. Card bill-split-v1 item 17 (CR-3).
3. **Cotação antiga sem aviso explícito.** O fallback devolve `Success` e o único sinal para o usuário é a data no rótulo. Com `create_date` vazio, o rótulo fica "US$ 1 = R$ x · " (sem data). Card bill-split-v1 item 6.
4. **Cargas repetidas.** `SplitActivity.onStart` chama `load()` sem cancelar a anterior, e sem cache do dia pode haver duas buscas em paralelo. A chamada bloqueante também não é interrompida pelo cancelamento da coroutine. Cards bill-split-v1 item 4 e share-breakdown item 1.
5. **Dependência do relógio do aparelho.** `fetchedOn` usa a data local do aparelho. Mudar a data ou o fuso pode forçar ou evitar buscas. A hora exibida é a informada pela fonte (Brasília), sem conversão de fuso (fora do escopo do SDD rate-label).
6. **Sem certificate pinning.** O risco é baixo (dado público, sem credencial). Card bill-split-v1 item 11.
7. **`apply()` assíncrono.** Se o processo morrer logo após a busca, o cache pode não ser gravado e haverá uma nova busca no próximo uso. O efeito é benigno.

## 8. Aderência ao estado atual
| Fonte | Diz | Código | Situação |
|---|---|---|---|
| SDD bill-split-v1 §3 (linhas 75-78) | cache por `fetchedOn`; qualquer exceção vira cache ou RATE_UNAVAILABLE; URL, `bid`, `create_date`, timeout de 10 s | idêntico (`Rates.kt:57-106`) | aderente |
| SDD bill-split-v1 §3 (linha 136) | `SplitState.Ready(..., rateQuotedAt: String?)` | `Ready(rows, formattedTotal, rate: ExchangeRate?)` (`SplitViewModel.kt:35`) | substituído pelo SDD rate-label; aderente ao SDD mais novo |
| SDD rate-label | `RateText.brlPerUsd` com 4 casas `HALF_UP`; `quotedAt` com fallback cru | idêntico (`RateText.kt`) | aderente |
| SDD share-breakdown | valor original das despesas convertidas, arredondado despesa a despesa | `OriginalAmount` em `UseCases.kt:129-134` | aderente |
| `modules/exchange-rate.md` | base constitution v3; não cita `RateText` nem `OriginalAmount` | o código tem os dois | **desatualizado** (só o cabeçalho foi atualizado neste rito) |
| Card bill-split-v1 item 18 (CR-4: mostrar a taxa usada) | pendente na época | feito pelo SDD rate-label | o card pode ser fechado |
| KDoc de `AwesomeApiRateSource` (linha 50) | "callers run it off the main thread" | `fetch` não usa `withContext` próprio e depende do dispatcher do caso de uso | aderente hoje, mas frágil se surgir outro chamador |

Não foi encontrada divergência funcional entre os SDDs e o código.

## 9. Testes que cobrem o módulo
| Arquivo (`app/src/test/java/br/com/trevisansystems/billsplit/`) | IDs |
|---|---|
| `domain/CurrencyConverterTest.kt` | CA-07 |
| `domain/RateTextTest.kt` | RL-01, RL-02 |
| `data/SettingsAndRatesTest.kt` | CA-18, CA-19, CA-41, CA-20, CA-21 (CA-17 e CA-44 são de preferências, ver persistence) |
| `data/CalculateSplitTest.kt` | CA-22, CA-23, CA-24 |
| `ui/ViewModelsTest.kt` | CA-34 (cobre o conteúdo de RL-03, `Ready.rate`, sem citar o ID; RL-03 e RL-05 não aparecem por nome em nenhum teste), SB-04 (valor original das convertidas) |
| `ui/SeamlessLanguageTest.kt` | RL-04 (rótulo reformatado na troca de idioma) |

Lacunas de teste: não há teste para `bid` gigante ou estouro, para status HTTP diferente de 200 (só a exceção simulada da fonte), para `create_date` vazio no rótulo nem para timeout real.

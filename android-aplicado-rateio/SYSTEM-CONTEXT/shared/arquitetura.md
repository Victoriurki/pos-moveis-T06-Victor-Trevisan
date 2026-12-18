# Shared — arquitetura e convencoes

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 09:40 -0300 · rito `!generate-context` (modo bootstrap) · base: `constitution.md` v1 · tokens: ~3808

## Camadas
- `domain`: modelos (`Person`, `Expense`, `Share`, `ExchangeRate`), `Outcome<T>`, `Money`, `CurrencyConverter`, `SplitCalculator`, interfaces de repositorio, casos de uso. **Zero import android.**
- `data`: `RateioDbHelper`, DAOs, implementacoes de repositorio
- `ui`: uma Activity + um ViewModel por tela; ViewBinding; StateFlow quente; `ui.motion` para animacoes
- `di`: `AppContainer` criado em `BillSplitApp : Application`; ViewModels recebem dependencias por `ViewModelProvider.Factory`

## Convencoes
- Dinheiro: `Long` centavos + `Currency`; formatacao so na borda de UI (`Money.format`: BRL "R$ 20,00", USD "$20.00")
- Strings em `strings.xml`; cores/dimensoes em recursos do tema
- Identificadores sempre em ingles; textos ao usuario em pt-BR (padrao) e en
- Testes: dominio em JUnit puro; DAO/repositorio/ViewModel com Robolectric e banco real

# Documentacao — bill-split-utfpr

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 10:05 -0300 · rito `!doc` · base: SDD `modules/app/sdd/bill-split-v1.md` v4, constitution v3 · tokens: ~1500

## O que o app faz
Divide a conta de uma refeicao coletiva (Avaliacao de Android Aplicado, UTFPR):
1. **Cadastro de Pessoas** — AutoCompleteTextView sugere nomes ja vistos (`allPeople`); Cadastrar grava em `allPeople` e `peopleToSplit`
2. **Lancar Despesas** — Valor, CheckBox Despesa Compartilhada (desabilita o Spinner), Spinner Quem Paga; grava em `expenses` com a moeda atual
3. **Ratear Conta** — lista "nome - valor" (RecyclerView) e total; compartilhadas divididas por todos, especificas so para quem consumiu; centavos de sobra vao para os primeiros cadastrados
4. **Configuracoes** — idioma (Portugues padrao / English) e moeda (Real / Dolar); despesas em outra moeda sao convertidas pela cotacao USD-BRL do dia (AwesomeAPI), com cache offline

## Como rodar
```bash
./gradlew assembleDebug          # APK em app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # 100 testes (JUnit + Robolectric)
./gradlew lintDebug              # 0 erros
```
JDK 17 (Robolectric fixado no SDK 35 em `app/src/test/resources/robolectric.properties`; o SDK 36 exigiria Java 21).

## Mapa de codigo
| Pacote | Conteudo |
|---|---|
| `domain` | `Money`, `CurrencyConverter`, `SplitCalculator`, modelos, `Outcome`, interfaces de repositorio |
| `domain.usecase` | `RegisterPerson`, `SuggestNames`, `ListParticipants`, `AddExpense`, `CalculateSplit`, `Get/SetCurrency` |
| `data.db` / `data.dao` | `BillSplitDbHelper` (SQLiteOpenHelper), `PersonDao`, `ExpenseDao` |
| `data.repository` / `data.rates` | repositorios SQLite e SharedPreferences; cotacao (`AwesomeApiRateSource`, `ExchangeRateRepositoryImpl`, cache) |
| `di` | `AppContainer` (DI manual) |
| `ui.*` | Activity + ViewModel por tela; `ui.motion` com transicoes e facetas cubistas |

## Ciclo de vida (tema da avaliacao)
- Estado de formulario no `SavedStateHandle` (sobrevive a rotacao e a morte de processo)
- Coleta de StateFlow com `repeatOnLifecycle(STARTED)`; recalculo do rateio e da lista de participantes em `onStart`
- Transicao de tela com direcao: `overrideActivityTransition` (Android 14+) / `overridePendingTransition` (abaixo); facetas em `onPostCreate` (ida) e `onRestart` (volta)

## Verificacao
Fluxo do enunciado conferido no emulador (Android 16): Maria R$ 20,00 · Jose R$ 30,00 · Pedro R$ 20,00.

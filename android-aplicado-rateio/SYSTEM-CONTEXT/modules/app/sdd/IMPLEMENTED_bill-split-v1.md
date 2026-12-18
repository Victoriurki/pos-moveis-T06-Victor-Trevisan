# SDD — Bill split v1 (Questoes 1 a 4 + idioma e moeda)

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 09:55 -0300 · **versao 5** (corrigido em 2026-12-17 12:30 -0300) · tokens: ~11000
> Categoria: **Feature Nova** · Nivel: **SDD-L2**
> Classificacao (validacao cruzada): escopo = app inteiro, 7 modulos; impacto = cria schema persistente e preferencias; risco = medio (calculo monetario e conversao cambial sao o resultado visivel); integracao externa (API de cotacao) -> upgrade obrigatorio L2 minimo; schema SQLite v1 persistido -> L2 minimo. Sem invariante pre-existente quebrado sem revisao autorizada, sem modulo protegido -> nao e L3.
> Aprovacoes: classificacao, `APROVAR SDD`, `APROVAR MUDANCAS` e `AUTORIZO TRILHA DIVIDIDA` pre-aprovados pelo desenvolvedor na entrevista de bootstrap (2026-12-17). Correcao v2 pedida pelo desenvolvedor (2026-12-17): identificadores em ingles; textos ao usuario em pt-BR com seletor de idioma; moeda Real ou Dolar americano com conversao pela cotacao online do dia; nomes das tabelas tambem traduzidos. Assinatura HMAC: pendente, executada pelo desenvolvedor (`.sea-runtime/register_approvals_bill_split_v1.py`).
> Correcao v3 (2026-12-17): parecer REPROVADO do test-review da suite v1 (`.sea-runtime/runs/rateio-v1/test-review.result.md`: B1 fixture de sugestao, B2 StateFlow sem coletor, C1-C3) + pedido do desenvolvedor de animacoes cubistas/brutalistas em todo o app, principalmente transicao de tela sensivel a ida e volta.
> Correcao v4 (2026-12-17): parecer APROVADO COM AJUSTES MENORES do test-review da suite v3 (`.sea-runtime/runs/bill-split-v1/test-review.result.md`): M2 cache por data de consulta, M7 excecao nomeada, M1/M8/M10 assinaturas e pacotes, M3/M4 bordas.
> Correcao v5 (2026-12-17): senior review REPROVADO (`.sea-runtime/runs/bill-split-v1/senior-review.result.md`, mybad `mybad-2026-12-17-senior-rejected-bill-split-v1`) — achados pre-pivo viram criterios CA-42..CA-45.
> Historico: v4 em `history/bill-split-v1.v4.md`; v3 em `history/bill-split-v1.v3.md`; v2 em `history/bill-split-v1.v2.md`; v1 em `history/rateio-de-contas-v1.v1.md` (slug antigo `rateio-de-contas-v1`, renomeado para `bill-split-v1` na v2).
> Discoveries utilizados: `SYSTEM-CONTEXT/discovery/2026-12-17-rateio-de-contas.md`
> SDDs anteriores relacionados: nenhum implementado
> Direcao visual: B cubista/brutalista (`shared/design.md`, constitution v3)
> altera-ui: sim (cria 5 telas)

## 1. Contexto
Avaliacao de Android Aplicado (UTFPR). Q1 menu; Q2 cadastro de pessoa com
AutoCompleteTextView e duas tabelas (todas as pessoas / pessoas do rateio); Q3
lancamento de despesa com CheckBox "Despesa Compartilhada" e Spinner "Quem Paga";
Q4 lista com o valor devido por pessoa. Acrescimo do desenvolvedor: idioma
(pt-BR padrao, ingles) e moeda (BRL, USD) com conversao pela cotacao do dia.

## 2. Escopo
Dentro: 5 telas (menu, pessoas, despesas, rateio, configuracoes), animacoes de transicao e de interacao, schema SQLite,
regra de rateio, conversao cambial, cache da cotacao, idioma por app,
validacoes, preservacao de estado em rotacao.
Fora: edicao/exclusao, multiplos eventos, gorjeta, outras moedas/idiomas, conversao
historica (a despesa e convertida pela cotacao vigente, nao pela da data do lancamento).

## 3. Contrato tecnico

### 3.1 Dominio (`br.com.trevisansystems.billsplit.domain`, Kotlin puro)
```kotlin
enum class Currency { BRL, USD }
data class Person(val id: Long, val name: String)
data class Expense(val id: Long, val amountCents: Long, val currency: Currency, val shared: Boolean, val payerId: Long?)
data class Share(val person: Person, val amountCents: Long)
data class ExchangeRate(val brlPerUsdMicros: Long, val quotedAt: String)   // 5.7209 -> 5_720_900

sealed interface Outcome<out T> {
  data class Success<T>(val value: T) : Outcome<T>
  data class Failure(val error: AppError) : Outcome<Nothing>
}
enum class AppError { EMPTY_NAME, PERSON_ALREADY_REGISTERED, INVALID_AMOUNT, PAYER_REQUIRED, RATE_UNAVAILABLE, STORAGE_FAILURE }

object Money {
  fun parse(text: String, currency: Currency): Long?   // regra em 3.2; invalido/<=0 -> null
  fun format(cents: Long, currency: Currency): String   // BRL 123456 -> "R$ 1.234,56"; USD 123456 -> "$1,234.56"
}
object CurrencyConverter {
  fun convert(cents: Long, from: Currency, to: Currency, rate: ExchangeRate?): Long?  // mesma moeda -> cents; sem taxa -> null; arredonda meio-para-cima
}
object SplitCalculator {
  fun split(participants: List<Person>, expenses: List<Expense>): List<Share>   // todas as despesas ja na mesma moeda
}
interface PersonRepository { suspend fun registerForSplit(name: String): Outcome<Person>; suspend fun suggestNames(query: String): List<String>; suspend fun participants(): List<Person> }
interface ExpenseRepository { suspend fun add(amountCents: Long, currency: Currency, shared: Boolean, payerId: Long?): Outcome<Expense>; suspend fun all(): List<Expense> }
interface SettingsRepository { fun currency(): Currency; fun setCurrency(currency: Currency); fun markLanguageDefaulted(): Boolean /* true so na primeira chamada */ }
interface ExchangeRateRepository { suspend fun todayRate(): Outcome<ExchangeRate> }
fun interface RateSource { suspend fun fetch(): ExchangeRate }      // lanca em falha de rede/parse
```
Casos de uso (recebem `CoroutineDispatcher`): `RegisterPerson`, `SuggestNames`,
`ListParticipants`, `AddExpense(amountText, shared, payerId)` (usa a moeda atual das
configuracoes para parse e para gravar), `CalculateSplit` (converte cada despesa para a
moeda atual e rateia; devolve `Outcome<SplitResult>`), `GetCurrency`, `SetCurrency`.
`SplitResult(currency, shares, rateUsed: ExchangeRate?)`.

### 3.2 Regras
- Parse de valor (C1 do test-review): separador decimal da moeda `d` (BRL `,`; USD `.`) e de milhar `g` (BRL `.`; USD `,`). Com `d` presente: a parte apos o ultimo `d` tem 1-2 digitos e a parte inteira so pode ter `g` em grupos de 3. Sem `d`: um unico `g` seguido de 1-2 digitos e tratado como decimal (teclado numerico do Android digita `.` em pt-BR: BRL "12.50" -> 1250); `g` seguido de 3 digitos e milhar (BRL "1.234" -> 123400). Qualquer outro formato, zero ou negativo -> null. Espacos nas pontas sao ignorados.
- Precondicao do rateio (C2): toda despesa especifica tem `payerId` presente em `participants` (garantido pela FK sem exclusao); violacao lanca `IllegalArgumentException`.
- Sugestoes: nomes de `allPeople` que contem o trecho (sem diferenciar maiusculas), em ordem alfabetica, no maximo 10; trecho vazio -> lista vazia.
- StateFlows dos ViewModels sao quentes (`MutableStateFlow` ou `stateIn(viewModelScope, SharingStarted.Eagerly, ...)`): `.value` e valido sem coletor (B2).
- Rateio: `S` = soma das compartilhadas; `N` participantes; base `S / N`; os `S % N` primeiros (ordem de cadastro) recebem +1 centavo; cada especifica soma inteira em quem pagou; `N = 0` -> lista vazia; `sum(shares) == sum(despesas convertidas)`.
- Conversao: cada despesa e convertida individualmente para a moeda de exibicao ANTES do rateio (o invariante de soma vale na moeda exibida). BRL->USD = `round(cents * 1_000_000 / micros)`; USD->BRL = `round(cents * micros / 1_000_000)`; meio-para-cima.
- Cotacao: `ExchangeRateRepositoryImpl(source, cache, today)`; o cache guarda a cotacao e a DATA DA CONSULTA (`fetchedOn`, yyyy-MM-dd do aparelho) — nao a `create_date` da API, que fica parada no ultimo dia util (M2). Se `fetchedOn == today()`, nao consulta a rede; senao consulta; sucesso grava `(rate, today())`; qualquer excecao da fonte (`IOException`, `JSONException`, outras) devolve a cotacao em cache se houver; sem cache -> `Failure(RATE_UNAVAILABLE)`; nunca propaga excecao.
- A cotacao so e exigida se houver despesa em moeda diferente da de exibicao.
- `AwesomeApiRateSource.parse` lanca `org.json.JSONException` para payload sem `USDBRL.bid` ou com `bid` nao numerico (M7).
- Fonte: AwesomeAPI `GET https://economia.awesomeapi.com.br/json/last/USD-BRL`, campo `USDBRL.bid` (string decimal) e `USDBRL.create_date`; HTTPS, timeout 10 s, sem chave, sem dado do usuario na requisicao.
- Idioma: `AppCompatDelegate.setApplicationLocales` com `pt-BR` (padrao) e `en`; persistido pelo proprio AppCompat (`autoStoreLocales`). Moeda: `SharedPreferences` (`settings`), padrao BRL.

### 3.3 Dados (`data`)
Schema (banco `billsplit.db` v1, foreign keys ON):
```sql
CREATE TABLE allPeople (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE COLLATE NOCASE);
CREATE TABLE peopleToSplit (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE COLLATE NOCASE);
CREATE TABLE expenses (
  _id INTEGER PRIMARY KEY AUTOINCREMENT,
  amountCents INTEGER NOT NULL CHECK (amountCents > 0),
  currency TEXT NOT NULL CHECK (currency IN ('BRL','USD')),
  shared INTEGER NOT NULL CHECK (shared IN (0,1)),
  payerId INTEGER REFERENCES peopleToSplit(_id),
  CHECK ((shared = 1 AND payerId IS NULL) OR (shared = 0 AND payerId IS NOT NULL))
);
```
`BillSplitDbHelper`, `PersonDao`, `ExpenseDao`, `PersonRepositoryImpl`,
`ExpenseRepositoryImpl`, `PrefsSettingsRepository`, `PrefsRateCache`,
`AwesomeApiRateSource` (HttpURLConnection + org.json), `ExchangeRateRepositoryImpl`.
`registerForSplit` grava `allPeople` (INSERT OR IGNORE) e `peopleToSplit` numa transacao.

### 3.4 UI — ViewModels (superficie publica)
| ViewModel | Estado | Acoes |
|---|---|---|
| `RegisterPersonViewModel(SavedStateHandle, RegisterPerson, SuggestNames)` | `name`, `suggestions: StateFlow<List<String>>`, `events: SharedFlow<RegisterEvent>` | `onNameChanged`, `register()` |
| `AddExpenseViewModel(SavedStateHandle, AddExpense, ListParticipants, GetCurrency)` | `amount`, `shared`, `payerEnabled`, `participants`, `currency`, `events` | `onAmountChanged`, `onSharedChanged`, `onPayerSelected`, `add()`, `load()` |
| `SplitViewModel(CalculateSplit)` | `state: StateFlow<SplitState>` (Loading / Empty / Error(AppError) / Ready(rows, total, rateLabel)) | `load()` |
| `SettingsViewModel(GetCurrency, SetCurrency)` | `currency` | `onCurrencySelected` |

`ShareRow(name, formattedAmount)`. Eventos: `RegisterEvent.Registered(name)` / `RegisterEvent.Error(AppError)`; `ExpenseEvent.Added` (`data object`) / `ExpenseEvent.Error(AppError)`. Activities: `MainActivity`, `RegisterPersonActivity`,
`AddExpenseActivity`, `SplitActivity`, `SettingsActivity` (Spinner de idioma; RadioGroup
de moeda). Todas as strings em `res/values/strings.xml` (pt-BR, padrao) e
`res/values-en/strings.xml`.

### 3.5 Assinaturas concretas (C3 do test-review)
`namespace` e `applicationId`: `br.com.trevisansystems.billsplit` (M8). Pacotes (M1): `domain` (modelos, `Money`, `CurrencyConverter`, `SplitCalculator`, interfaces, `SplitResult`), `domain.usecase`, `data.db`, `data.dao`, `data.repository` (`*RepositoryImpl`, `PrefsSettingsRepository`), `data.rates` (`RateCache`, `CachedRate`, `PrefsRateCache`, `AwesomeApiRateSource`, `ExchangeRateRepositoryImpl`), `di`, `ui.menu`, `ui.people`, `ui.expense`, `ui.split`, `ui.settings`, `ui.motion`.
```kotlin
// data
class BillSplitDbHelper(context: Context, dbName: String? = "billsplit.db") : SQLiteOpenHelper  // dbName null = memoria
class PersonDao(helper: BillSplitDbHelper); class ExpenseDao(helper: BillSplitDbHelper)
class PersonRepositoryImpl(dao: PersonDao) : PersonRepository
class ExpenseRepositoryImpl(dao: ExpenseDao) : ExpenseRepository
class PrefsSettingsRepository(prefs: SharedPreferences) : SettingsRepository
data class CachedRate(val rate: ExchangeRate, val fetchedOn: String /* yyyy-MM-dd */)
interface RateCache { fun read(): CachedRate?; fun write(cached: CachedRate) }
class PrefsRateCache(prefs: SharedPreferences) : RateCache
class AwesomeApiRateSource(url: String = URL) : RateSource { companion object { fun parse(json: String): ExchangeRate } }
class ExchangeRateRepositoryImpl(source: RateSource, cache: RateCache, today: () -> String /* yyyy-MM-dd */) : ExchangeRateRepository
// domain.usecase — todos com `suspend operator fun invoke`
RegisterPerson(repo, dispatcher)(name): Outcome<Person>
SuggestNames(repo, dispatcher)(query): List<String>
ListParticipants(repo, dispatcher)(): List<Person>
AddExpense(repo, settings, dispatcher)(amountText, shared, payerId): Outcome<Expense>
CalculateSplit(people, expenses, settings, rates, dispatcher)(): Outcome<SplitResult>
GetCurrency(settings)(): Currency; SetCurrency(settings)(currency)
// ui
data class ShareRow(val name: String, val formattedAmount: String)
sealed interface SplitState { data object Loading; data object Empty; data class Error(val error: AppError); data class Ready(val rows: List<ShareRow>, val formattedTotal: String, val rateQuotedAt: String?) }
enum class NavDirection { FORWARD, BACK }
object TransitionSpec { fun of(direction: NavDirection): Pair<Int, Int> /* (enterAnim, exitAnim) */ }
```

### 3.6 Animacoes (direcao B, pedido do desenvolvedor)
- Linguagem de movimento brutalista: deslocamentos secos, sem fade suave; curvas `anticipate`/`overshoot` curtas ou lineares; duracoes 220-320 ms; nada de desfoque.
- Transicao de tela sensivel a direcao (`NavDirection`):
  - **FORWARD** (abrir tela): a nova tela entra como uma placa vinda da DIREITA com inclinacao inicial de -4 graus que assenta em 0 (overshoot curto); a tela de origem recua para a ESQUERDA 25% e escala 0,94.
  - **BACK** (voltar/fechar): espelho exato — a tela anterior volta da ESQUERDA (de -25% e 0,94 para o lugar) e a tela atual sai pela DIREITA girando +4 graus.
  - FORWARD aplicado em todo `startActivity` de tela do app; BACK em `finish()`, botao voltar do sistema/gesto preditivo (`OnBackPressedDispatcher`) e seta voltar da barra.
  - A tela de baixo so toca as facetas de BACK quando ela mesma abriu a tela de cima (flag salva no estado da Activity, sobrevive a recriacao); voltar do Home, do multitarefa ou do desbloqueio NAO e navegacao e nao anima.
- Facetas cubistas: ao entrar numa tela, tres planos poligonais (ocre, ardosia, terracota) cruzam a tela por cima do conteudo no sentido da navegacao (da direita para a esquerda em FORWARD; da esquerda para a direita em BACK), escalonados em 40 ms, e saem — `CubistShardsView`.
- Interacao: botao brutalista afunda 8dp para dentro da sombra ao pressionar (StateListAnimator) e volta ao soltar; itens da lista do rateio entram em cascata (60 ms entre itens) deslizando de lado; erro de validacao sacode o campo horizontalmente (3 batidas secas).
- Acessibilidade: se a escala de animacao do sistema for 0 (`ValueAnimator.areAnimatorsEnabled() == false`), facetas e cascata nao rodam e a transicao e instantanea.

## 4. Criterios de aceite
| ID | Trilha | Precondicao | Gatilho | Postcondicao observavel |
|---|---|---|---|---|
| CA-01 | logica | — | `Money.parse` BRL "45,00","45","0,5","1.234,56","12.50","1.234"," 7,10 "; USD "45.00","0.5","1,234.56","12,50","1,234" | 4500, 4500, 50, 123456, 1250, 123400, 710; 4500, 50, 123456, 1250, 123400 |
| CA-02 | logica | — | `Money.parse` BRL "", "abc", "0", "0,00", "-1", "1,234", "1.2.3", "1,2,3"; USD "1.234" | null em todos |
| CA-03 | logica | — | `Money.format(2000, BRL)`, `(123456, BRL)`, `(0, BRL)`, `(123456, USD)` | "R$ 20,00", "R$ 1.234,56", "R$ 0,00", "$1,234.56" |
| CA-04 | logica | Maria, Jose, Pedro; 4500 comp., 1500 comp., 1000 de Jose (BRL) | `SplitCalculator.split` | Maria 2000, Jose 3000, Pedro 2000, nessa ordem |
| CA-05 | logica | 3 participantes; comp. 1000 | `split` | 334, 333, 333; soma 1000 |
| CA-06 | logica | sem despesas / sem participantes / especifica de pagador fora da lista | `split` | todas 0 / lista vazia / `IllegalArgumentException` |
| CA-07 | logica | taxa 5_000_000 | `convert(1000 USD->BRL)`, `(5000 BRL->USD)`, `(1 BRL->USD)` com taxa 3_000_000, `(1 BRL->USD)` com taxa 2_000_000 (empate 0,5), `(1000 BRL->BRL, null)`, `(1000 USD->BRL, null)` | 5000, 1000, 0, 1 (meio-para-cima), 1000, null |
| CA-08 | logica | banco vazio | `RegisterPerson("  Maria da Silva ")` | Success; `allPeople` e `peopleToSplit` contem exatamente "Maria da Silva" |
| CA-09 | logica | banco vazio | `RegisterPerson("   ")` | Failure EMPTY_NAME; nenhuma linha |
| CA-10 | logica | "Maria da Silva" no rateio | `RegisterPerson("maria da silva")` | Failure PERSON_ALREADY_REGISTERED; cada tabela contem so "Maria da Silva" |
| CA-11 | logica | "Jose Pereira" so em `allPeople` | `RegisterPerson("Jose Pereira")` | Success; `allPeople` 1 linha; `peopleToSplit` 1 linha |
| CA-12 | logica | `allPeople` = Pedro Lima, Maria da Silva, Jose Pereira (nessa ordem de insercao) | `SuggestNames("ma")`, `("SILVA")`, `("")`, `("xyz")`; depois 12 nomes "Ana 01".."Ana 12" e `("ana")` | ["Maria da Silva", "Pedro Lima"], ["Maria da Silva"], [], []; 10 nomes, "Ana 01".."Ana 10" |
| CA-13 | logica | moeda BRL; 1 participante | `AddExpense("15,00", shared=true, payerId=id)` | Success; linha 1500, 'BRL', shared=1, payerId NULL |
| CA-14 | logica | moeda USD; participante Jose | `AddExpense("10.00", false, jose.id)` | Success; linha 1000, 'USD', shared=0, payerId=jose.id |
| CA-15 | logica | moeda BRL | `AddExpense("abc", true, null)`, `AddExpense("10", false, null)` | INVALID_AMOUNT e PAYER_REQUIRED; `expenses` vazia |
| CA-16 | logica | banco criado | `sqlite_master`; inserts: shared=1 com payerId; shared=0 sem payerId; amountCents 0; payerId 999 inexistente; currency 'EUR' | existem `allPeople`, `peopleToSplit`, `expenses`; os cinco inserts sao rejeitados (CHECK e FK) |
| CA-17 | logica | moeda padrao | `GetCurrency()`; `SetCurrency(USD)`; nova instancia de `PrefsSettingsRepository` | BRL; depois USD persistido |
| CA-18 | logica | cache vazio; fonte devolve 5_720_900 "2026-12-17 09:25:17"; relogio 2026-12-17 | `todayRate()` duas vezes; depois cache com `fetchedOn` 2026-12-16 e rede ok | Success nas duas, fonte chamada 1 vez, cache gravado com fetchedOn 2026-12-17; cache vencido consulta a rede e e substituido |
| CA-19 | logica | cache com taxa consultada em 2026-12-16; fonte lanca IOException; relogio 2026-12-17 | `todayRate()` | Success com a taxa em cache |
| CA-41 | logica | cotacao com `create_date` de sexta 2026-12-11 consultada hoje (sabado 2026-12-12) | `todayRate()` duas vezes no mesmo dia | fonte chamada 1 vez (cache por data de consulta) |
| CA-20 | logica | cache vazio; fonte lanca IOException / JSONException | `todayRate()` | Failure RATE_UNAVAILABLE nos dois casos, sem excecao propagada |
| CA-21 | logica | JSON real `{"USDBRL":{"bid":"5.7209","create_date":"2026-12-17 09:25:17"}}` | `AwesomeApiRateSource.parse` | ExchangeRate(5_720_900, "2026-12-17 09:25:17"); JSON sem `bid` lanca |
| CA-22 | logica | cenario CA-04 em BRL, moeda BRL | `CalculateSplit()` | Success; shares 2000/3000/2000; rateUsed null; fonte nao consultada |
| CA-23 | logica | cenario CA-04 em BRL; moeda USD; taxa 5_000_000 | `CalculateSplit()` | shares 400, 600, 400 (USD); soma 1400; rateUsed = taxa |
| CA-24 | logica | despesa em USD; moeda BRL; sem cache e sem rede | `CalculateSplit()` | Failure RATE_UNAVAILABLE |
| CA-25 | logica | VM de despesa com amount "12,50" e shared=true | recriar com o mesmo `SavedStateHandle` | "12,50", true; `payerEnabled` false |
| CA-26 | logica | Maria em `allPeople` | `RegisterPersonViewModel.onNameChanged("ma")` | `suggestions` == ["Maria da Silva"] |
| CA-27 | logica | cenario CA-04, moeda BRL | `SplitViewModel.load()` | Ready com linhas ("Maria da Silva","R$ 20,00"), ("Jose Pereira","R$ 30,00"), ("Pedro Lima","R$ 20,00"), total "R$ 70,00", rateQuotedAt null |
| CA-34 | logica | sem participantes / despesa USD exibida em BRL sem cotacao / mesma despesa com cotacao 5_000_000 | `SplitViewModel.load()` | Empty / Error(RATE_UNAVAILABLE) / Ready com rateQuotedAt nao nulo |
| CA-35 | logica | VM de cadastro com nome "  Ana " | `register()` | evento Registered("Ana"); `name` volta a ""; com nome vazio, evento Error(EMPTY_NAME) |
| CA-36 | logica | VM de despesa, moeda BRL, amount "15,00", shared=true | `add()` | evento Added; `amount` volta a ""; com amount "abc", evento Error(INVALID_AMOUNT) |
| CA-37 | logica | — | `TransitionSpec.of(FORWARD)` e `of(BACK)` | pares de recursos distintos; o enter de BACK e o espelho do exit de FORWARD (anim `slide_in_from_left_back` / `slide_out_to_left_forward`) |
| CA-28 | ui | menu aberto | clicar nos 4 botoes (3 do enunciado + configuracoes) | Intent para RegisterPerson, AddExpense, Split, Settings |
| CA-29 | ui | tela de despesa | marcar / desmarcar o CheckBox | Spinner `isEnabled` false / true |
| CA-30 | ui | cenario CA-04 | abrir `SplitActivity` | RecyclerView com 3 itens contendo nome e valor |
| CA-31 | ui | tela de cadastro | inspecionar o campo | `AutoCompleteTextView` com threshold 1 |
| CA-32 | ui | recursos | comparar `values/strings.xml` com `values-en/strings.xml` | mesmo conjunto de chaves; pt-BR e o padrao |
| CA-38 | ui | menu aberto | clicar em "Cadastro de Pessoas" | a transicao pendente aplicada e o par FORWARD |
| CA-39 | ui | tela de cadastro aberta a partir do menu | acionar voltar (`onBackPressedDispatcher`) | a Activity termina e a transicao aplicada e o par BACK |
| CA-40 | ambas | escala de animacao 0 | abrir uma tela | `CubistShardsView` nao inicia animacao (verificacao cognitiva + leitura do guard) |
| CA-42 | logica | VM de despesa com io lento; amount "15,00", shared=true | `add()` duas vezes antes da primeira terminar | uma linha em `expenses`; um unico evento Added |
| CA-43 | ui | menu aberto e facetas encerradas | (a) ir ao Home e voltar; (b) abrir Cadastro e voltar; (c) abrir Cadastro, recriar o menu (process death) e voltar | (a) facetas nao tocam; (b) e (c) facetas tocam |
| CA-44 | logica | preferencias limpas | `markLanguageDefaulted()` duas vezes; nova instancia | true, false; false (persistido); a MainActivity decide via `MainViewModel`, sem tocar SharedPreferences |
| CA-45 | ui | `PassThroughAdapter` com ["Maria da Silva","Pedro Lima"] | `filter("ma")` | resultado com count 2 (o dropdown nao fecha a cada tecla) |
| CA-33 | ambas | — | revisao de codigo (cognitivo + grep) | dominio sem `android.*`; banco e rede fora da main thread; nenhum identificador em portugues no codigo |

## 5. Diagramas

### Fluxograma
```mermaid
flowchart TD
  A["Menu"] --> B["Cadastro de Pessoas"]
  A --> C["Lancar Despesas"]
  A --> D["Ratear Conta"]
  A --> S["Configuracoes: idioma e moeda"]
  B --> B1{"Nome vazio ou ja no rateio?"}
  B1 -- "sim" --> B2["Mensagem de erro"]
  B1 -- "nao" --> B3["Grava allPeople e peopleToSplit"]
  C --> C1{"Valor valido na moeda atual?"}
  C1 -- "nao" --> C2["Mensagem de erro"]
  C1 -- "sim" --> C3{"Compartilhada?"}
  C3 -- "sim" --> C4["Grava expenses com payerId NULL"]
  C3 -- "nao" --> C5{"Quem Paga escolhido?"}
  C5 -- "nao" --> C2
  C5 -- "sim" --> C6["Grava expenses com payerId"]
  D --> D1{"Alguma despesa em outra moeda?"}
  D1 -- "nao" --> D3["Rateia e lista"]
  D1 -- "sim" --> D2{"Cotacao de hoje ou em cache?"}
  D2 -- "sim" --> D3
  D2 -- "nao" --> D4["Erro: cotacao indisponivel"]
```

### Caso de uso
```mermaid
flowchart LR
  U(["Usuario"]) --> UC1(["Cadastrar pessoa"])
  U --> UC2(["Lancar despesa"])
  U --> UC3(["Ver rateio"])
  U --> UC6(["Escolher idioma e moeda"])
  UC1 -. "inclui" .-> UC4(["Receber sugestao de nome"])
  UC2 -. "estende" .-> UC5(["Escolher quem paga"])
  UC3 -. "inclui" .-> UC7(["Obter cotacao do dia"])
  UC7 --- API(["AwesomeAPI"])
```

### Sequencia (Q4 com conversao)
```mermaid
sequenceDiagram
  actor U as Usuario
  participant A as SplitActivity
  participant VM as SplitViewModel
  participant UC as CalculateSplit
  participant R as ExchangeRateRepository
  participant API as AwesomeAPI
  U->>A: abre Ratear Conta
  A->>VM: load() em onStart
  VM->>UC: invoke()
  UC->>UC: participantes, despesas, moeda atual
  alt ha despesa em outra moeda
    UC->>R: todayRate()
    R->>API: "GET /json/last/USD-BRL (se cache nao e de hoje)"
    API-->>R: "bid, create_date"
    R-->>UC: "Outcome<ExchangeRate>"
  end
  UC->>UC: converte e SplitCalculator.split
  UC-->>VM: "Outcome<SplitResult>"
  VM-->>A: "SplitState.Ready"
```

## 6. Riscos e mitigacoes
- Arredondamento -> CA-05/CA-07 + invariante na moeda exibida
- Rotacao -> SavedStateHandle (CA-25)
- Main thread -> dispatcher injetado; rede em IO (CA-33)
- Duplicidade -> UNIQUE COLLATE NOCASE (CA-10)
- Sem participante -> PAYER_REQUIRED (CA-15)
- Rede indisponivel -> cache do ultimo valor (CA-19) e erro explicito (CA-20/CA-24)
- API muda formato -> parse falha vira RATE_UNAVAILABLE, nunca crash (CA-21)
- Privacidade -> requisicao sem nenhum dado do usuario

## 7. Decisoes da instigacao tecnica
- Despesa guarda a moeda em que foi lancada; conversao so na exibicao (nao perde o valor original)
- Conversao por despesa antes do rateio, para o invariante de soma valer na moeda exibida
- `ExchangeRate` em micro-unidades `Long`, sem `Double`
- org.json + HttpURLConnection (plataforma) em vez de Retrofit/OkHttp: zero dependencia nova para uma chamada
- Trilha dividida: logica primeiro; UI na direcao B
- Animacoes com recursos `res/anim` + `ObjectAnimator` da plataforma; nenhuma biblioteca nova (Lottie/MotionLayout descartados: peso desnecessario para movimentos geometricos)
- Direcao de navegacao explicita (`NavDirection`) em vez de inferida: a mesma Activity pode ser destino de ida e origem de volta

## Decisoes de corte de escopo (pos-senior)
Pivo: `senior_approved` gravado em 2026-12-17 (rodada 2, SIM COM CONDICOES). Achados posteriores (code-review pos-senior):
| Achado | Decisao | Razao |
|---|---|---|
| CR-1 Quem Paga reseta ao girar | card (refutado) | CA-46 prova que nao ocorre; teste mantido como guarda |
| CR-2 NOCASE so ASCII | card | entrega correta para o enunciado; caso raro de caixa acentuada |
| CR-3 corpo HTTP sem limite | card | endurecimento; endpoint fixo HTTPS |
| CR-4 rotulo sem a taxa | card | UX; valores corretos |
| CR-5 contentDescription em codigo | card | convencao; acessibilidade funciona |
Nenhum achado pos-pivo virou criterio.

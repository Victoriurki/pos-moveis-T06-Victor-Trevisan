# Documentação do módulo settings (Configurações)

> Metadados: rito !doc · gerado em 2026-12-18 · base: constitution v5 · fontes: `SYSTEM-CONTEXT/constitution.md`, `SYSTEM-CONTEXT/PROJECT.md`, `SYSTEM-CONTEXT/modules/settings.md`, `SYSTEM-CONTEXT/modules/app/sdd/IMPLEMENTED_bill-split-v1.md`, `SYSTEM-CONTEXT/modules/motion/sdd/IMPLEMENTED_seamless-language.md`, `SYSTEM-CONTEXT/cards/*.md`, `app/src/main/java/br/com/trevisansystems/billsplit/ui/settings/SettingsActivity.kt`, `ui/settings/SettingsViewModel.kt`, `ui/menu/MainActivity.kt`, `ui/menu/MainViewModel.kt`, `ui/motion/MotionActivity.kt`, `ui/expense/AddExpenseViewModel.kt`, `domain/Repositories.kt`, `domain/Models.kt`, `domain/usecase/UseCases.kt`, `data/repository/Repositories.kt`, `di/AppContainer.kt`, `res/layout/activity_settings.xml`, `AndroidManifest.xml`, testes em `app/src/test/java/br/com/trevisansystems/billsplit/`

## 1. Visão geral

A tela **Configurações** permite escolher o **idioma** (Português, padrão, ou English) e a **moeda** de exibição e lançamento (Real ou Dólar americano). Não responde a uma questão do enunciado: é um **acréscimo do desenvolvedor** (constituição v3, "Selecao de idioma ... e de moeda"; PROJECT.md, "extra").

O que a pessoa usuária faz:
- escolhe o idioma num `Spinner`; a tela atual e as telas da pilha trocam de idioma **no lugar**, sem serem recriadas;
- escolhe a moeda num `RadioGroup`; a escolha vale na hora para os próximos lançamentos (Lançar Despesas) e para o rateio (Ratear Conta), que converte pela cotação do dia as despesas lançadas em outra moeda.

## 2. Descrição técnica detalhada

### 2.1 Classes

| Camada | Classe | Papel |
|---|---|---|
| ui | `ui/settings/SettingsActivity.kt` | Tela (`MotionActivity`): `spLanguage` e `rgCurrency` (`rbBrl`, `rbUsd`) |
| ui | `ui/settings/SettingsViewModel.kt` | `currency: StateFlow<Currency>` e `onCurrencySelected` |
| ui | `ui/menu/MainActivity.kt:41-45` + `MainViewModel` | Aplica `pt-BR` só no primeiro uso |
| domain | `domain/usecase/UseCases.kt:141-147` | `GetCurrency`, `SetCurrency` (síncronos, sem dispatcher) |
| domain | `domain/Repositories.kt:18-24` | `SettingsRepository`: `currency()`, `setCurrency()`, `markLanguageDefaulted()` |
| domain | `domain/Models.kt:3` | `enum class Currency { BRL, USD }` |
| data | `data/repository/Repositories.kt:124-144` | `PrefsSettingsRepository` sobre SharedPreferences |
| di | `di/AppContainer.kt:45,51,66,73-74,77` | Arquivo `settings`, `settingsRepository`, `settings()`, `getCurrency()`, `setCurrency()` |

`SettingsActivity` cria `SettingsViewModel(container.getCurrency(), container.setCurrency())` (`SettingsActivity.kt:18-20`). O ViewModel não recebe `SavedStateHandle`: a moeda é persistida na hora e o idioma é persistido pelo AppCompat, então não há dado digitado a preservar.

### 2.2 Idioma

- Lista fixa: `pt-BR` → `settings_language_pt` e `en` → `settings_language_en` (`SettingsActivity.kt:26-28`), com `item_choice` como layout do item e do dropdown.
- A seleção inicial vem de `AppCompatDelegate.getApplicationLocales().toLanguageTags().startsWith("en")` (linha 29), aplicada com `setSelection(current, false)`, que não dispara o listener.
- Ao escolher outro item: `AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))` (linha 35).
- **Persistência**: pelo próprio AppCompat, com o metadado `autoStoreLocales = true` (`AndroidManifest.xml:53`). O app não grava o idioma em `SharedPreferences` próprias.
- **Troca no lugar**: todas as Activities declaram `android:configChanges="locale|layoutDirection"` (`AndroidManifest.xml:20-45`). `MotionActivity.onConfigurationChanged` e `onStart` chamam `renderIfLanguageChanged()`, que compara `locales|layoutDirection` com o último render e, se mudou, cancela os coletores, roda `renderScreen()` de novo, religa a seta de voltar e reaplica os insets (`MotionActivity.kt:93-135`). Em `SettingsActivity`, o re-render recalcula `current`, então o Spinner continua em English depois da troca (LC-10).
- **Idioma padrão no primeiro uso**: `MainActivity.usePortugueseOnFirstRun()` aplica `pt-BR` se `MainViewModel.shouldApplyDefaultLanguage()` (= `settings.markLanguageDefaulted()`) for `true` **e** nenhum idioma de app estiver definido (`MainActivity.kt:41-45`). `markLanguageDefaulted` devolve `true` uma única vez e grava `languageDefaulted = true` (`data/repository/Repositories.kt:134-138`).

### 2.3 Moeda

- Valor inicial: `PrefsSettingsRepository.currency()` lê a chave `currency` no arquivo `settings`; valor ausente ou desconhecido vira `Currency.BRL` (linhas 126-128).
- `SettingsViewModel._currency = MutableStateFlow(getCurrency())` (linha 13), lido no construtor, na main thread.
- `rgCurrency.check(...)` marca o rádio a partir de `viewModel.currency.value` **antes** de ligar o listener (`SettingsActivity.kt:42-45`); o re-render da troca de idioma mantém a escolha.
- `onCurrencySelected(currency)` chama `SetCurrency` → `prefs.edit().putString("currency", name).apply()` (gravação assíncrona do SharedPreferences) e atualiza o `StateFlow`.

### 2.4 SharedPreferences

| Arquivo | Chave | Dono | Uso |
|---|---|---|---|
| `settings` | `currency` | `PrefsSettingsRepository` | `BRL`/`USD`; padrão `BRL` |
| `settings` | `languageDefaulted` | `PrefsSettingsRepository` | marca que o `pt-BR` padrão já foi aplicado |
| `exchange_rate` | `brlPerUsdMicros`, `quotedAt`, `fetchedOn` | `PrefsRateCache` (módulo exchange-rate) | cache da cotação; citado aqui só porque também é SharedPreferences |

O idioma escolhido fica no armazenamento do AppCompat (`autoStoreLocales`), não nessas chaves.

### 2.5 Estado e eventos

- Único estado: `currency: StateFlow<Currency>`. Não há eventos (`SharedFlow`) nem estados de erro: `SettingsRepository` não retorna `Outcome`, porque SharedPreferences não lança exceção nesse uso.
- A Activity não coleta `currency` com `observeWhileStarted`: lê `currency.value` uma vez a cada `renderScreen()`.

## 3. Fluxos

**Trocar idioma (feliz).** Menu → Configurações → escolher "English" → `setApplicationLocales("en")` → o sistema entrega a nova configuração → `onConfigurationChanged` → `renderScreen()` no lugar, sem tela preta → textos em inglês; o Spinner fica em English. As Activities da pilha (menu) re-renderizam quando a configuração chega ou no `onStart`, ao voltar (LC-11, LC-12).

**Escolher o mesmo idioma.** `position == current` → nada acontece.

**Primeiro uso em aparelho em inglês.** `MainActivity.onCreate` → `markLanguageDefaulted()` = `true` e nenhum idioma de app definido → aplica `pt-BR`. Nas aberturas seguintes, `markLanguageDefaulted()` = `false` e a escolha do usuário é respeitada (CA-44).

**Trocar moeda (feliz).** Marcar "Dólar americano" → `onCurrencySelected(USD)` → `currency = USD` persistido. Efeitos fora da tela: `AddExpenseViewModel` relê a moeda (`_currency.value = getCurrency()`, linha 102) e remascara o valor digitado (AM-07); `CalculateSplit` passa a exibir em USD e converte as despesas em BRL pela cotação do dia (CA-23).

**Moeda gravada inválida ou ausente.** `currency()` devolve `BRL`.

**Caminhos de erro.** Não há caminho de erro observável no módulo: o SharedPreferences não devolve falha nesse uso, e o `setApplicationLocales` não tem retorno. A falha de cotação causada por uma troca de moeda aparece em Ratear Conta (`Error(RATE_UNAVAILABLE)`), não aqui.

## 4. Diagramas

### 4.1 Fluxograma: tela de Configurações

```mermaid
flowchart TD
  A["renderScreen()"] --> B["Spinner: Português e English"]
  A --> C["RadioGroup: marca BRL ou USD a partir de currency.value"]
  B --> D{"Item escolhido diferente do atual?"}
  D -- "não" --> E["Nada acontece"]
  D -- "sim" --> F["AppCompatDelegate.setApplicationLocales(tag)"]
  F --> G["AppCompat persiste (autoStoreLocales)"]
  F --> H["onConfigurationChanged: locale mudou"]
  H --> I["renderScreen() de novo, sem recriar a Activity"]
  C --> J["Rádio marcado"]
  J --> K["onCurrencySelected(moeda)"]
  K --> L["SetCurrency: SharedPreferences settings, chave currency"]
  K --> M["currency StateFlow atualizado"]
  L --> N["Lançar Despesas e Ratear Conta leem a nova moeda"]
```

### 4.2 Sequência: troca de idioma no lugar

```mermaid
sequenceDiagram
  participant U as Pessoa
  participant A as SettingsActivity
  participant AC as AppCompatDelegate
  participant M as MotionActivity base
  U->>A: escolhe English no Spinner
  A->>AC: setApplicationLocales(en)
  AC->>AC: grava o idioma (autoStoreLocales)
  AC-->>M: onConfigurationChanged com locale en
  M->>M: renderIfLanguageChanged compara a chave de configuração
  M->>M: cancela os coletores da renderização anterior
  M->>A: renderScreen()
  A->>AC: getApplicationLocales()
  AC-->>A: en
  A->>A: Spinner com seleção 1 e textos em inglês
```

### 4.3 Sequência: troca de moeda

```mermaid
sequenceDiagram
  participant U as Pessoa
  participant A as SettingsActivity
  participant VM as SettingsViewModel
  participant UC as SetCurrency
  participant R as PrefsSettingsRepository
  participant SP as SharedPreferences settings
  U->>A: marca Dólar americano
  A->>VM: onCurrencySelected(USD)
  VM->>UC: invoke(USD)
  UC->>R: setCurrency(USD)
  R->>SP: putString currency USD e apply
  VM->>VM: currency = USD
  Note over SP: AddExpenseViewModel e CalculateSplit leem currency na próxima carga
```

### 4.4 Sequência: idioma padrão no primeiro uso

```mermaid
sequenceDiagram
  participant M as MainActivity
  participant VM as MainViewModel
  participant R as PrefsSettingsRepository
  participant AC as AppCompatDelegate
  M->>VM: shouldApplyDefaultLanguage()
  VM->>R: markLanguageDefaulted()
  R-->>VM: true só na primeira vez e grava languageDefaulted
  VM-->>M: true
  M->>AC: getApplicationLocales()
  AC-->>M: vazio
  M->>AC: setApplicationLocales(pt-BR)
```

## 5. Integrações

- **AppCompatDelegate**: `getApplicationLocales`/`setApplicationLocales` em `SettingsActivity` e `MainActivity`; persistência por `autoStoreLocales` (`AndroidManifest.xml:53`). Funciona do minSdk 24 ao 36 (decisão arquitetural da constituição).
- **SharedPreferences**: arquivo `settings` (`AppContainer.kt:45,77`), com as chaves `currency` e `languageDefaulted`. Só `PrefsSettingsRepository` acessa esse arquivo.
- **menu**: `btnSettings` → `navigateForward(SettingsActivity)`; `MainViewModel` usa `SettingsRepository` direto, sem caso de uso (card R2-1).
- **expenses**: `AddExpense` grava cada despesa na moeda atual (`settings.currency()`, `UseCases.kt:96`); `AddExpenseViewModel` remascara o valor quando a moeda muda.
- **split / exchange-rate**: `CalculateSplit` usa a moeda atual como moeda de exibição e só pede cotação quando há despesa em outra moeda.
- **motion**: `MotionActivity` faz o re-render no lugar (SDD seamless-language) e aplica transições e guarda de toque na seta de voltar.
- **persistence**: nenhuma tabela SQLite; só SharedPreferences.

## 6. Invariantes (constituição v5, verificados no código)

| Invariante | Evidência |
|---|---|
| Toda string ao usuário existe em pt-BR (padrão) e en, com as mesmas chaves | `settings_language_pt`/`settings_language_en` e demais; CA-32 |
| Troca de idioma redesenha a tela no lugar, sem recriar a Activity | `configChanges` no manifest; `MotionActivity.kt:93-135`; LC-01, LC-02, LC-10 |
| Dado da tela não se perde na troca de idioma | moeda relida do `StateFlow`; idioma relido do AppCompat a cada render |
| SharedPreferences só para moeda, marca de idioma padrão e cache da cotação | chaves em `PrefsSettingsRepository` e `PrefsRateCache`; o idioma fica no AppCompat |
| Activities não acessam `SharedPreferences` diretamente | `SettingsActivity` usa só o ViewModel e o `AppCompatDelegate` (que não é SharedPreferences do app) |
| Repositórios e casos de uso só no `AppContainer` | `AppContainer.kt:51,73-74` |
| `domain` sem `android.*` | `GetCurrency`/`SetCurrency` e `SettingsRepository` são Kotlin puro |
| Identificadores em inglês | `spLanguage`, `rgCurrency`, `rbBrl`, `rbUsd`, `currency`, `languageDefaulted` |
| Moedas permitidas: BRL e USD | `enum Currency { BRL, USD }`; outras moedas estão fora do escopo |

## 7. Riscos técnicos

1. **Moeda lida na main thread** — `GetCurrency` roda no construtor do `SettingsViewModel` (e do `AddExpenseViewModel`) e lê SharedPreferences na main thread; a primeira leitura pode bloquear enquanto o arquivo carrega. Card `2026-12-17-follow-ups-do-senior-review-bill-split-v1.md`, item 7.
2. **`markLanguageDefaulted` mistura idioma numa interface de moeda** e faz "testa e marca" numa só chamada. Cards bill-split-v1 R2-1 e R2-3.
3. **Sem teste em API < 33** — a troca de idioma e o primeiro uso abaixo do Android 13 dependem do caminho em `onStart` (LC-12); falta Robolectric com android-all 28. Card `2026-12-17-follow-ups-seamless-language.md`, item 1.
4. **Shards cortados no primeiro uso (API 33+)** — o re-render assíncrono do idioma padrão corta a animação FORWARD uma vez. Card seamless-language, item 2.
5. **Diálogos abertos durante troca de idioma pelo sistema** mantêm o texto antigo (`ConfirmDialog`, `DeletePersonDialog`). Cards split-history, item 2, e registered-people-list, item 1.
6. **Spinner e RadioGroup fora do guarda de toque** — só a seta de voltar passa por `onSafeClick`. Como as duas ações são idempotentes, o risco é baixo; a regra da constituição cita "botão, seta e confirmação".
7. **Troca de moeda sem cotação** — escolher uma moeda diferente das despesas, sem cache e sem rede, só aparece como erro em Ratear Conta (`RATE_UNAVAILABLE`); Configurações não avisa.
8. **Sem teste do `SettingsViewModel` nem do `RadioGroup`** — `onCurrencySelected` e a marcação do rádio após o re-render não têm teste dedicado (lacuna de cobertura).

## 8. Aderência ao estado atual

| Fonte | Diz | Código | Situação |
|---|---|---|---|
| `modules/settings.md` (cabeçalho) | base constitution v3, SDD `modules/app/sdd/bill-split-v1.md` v3 | constituição v5; SDD `IMPLEMENTED_bill-split-v1.md` | **Desatualizado** (metadados); linha `atualizado` acrescentada neste rito |
| `modules/settings.md` | Spinner de idioma via `AppCompatDelegate.setApplicationLocales`; RadioGroup Real/Dólar | `SettingsActivity.kt:26-45` | Confere |
| `modules/settings.md` | `PrefsSettingsRepository` (arquivo `settings`, padrão BRL); `GetCurrency`/`SetCurrency` | `data/repository/Repositories.kt:124-144` | Confere; o repositório também tem `markLanguageDefaulted` (não citado) |
| `modules/settings.md` | não menciona a troca no lugar | `configChanges` + `renderScreen()` (SDD seamless-language) | Lacuna do documento do módulo |
| SDD seamless-language §2 | "as 5 Activities" declaram `configChanges` | o manifest tem 6 (a `HistoryActivity` entrou depois, pelo SDD split-history) | Contagem do SDD superada; o comportamento confere (LC-01) |
| SDD bill-split-v1 §3 | `SettingsViewModel(GetCurrency, SetCurrency)` com `currency` e `onCurrencySelected` | `SettingsViewModel.kt:11-19` | Confere |
| SDD bill-split-v1 §3 | idioma persistido pelo AppCompat (`autoStoreLocales`); moeda em `settings`, padrão BRL | manifest linha 53; `Repositories.kt:126-131` | Confere |
| Constituição | "Activities ... falam só com o seu ViewModel" | `SettingsActivity` e `MainActivity` chamam `AppCompatDelegate` direto | Leitura possível: `AppCompatDelegate` não está na lista proibida (banco, SharedPreferences, rede, DAO, repositório); mas o estado de idioma não passa por ViewModel |
| Constituição | "Acesso ao banco e à rede nunca roda na main thread" | `GetCurrency`/`SetCurrency` sem dispatcher | Não viola a letra (SharedPreferences não é banco nem rede); ver risco 1 |

## 9. Testes que cobrem o módulo

| Arquivo | IDs |
|---|---|
| `app/src/test/java/br/com/trevisansystems/billsplit/data/SettingsAndRatesTest.kt` | CA-17 (moeda padrão BRL e persistência), CA-44 (idioma padrão aplicado uma vez) |
| `ui/SeamlessLanguageTest.kt` | LC-01 (`configChanges` em todas as telas), LC-02 (Configurações troca idioma no lugar), LC-10 (Spinner fica em English após o re-render), LC-11 e LC-12 (menu e caminho sem callback) |
| `ui/ScreensTest.kt` | CA-28 (menu abre Configurações), CA-32 (mesmas chaves pt/en) |
| `ui/InputSafetyScreensTest.kt` | IS-02 e IS-03 (duplo toque no botão Configurações do menu) |
| `ui/ViewModelsTest.kt` | AM-07 (valor remascarado quando a moeda muda: efeito da troca de moeda em Lançar Despesas) |
| `data/CalculateSplitTest.kt` | CA-23 (exibição em USD convertendo cada despesa: efeito da moeda escolhida) |

Sem teste: `SettingsViewModel.onCurrencySelected` e o `RadioGroup` da tela (risco 8).

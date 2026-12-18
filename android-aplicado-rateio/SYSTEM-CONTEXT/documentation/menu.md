# Módulo menu — documentação técnica

> Metadados: rito !doc · gerado em 2026-12-18 · base: constitution v5 · fontes: `SYSTEM-CONTEXT/constitution.md`, `SYSTEM-CONTEXT/PROJECT.md`, `SYSTEM-CONTEXT/modules/menu.md`, `SYSTEM-CONTEXT/modules/app/sdd/IMPLEMENTED_bill-split-v1.md`, `SYSTEM-CONTEXT/modules/motion/sdd/IMPLEMENTED_input-safety.md`, `SYSTEM-CONTEXT/modules/motion/sdd/IMPLEMENTED_seamless-language.md`, `SYSTEM-CONTEXT/modules/history/sdd/IMPLEMENTED_split-history.md`, `SYSTEM-CONTEXT/cards/*.md`, `app/src/main/AndroidManifest.xml`, `ui/menu/MainActivity.kt`, `ui/menu/MainViewModel.kt`, `ui/motion/MotionActivity.kt`, `ui/motion/TransitionSpec.kt`, `ui/ClickGuard.kt`, `di/AppContainer.kt`, `BillSplitApp.kt`, `domain/Repositories.kt`, `data/repository/Repositories.kt`, `res/layout/activity_main.xml`, `res/values/strings.xml`, `res/values/integers.xml`, `test/.../ui/ScreensTest.kt`, `test/.../ui/InputSafetyScreensTest.kt`, `test/.../ui/SeamlessLanguageTest.kt`, `test/.../ui/SplitHistoryScreensTest.kt`, `test/.../data/SettingsAndRatesTest.kt`

Caminhos de código relativos a `app/src/main/java/br/com/trevisansystems/billsplit/`; testes relativos a `app/src/test/java/br/com/trevisansystems/billsplit/`.

## 1. Visão geral

O menu é a tela inicial (LAUNCHER) do app. O usuário escolhe para onde ir:

| Botão (id) | Texto pt-BR (`strings.xml`) | Destino |
|---|---|---|
| `btnRegisterPeople` | "01 Cadastro de Pessoas" | `RegisterPersonActivity` (módulo people) |
| `btnAddExpense` | "02 Lançar Despesas" | `AddExpenseActivity` (módulo expenses) |
| `btnSplit` | "03 Ratear Conta" | `SplitActivity` (módulo split) |
| `btnHistory` | "04 Histórico de rateios" | `HistoryActivity` (módulo history) |
| `btnSettings` | "05 Configurações" | `SettingsActivity` (módulo settings) |

Atende à **Q1** do enunciado: menu principal com as três opções Cadastrar Pessoas, Lançar Despesas e Ratear Conta. Histórico e Configurações são extras previstos nas `fronteiras` da constituição v5.

No primeiro uso, o menu também aplica o idioma padrão do app (pt-BR), mesmo que o aparelho esteja em inglês.

## 2. Descrição técnica detalhada

### Classes

- **`ui/menu/MainActivity.kt`**: estende `MotionActivity` (base de todas as telas).
  - `override val isRoot = true` (`MainActivity.kt:19`): o voltar do sistema sai do app, porque a base só registra o callback de voltar quando `!isRoot` (`MotionActivity.kt:89`).
  - O ViewModel é criado por `viewModelFactory { initializer { MainViewModel(container.settings()) } }` (`MainActivity.kt:21-23`).
  - `onCreate` chama `super.onCreate`, que já faz o primeiro `render()`, e em seguida `usePortugueseOnFirstRun()` (`MainActivity.kt:25-28`).
  - `renderScreen()` infla `ActivityMainBinding` e liga os 5 botões com `onSafeClick { navigateForward(...) }` (`MainActivity.kt:30-38`).
  - `usePortugueseOnFirstRun()` (`MainActivity.kt:41-45`): se `viewModel.shouldApplyDefaultLanguage()` for true **e** `AppCompatDelegate.getApplicationLocales().isEmpty`, chama `setApplicationLocales(LocaleListCompat.forLanguageTags("pt-BR"))`.
- **`ui/menu/MainViewModel.kt`**: um único método, `shouldApplyDefaultLanguage(): Boolean = settings.markLanguageDefaulted()` (`MainViewModel.kt:9`). Não tem `StateFlow`, `SavedStateHandle` nem eventos.
- **`domain.SettingsRepository.markLanguageDefaulted()`** (`domain/Repositories.kt:22-23`), implementado por **`PrefsSettingsRepository`** (`data/repository/Repositories.kt:134-138`). Lê a chave booleana `languageDefaulted` no arquivo de SharedPreferences `settings`. Se for false, grava true com `apply()` e devolve true. Nas chamadas seguintes, devolve false.
- **Base `ui/motion/MotionActivity.kt`** (comportamento herdado):
  - `onSafeClick` usa um `ClickGuard` por tela, com janela `R.integer.click_guard_ms` = 600 ms (`MotionActivity.kt:52-57`).
  - `navigateForward` marca `awaitingReturn = true`, chama `startActivity` e, abaixo do API 34, aplica `overridePendingTransition` com o par FORWARD (`MotionActivity.kt:159-167`).
  - `onResume` toca os shards BACK só se a tela tiver aberto outra (`MotionActivity.kt:146-152`).
  - `onPostCreate` toca os shards FORWARD quando `savedInstanceState == null`.
  - A troca de idioma redesenha a tela no lugar (`renderIfLanguageChanged`), sem recriar a Activity. O manifest declara `configChanges="locale|layoutDirection"` para a `MainActivity`.

### Layout `res/layout/activity_main.xml`

`FrameLayout#screenRoot` com:
- `CubistBackdropView` (`facetVariant=0`);
- `ScrollView` contendo o logo, `brand_name`, `menu_title` ("Rateio"), `menu_subtitle` e os 5 `Button`. `btnSplit` usa `@style/BrutalButton`; os demais usam `BrutalButton.Secondary`;
- `CubistShardsView#shards` por cima.

### Estado, eventos, validações e erros

Não há estado de tela, eventos nem validação. Nenhum `AppError` é emitido por este módulo. A única persistência é a flag `languageDefaulted` em SharedPreferences.

## 3. Fluxos

- **Caminho feliz (navegação):** o usuário toca num botão → `ClickGuard.accept()` devolve true → `navigateForward(Tela::class.java)` → a nova Activity abre com a transição FORWARD. Ao voltar dela, o menu toca os shards BACK em `onResume`.
- **Toque duplo ou dois botões em menos de 600 ms:** o segundo toque é descartado em silêncio, e só uma tela abre (IS-02). Depois da janela, um novo toque funciona (IS-03).
- **Primeiro uso:**
  - `markLanguageDefaulted()` devolve true e grava a flag.
  - Se o usuário ainda não escolheu idioma por app, o app aplica pt-BR. O conteúdo é redesenhado no lugar por `onConfigurationChanged`/`onStart` da base.
  - Nos usos seguintes, `markLanguageDefaulted()` devolve false e nada é aplicado.
  - Mesmo que já exista idioma por app, a flag é marcada no primeiro uso, porque o `&&` avalia o ViewModel primeiro.
- **Voltar do sistema no menu:** como `isRoot = true`, a base não intercepta, e o app sai normalmente.
- **Retorno da Home/recentes:** `awaitingReturn` é false, então não há animação (CA-43a).
- **Caminho de erro:** não existe no código do módulo. Uma falha de `SharedPreferences.apply()` não é observável aqui.

## 4. Diagramas

### Fluxograma — abertura e navegação

```mermaid
flowchart TD
  A["App aberto (LAUNCHER)"] --> B["MotionActivity.onCreate: render()"]
  B --> C["MainActivity.usePortugueseOnFirstRun()"]
  C --> D{"markLanguageDefaulted() == true?"}
  D -- "não" --> F["Menu exibido"]
  D -- "sim" --> E{"getApplicationLocales() vazio?"}
  E -- "não" --> F
  E -- "sim" --> G["setApplicationLocales(pt-BR)"]
  G --> H["Redesenho no lugar (renderIfLanguageChanged)"]
  H --> F
  F --> I["Toque num dos 5 botões"]
  I --> J{"ClickGuard.accept() (600 ms)?"}
  J -- "não" --> F
  J -- "sim" --> K["navigateForward: awaitingReturn = true + startActivity"]
  K --> L["Cadastro / Lançar / Ratear / Histórico / Configurações"]
  L --> M["Volta ao menu: onResume toca shards BACK"]
  M --> F
```

### Sequência — primeiro uso e navegação

```mermaid
sequenceDiagram
  actor U as Usuario
  participant MA as MainActivity
  participant VM as MainViewModel
  participant SR as PrefsSettingsRepository
  participant ACD as AppCompatDelegate
  U->>MA: abre o app
  MA->>MA: super.onCreate faz render e liga os botoes
  MA->>VM: shouldApplyDefaultLanguage()
  VM->>SR: markLanguageDefaulted()
  SR-->>VM: true no primeiro uso e grava languageDefaulted
  VM-->>MA: true
  MA->>ACD: getApplicationLocales()
  ACD-->>MA: lista vazia
  MA->>ACD: setApplicationLocales pt-BR
  ACD-->>MA: onConfigurationChanged redesenha no lugar
  U->>MA: toca 01 Cadastro de Pessoas
  MA->>MA: ClickGuard.accept() devolve true
  MA->>MA: navigateForward com transicao FORWARD
```

## 5. Integrações

- **Módulos de tela:** abre as Activities de people, expenses, split, history e settings por `Intent` explícito, via `navigateForward`.
- **motion:** herda transições, shards, guarda de toque, teclado e redesenho no lugar de `MotionActivity`.
- **settings/persistence:** usa só a flag `languageDefaulted` em SharedPreferences (`settings`), por meio de `AppContainer.settings()` (`di/AppContainer.kt:66`).
- **Banco SQLite:** nenhuma. O menu não lê nem grava tabelas.
- **Rede:** nenhuma.

## 6. Invariantes (constituição v5, verificados no código)

| Invariante | Verificação no código |
|---|---|
| Menu com as três opções do enunciado, mais Histórico e Configurações | `activity_main.xml`: os 5 botões |
| Todo botão passa pelo guarda de toque | os 5 usam `onSafeClick` (`MainActivity.kt:33-37`) |
| Toda transição declara a direção | `navigateForward` → `TransitionSpec.of(NavDirection.FORWARD)` |
| Troca de idioma redesenha no lugar, sem recriar | manifest `configChanges="locale|layoutDirection"`; `renderScreen()` |
| Activity não acessa SharedPreferences diretamente | a leitura e a escrita passam por `MainViewModel` → `SettingsRepository` |
| Repositórios só são instanciados no `AppContainer` | `PrefsSettingsRepository` é criado em `AppContainer.kt:51` |
| Strings vêm de `strings.xml` (pt-BR e en) | todos os textos do layout usam `@string/...` |
| Animação desligada com escala 0 | os shards usam o guarda de `Motion.enabled` (módulo motion) |

## 7. Riscos técnicos

- **Card R2-1** (`cards/2026-12-17-follow-ups-do-senior-review-bill-split-v1.md`, item 13): `MainViewModel` recebe `SettingsRepository` direto, sem caso de uso. As demais telas seguem o caminho ViewModel → caso de uso.
- **Card R2-3** (mesmo arquivo, item 15): `markLanguageDefaulted` testa e marca numa única chamada, e fica numa interface de domínio que também cuida de moeda.
- **Card seamless-language item 2:** no API 33+, os shards FORWARD do primeiro uso são cortados pelo redesenho assíncrono do idioma padrão. É cosmético e acontece uma vez.
- **Card seamless-language item 1:** não há teste em Robolectric com SDK abaixo de 33 para o primeiro uso.
- **Card bill-split-v1 item 9:** o caminho de transição abaixo do API 34 (`overridePendingTransition`) não é exercitado, porque o Robolectric está fixado no SDK 35.
- **Card input-safety itens 3 e 4:** o voltar do sistema fica fora do guarda. O guarda compartilhado ignora, em silêncio, um segundo botão diferente tocado dentro de 600 ms.
- **Card bill-split-v1 item 12:** o app usa as fontes do sistema (`sans-serif-black`, `monospace`) no lugar de Archivo Black e Space Mono.
- **Leitura de SharedPreferences na main thread:** `markLanguageDefaulted()` roda em `onCreate`. A constituição só proíbe banco e rede na main thread, então não é violação formal.

## 8. Aderência ao estado atual

| Fonte | O que diz | Código | Situação |
|---|---|---|---|
| `modules/menu.md` (antes desta atualização) | "botões Cadastro de Pessoas, Lançar Despesas, Ratear Conta e Configurações" | 5 botões, incluindo `btnHistory` | **Divergente**: falta Histórico (entrou com o SDD split-history, HS-12) |
| `modules/menu.md` | "sem ViewModel" | `MainViewModel` existe e decide o idioma padrão (CA-44) | **Divergente**: o texto vem da v3, antes da rodada 2 do senior review |
| `modules/menu.md` / `PROJECT.md` | "idioma padrão no primeiro uso" | `usePortugueseOnFirstRun` | Aderente |
| SDD bill-split-v1 CA-28 | o menu abre 4 telas | o teste cobre 4. O Histórico é coberto por HS-12 | Aderente (cobertura dividida) |
| SDD input-safety IS-02/IS-03 | toque duplo abre uma tela; o guarda libera depois da janela | `onSafeClick` + `ClickGuard(600)` | Aderente |
| Constituição: "dimensões vêm de recursos do tema; literal em layout é proibido" | — | `activity_main.xml` tem literais `36dp`, `10dp`, `150dp`, `4dp`, `13sp`, `32dp` | **Divergente** com o invariante (literais de dimensão no layout) |
| Constituição: "Activities falam só com o seu ViewModel" | — | a Activity obtém `container.settings()` (repositório) para montar o ViewModel na factory | Zona cinzenta: o acesso serve só para injeção. O repositório não é usado na Activity (card R2-1) |

## 9. Testes que cobrem o módulo

| Arquivo | CAs |
|---|---|
| `ui/ScreensTest.kt` | CA-28 (botões abrem as telas), CA-38 (par FORWARD ao abrir pelo menu), CA-43 (shards BACK só no retorno de uma tela aberta pelo menu), CA-32 (mesmas chaves pt-BR/en) |
| `ui/InputSafetyScreensTest.kt` | IS-02 (toque duplo abre uma tela), IS-03 (o guarda libera depois da janela) |
| `ui/SeamlessLanguageTest.kt` | LC-01 (todas as telas tratam locale), LC-06 (o menu troca no lugar e segue navegando), LC-07 (redesenho não dispara shards), LC-11 (menu parado troca no lugar e toca BACK no retorno), LC-12 (locale aplicado sem callback é redesenhado no `onStart` do menu) |
| `ui/SplitHistoryScreensTest.kt` | HS-12 (o menu abre o Histórico) |
| `data/SettingsAndRatesTest.kt` | CA-44 (`markLanguageDefaulted` true, depois false, persistido) |
| `ui/TransitionSpecTest.kt` | CA-37 (pares FORWARD/BACK espelhados) |

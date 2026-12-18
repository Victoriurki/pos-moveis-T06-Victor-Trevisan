# Módulo motion — transições, troca de idioma no lugar, teclado e guarda de toque

> Metadados: rito !doc · gerado em 2026-12-18 · base: constitution v5 · fontes: `app/src/main/java/br/com/trevisansystems/billsplit/ui/motion/MotionActivity.kt`, `ui/motion/Motion.kt`, `ui/motion/TransitionSpec.kt`, `ui/motion/CubistShardsView.kt`, `ui/motion/CubistBackdropView.kt`, `ui/ClickGuard.kt`, `ui/UiSupport.kt`, `ui/ConfirmDialog.kt`, `ui/people/DeletePersonDialog.kt` (guarda), `ui/menu/MainActivity.kt`, `ui/split/SplitActivity.kt`, `ui/people/RegisterPersonActivity.kt` e `ui/expense/AddExpenseActivity.kt` (usos), `app/src/main/res/anim/*.xml` (9 arquivos), `res/values/integers.xml`, `res/values/themes.xml`, `res/drawable/bg_button_primary.xml`, `res/layout/activity_*.xml` (`shards` e `CubistBackdropView`), `app/src/main/AndroidManifest.xml`, `app/src/test/resources/robolectric.properties`, testes `ui/TransitionSpecTest.kt`, `ui/ScreensTest.kt`, `ui/SeamlessLanguageTest.kt`, `ui/TapOutsideKeyboardTest.kt`, `ui/ClickGuardTest.kt`, `ui/InputSafetyScreensTest.kt`, `data/IdempotencyTest.kt`; contexto `SYSTEM-CONTEXT/constitution.md`, `PROJECT.md`, `modules/motion.md`, SDDs `modules/app/sdd/IMPLEMENTED_bill-split-v1.md` (§3.6), `modules/motion/sdd/IMPLEMENTED_seamless-language.md`, `IMPLEMENTED_tap-outside-keyboard.md`, `IMPLEMENTED_input-safety.md`, cards `SYSTEM-CONTEXT/cards/*.md`

Caminhos de código abaixo são relativos a `app/src/main/java/br/com/trevisansystems/billsplit/`.

## 1. Visão geral

`motion` é a base de todas as telas. As seis Activities (menu, cadastro, despesas, rateio, histórico, configurações) estendem `MotionActivity`, que concentra:
- **Navegação com direção explícita** (`NavDirection.FORWARD`/`BACK`) e um par de animações `res/anim` espelhadas por direção, além da varredura de facetas cubistas (`CubistShardsView`) no mesmo sentido.
- **Troca de idioma no lugar**: o manifesto declara `configChanges="locale|layoutDirection"` e a tela é re-renderizada (`renderScreen()`) na mesma janela, sem recriar a Activity e sem quadro preto.
- **Coletores ligados à renderização** (`observeWhileStarted`), cancelados a cada re-render.
- **Teclado**: um toque fora do campo em foco esconde o teclado e libera o foco para `screenRoot`.
- **Guarda de toque**: um `ClickGuard` por tela (600 ms) atende botões, setas e ações de teclado. Os diálogos têm guarda próprio.
- **Insets edge-to-edge** (targetSdk 36) e barras de sistema claras.
- **Acessibilidade**: nenhuma animação decorativa quando a escala de animadores do sistema é 0.

Os utilitários de entrada protegida (`blockPaste`, `showFeedback`) vivem em `ui/UiSupport.kt` e pertencem a este módulo pelo SDD input-safety.

## 2. Descrição técnica detalhada

### 2.1 `MotionActivity` (`ui/motion/MotionActivity.kt`)
| Membro | Linhas | Comportamento |
|---|---|---|
| `container` | 40 | `AppContainer` da `BillSplitApp` (DI manual) |
| `isRoot` | 43 | `false` por padrão; `MainActivity` sobrescreve com `true` (`ui/menu/MainActivity.kt:19`), e o voltar do sistema sai do app normalmente |
| `awaitingReturn` | 49, 82, 154-157 | `true` depois de `navigateForward`; salvo no `Bundle` (`KEY_AWAITING_RETURN`), sobrevive à recriação |
| `clickGuard` | 52 | `ClickGuard(R.integer.click_guard_ms)`, com 600 ms em `res/values/integers.xml` |
| `View.onSafeClick` | 55-57 | `setOnClickListener` que só executa se `clickGuard.accept()` |
| `guarded` | 60-62 | mesmo guarda para ações que não são clique (por exemplo "Concluído" do teclado, IS-15) |
| `renderScreen()` | 73 | abstrato: inflate, `setContentView`, listeners e coletores |
| `observeWhileStarted` | 76-78 | `lifecycleScope.launch { repeatOnLifecycle(STARTED) }` guardado em `screenJobs` |
| `configKey()` | 70 | `"<locales.toLanguageTags()>|<layoutDirection>"` |
| `render()` | 128-135 | cancela e limpa `screenJobs`, chama `renderScreen()`, `bindBackButton()`, `applySystemBarInsets()` e grava `renderedFor = configKey()` |
| `renderIfLanguageChanged()` | 124-126 | só re-renderiza se `configKey() != renderedFor` (LC-13) |
| `dispatchTouchEvent` | 106-112 | em `ACTION_DOWN`, se `window.decorView.findFocus()` é `EditText` e o ponto bruto está fora de `getGlobalVisibleRect`, chama `hideSoftInputFromWindow` e `clearFocus()`; sempre repassa a `super` |
| `navigateForward` | 159-167 | marca `awaitingReturn`, chama `startActivity` e, abaixo do API 34, `overridePendingTransition(FORWARD)` |
| `navigateBack` | 169-176 | `finish()` e, abaixo do API 34, `overridePendingTransition(BACK)` |
| `bindBackButton` | 179-181 | `R.id.btnBack`, se existir, recebe `onSafeClick { navigateBack() }` |
| `playShards` | 183-185 | `R.id.shards?.play(direction)` |
| `applySystemBarInsets` | 192-207 | `screenRoot.isFocusableInTouchMode = true`; barras com ícones escuros; padding com `systemBars() or ime()` |

### 2.2 Ordem de ciclo de vida
1. `onCreate` (80-91): `super`, depois restaura `awaitingReturn`. No API 34 ou superior, chama `overrideActivityTransition(OPEN, FORWARD)` e `(CLOSE, BACK)`. Se a tela não é raiz, registra `onBackPressedDispatcher.addCallback { navigateBack() }`. Por fim, `render()`.
   - `MainActivity.onCreate` chama depois `usePortugueseOnFirstRun()` (`MainActivity.kt:25-45`): na primeira execução, `setApplicationLocales("pt-BR")`, que dispara a troca de idioma.
2. `onStart` (100-103): `renderIfLanguageChanged()`. Cobre o caminho abaixo do API 33, em que o AppCompat troca os recursos sem chamar `onConfigurationChanged` (LC-12).
3. `onPostCreate` (137-140): `playShards(FORWARD)` só se `savedInstanceState == null`, ou seja, numa abertura real e não numa recriação.
4. `onResume` (146-152): se `awaitingReturn`, zera a flag e chama `playShards(BACK)`. Voltar da Home, do multitarefa ou do desbloqueio não anima (CA-43).
5. `onConfigurationChanged` (94-97): `renderIfLanguageChanged()`. Não toca shards (LC-07) e as telas não reagendam a cascata.
6. `onSaveInstanceState` (154-157): persiste `awaitingReturn`.

A rotação **não** está em `configChanges`: a Activity é recriada e o estado vem de ViewModel/SavedStateHandle (LC-01, CA-46).

### 2.3 Transições (`ui/motion/TransitionSpec.kt`, `res/anim`)
`TransitionSpec.of(direction): Pair<enterAnim, exitAnim>`:

| Direção | enter | exit |
|---|---|---|
| FORWARD | `slide_in_from_right_forward`: translate X de 100% a 0%, rotate de -4° a 0° (pivô 0%,100%), `brutal_overshoot` (tensão 1,2) | `slide_out_to_left_forward`: translate X de 0 a -25%, scale de 1 a 0,94, accelerate |
| BACK | `slide_in_from_left_back`: translate X de -25% a 0, scale de 0,94 a 1, decelerate | `slide_out_to_right_back`: translate X de 0 a 100%, rotate de 0° a 4°, anticipate |

Todas duram `@integer/motion_screen_ms` (300 ms). Os overrides são aplicados em dois caminhos: `overrideActivityTransition` no API 34 ou superior (declarado no `onCreate`) e `overridePendingTransition` (depreciado) abaixo do API 34.

### 2.4 Facetas e fundo
- **`CubistShardsView`** (`ui/motion/CubistShardsView.kt`): três quadriláteros com preenchimento `ochre_action`, `slate` e `terracotta`, contorno `ink` de `@dimen/border` (4 dp) e junção MITER (23-31). Cada faceta dura `motion_shard_ms` (420 ms), com atraso de `motion_shard_stagger_ms` (40 ms), num total de 500 ms (33-34 e 50). Em FORWARD, as facetas vão da direita para a esquerda; em BACK, da esquerda para a direita (83). A view é `INVISIBLE` fora da animação, não clicável, não focável e `IMPORTANT_FOR_ACCESSIBILITY_NO` (39-44). `play` retorna cedo se `!Motion.enabled` (47). `onDetachedFromWindow` cancela o animator (68-71). Presente como `@+id/shards` nos 6 layouts.
- **`CubistBackdropView`** (`ui/motion/CubistBackdropView.kt`): facetas estáticas por `app:facetVariant`. Variante 0 no menu, 1 em pessoas, 2 em despesa e histórico, 3 (else) em rateio e configurações. Não anima.

### 2.5 Micro-interações
- **Cascata da lista do rateio**: `layout_cascade` (atraso de 23% de 260 ms, cerca de 60 ms por item) com `row_slam_in` (translate X de -110% a 0, rotate de -3° a 0°, overshoot). É agendada em código só quando chega uma **nova instância** de `SplitState.Ready` e `Motion.enabled` (`ui/split/SplitActivity.kt:76-80`).
- **Sacudida de erro**: `Motion.shake` (`ui/motion/Motion.kt:22-24`) com `shake.xml` (translate 12 dp em 270 ms) e `three_knocks` (`cycleInterpolator`, 3 ciclos). Usada no nome (`RegisterPersonActivity.kt:78`) e na despesa (`AddExpenseActivity.kt:121`).
- **Faixa de feedback**: `showFeedback` (`ui/UiSupport.kt:41-48`) cai 24 dp (`feedback_drop`) em 160 ms, se `Motion.enabled`.
- **Botão que afunda**: é feito por **drawable**, não por animator. `bg_button_primary.xml`, no estado `state_pressed`, desloca a face 8 dp para dentro da sombra. O tema zera `android:stateListAnimator` (`themes.xml:32`).
- **Guarda de acessibilidade**: `Motion.enabled` (`Motion.kt:14-19`) usa `ValueAnimator.areAnimatorsEnabled()` no API 26 ou superior e, abaixo dele, `Settings.Global.ANIMATOR_DURATION_SCALE != 0`.

### 2.6 Guarda de toque e entrada protegida
- **`ClickGuard`** (`ui/ClickGuard.kt:9-20`) aceita um toque e recusa qualquer outro com `now - lastAccepted < windowMs` (`SystemClock.uptimeMillis`). Há uma instância por tela, compartilhada por todos os controles protegidos.
- **Diálogos**: `ConfirmDialog` (`ui/ConfirmDialog.kt:19,26-31`) e `DeletePersonDialog` (linha 19) têm guarda próprio. `ConfirmDialog.show` não abre um segundo diálogo se já houver um com a tag `confirm` (52-53).
- **`blockPaste`** (`ui/UiSupport.kt:31-38`) usa `ViewCompat.setOnReceiveContentListener` para MIME `text/*`, `image/*`, `video/*`, `audio/*` e `application/*`, e descarta `SOURCE_CLIPBOARD` e `SOURCE_DRAG_AND_DROP`. Está aplicado em `etName` (`RegisterPersonActivity.kt:39`), `etAmount` e `etDescription` (`AddExpenseActivity.kt:58-59`).
- A idempotência de despesa (`requestId`) é contrato deste SDD, mas vive em expenses e persistence (ver `documentation/persistence.md`).

## 3. Fluxos

**Abrir uma tela (feliz).** Um toque no botão do menu passa por `onSafeClick`, que aceita. `navigateForward` marca `awaitingReturn` e chama `startActivity`. A nova tela executa `onCreate` (`render`), `onStart` e `onPostCreate` (shards FORWARD), com o par de animações FORWARD.

**Toque duplo (erro do usuário).** O segundo toque, a menos de 600 ms, é recusado por `clickGuard.accept()` e só uma tela abre (IS-02). Depois da janela, o guarda libera (IS-03).

**Voltar.** Gesto, botão do sistema ou seta do cabeçalho chamam `navigateBack()` (`finish` com o par BACK). A tela de baixo, em `onResume`, vê `awaitingReturn` e toca os shards BACK. A seta passa pelo guarda (IS-12); o voltar do sistema não passa.

**Voltar da Home.** `awaitingReturn` é `false`, então nada anima (CA-43a).

**Recriação por rotação ou morte do processo.** `awaitingReturn` vem do `Bundle`. `onPostCreate` não toca FORWARD (há `savedInstanceState`), e `onResume` toca BACK se a tela tinha aberto outra (CA-43c).

**Troca de idioma.** `setApplicationLocales` gera a mudança de configuração, recebida em `onConfigurationChanged` (ou em `onStart` abaixo do API 33). Se a chave mudou, `render()` cancela os coletores antigos, infla de novo e reinscreve. Os `StateFlow` reemitem o estado atual. Eventos `SharedFlow` emitidos no intervalo se perdem (risco aceito). Shards e cascata não tocam.

**Mudança de configuração sem troca de idioma.** A chave é igual, então não há re-inflate (LC-13).

**Toque fora do teclado.** `ACTION_DOWN` fora do `EditText` focado esconde o teclado e chama `clearFocus` (o foco vai para `screenRoot`). O mesmo toque segue para o alvo, por exemplo uma checkbox (KB-03).

**Colar.** Conteúdo da área de transferência ou de arrastar e soltar é descartado e o campo não muda (IS-07). O chip do teclado chega como digitação e passa (risco aceito).

**Animação desligada.** Com escala de animadores 0, `play`, `shake`, a cascata e `showFeedback` não animam. As transições de janela dependem da escala de transição do sistema, não deste guarda.

## 4. Diagramas

### 4.1 Renderização e re-renderização (flowchart)
```mermaid
flowchart TD
  OC["onCreate"] --> T{"API 34 ou superior?"}
  T -- "sim" --> OV["overrideActivityTransition OPEN e CLOSE"]
  T -- "não" --> BK
  OV --> BK{"isRoot?"}
  BK -- "não" --> CB["onBackPressedDispatcher: navigateBack()"]
  BK -- "sim" --> R
  CB --> R["render()"]
  R --> R1["cancela screenJobs"]
  R1 --> R2["renderScreen(): inflate, listeners, observeWhileStarted"]
  R2 --> R3["bindBackButton + applySystemBarInsets"]
  R3 --> R4["renderedFor = configKey()"]
  CC["onConfigurationChanged ou onStart"] --> K{"configKey() diferente de renderedFor?"}
  K -- "sim" --> R
  K -- "não" --> N["nada: mesma view raiz"]
  PC["onPostCreate"] --> P{"savedInstanceState nulo?"}
  P -- "sim" --> SF["playShards(FORWARD)"]
  RS["onResume"] --> AR{"awaitingReturn?"}
  AR -- "sim" --> SB["awaitingReturn = false e playShards(BACK)"]
```

### 4.2 Toque: teclado e guarda (flowchart)
```mermaid
flowchart TD
  D["dispatchTouchEvent(ACTION_DOWN)"] --> F{"foco é EditText e toque fora dele?"}
  F -- "sim" --> H["hideSoftInputFromWindow + clearFocus"]
  F -- "não" --> S
  H --> S["super.dispatchTouchEvent: toque segue ao alvo"]
  S --> C{"alvo usa onSafeClick ou guarded?"}
  C -- "não" --> X["comportamento normal da view"]
  C -- "sim" --> G{"clickGuard.accept(): passou 600 ms do último aceito?"}
  G -- "sim" --> A["executa a ação"]
  G -- "não" --> I["ignora em silêncio"]
```

### 4.3 Ida e volta entre telas (sequenceDiagram)
```mermaid
sequenceDiagram
  participant U as Usuário
  participant M as MainActivity
  participant G as ClickGuard
  participant R as RegisterPersonActivity
  U->>M: toca Cadastro de Pessoas
  M->>G: accept()
  G-->>M: true
  M->>M: "navigateForward: awaitingReturn = true"
  M->>R: startActivity
  R->>R: "onCreate: render() e transições FORWARD e BACK"
  R->>R: "onPostCreate: playShards(FORWARD)"
  U->>R: voltar
  R->>R: "navigateBack(): finish com par BACK"
  M->>M: "onResume: awaitingReturn verdadeiro"
  M->>M: "playShards(BACK) e awaitingReturn = false"
```

### 4.4 Troca de idioma no lugar (sequenceDiagram)
```mermaid
sequenceDiagram
  participant U as Usuário
  participant S as SettingsActivity
  participant AC as AppCompatDelegate
  participant B as MotionActivity
  participant VM as ViewModel
  U->>S: escolhe English
  S->>AC: "setApplicationLocales(en)"
  AC-->>B: "onConfigurationChanged, ou onStart abaixo do API 33"
  B->>B: "configKey() diferente de renderedFor"
  B->>B: "render(): cancela coletores e chama renderScreen()"
  B->>VM: "observeWhileStarted: recoleta StateFlow"
  VM-->>B: estado atual
  B->>B: "renderedFor = nova chave, sem shards nem cascata"
```

## 5. Integrações
- **Todas as telas** (`ui/menu`, `ui/people`, `ui/expense`, `ui/split`, `ui/history`, `ui/settings`) estendem `MotionActivity` e implementam `renderScreen()`.
- **di**: `container` dá acesso ao `AppContainer` para as fábricas de ViewModel.
- **settings**: `SettingsActivity` lê `AppCompatDelegate.getApplicationLocales()` a cada render, e `MainActivity` aplica o pt-BR padrão via `MainViewModel.shouldApplyDefaultLanguage()` (preferência `languageDefaulted`).
- **split**: cascata condicionada à nova instância de `Ready`.
- **expenses / people / history**: `blockPaste`, `Motion.shake`, `ConfirmDialog` e `DeletePersonDialog` com guarda.
- **Design**: as cores das facetas vêm de `res/values/colors.xml` (`ochre_action`, `slate`, `terracotta`, `ink`) e a borda de `@dimen/border`.
- **AndroidManifest**: `configChanges="locale|layoutDirection"` nas 6 `<activity>` (linhas 18-46) e `AppLocalesMetadataHolderService` com `autoStoreLocales` (linhas 49-54).

## 6. Invariantes (constituição v5 verificada no código)
| Invariante | Evidência |
|---|---|
| Toda transição declara a direção e usa a animação correspondente | `navigateForward`/`navigateBack` com `TransitionSpec.of(...)`; overrides OPEN/CLOSE no API 34 ou superior |
| Animações desligadas quando a escala de animação do sistema é 0 | `Motion.enabled` em `play`, `shake`, cascata e `showFeedback`. **Parcial**: as transições de janela dependem da escala de transição do sistema, não do guarda (ver riscos) |
| Todo botão, seta e confirmação passa pelo guarda de toque (uma aceitação por `click_guard_ms`) | `onSafeClick` no menu e nas telas, `bindBackButton`, guardas dos dois diálogos. Exceção declarada: voltar do sistema |
| Campos de nome, valor e descrição não aceitam colar | `blockPaste` em `etName`, `etAmount` e `etDescription` |
| Dado digitado não se perde na troca de idioma; a troca redesenha no lugar, sem recriar a Activity | `configChanges` + `render()`; LC-02..LC-05 |
| Cores só de `colors.xml`; nenhum hex fora dele; sem canto arredondado; borda de 4 dp em `ink` | `CubistShardsView` e `CubistBackdropView` usam `ContextCompat.getColor(R.color.*)`; contorno `@dimen/border` |
| Activities não acessam banco, prefs ou rede diretamente | `MotionActivity` só expõe `container` para fábricas de ViewModel. `MainActivity` usa `MainViewModel(container.settings())`, recebendo o repositório no VM (card R2-1) |

## 7. Riscos técnicos
1. **A escala de transição é ignorada.** `Motion.enabled` olha só `ANIMATOR_DURATION_SCALE`. As animações `res/anim` de janela seguem a escala de transição do sistema. Card bill-split-v1 item 8.
2. **Caminho abaixo do API 34 sem teste.** `overridePendingTransition` não é exercitado: o Robolectric está fixado em `sdk=35` (`robolectric.properties`). Card bill-split-v1 item 9. Também não há teste abaixo do API 33 para o primeiro uso e a troca de idioma (card seamless-language item 1) nem para colar abaixo do API 31 (card input-safety item 2).
3. **Eventos perdidos.** Um `SharedFlow` sem replay emitido entre cancelar e reinscrever coletores, ou com a tela parada, se perde. Cards seamless-language item 4, bill-split-v1 item 5 e registered-people-list item 5.
4. **Shards FORWARD do primeiro uso cortados** pelo re-render do idioma padrão no API 33 ou superior (cosmético). Card seamless-language item 2.
5. **Cascata repetida ao voltar da Home.** `SplitActivity.onStart` chama `load()` e gera um novo `Ready`, então a cascata reanima. Isso contraria a regra de não animar no retorno da Home. Card share-breakdown item 1.
6. **Guarda compartilhado engole um segundo controle diferente** em menos de 600 ms (por exemplo, dois X de desfazer). O voltar do sistema fica fora do guarda. Card input-safety itens 3 e 4.
7. **Chip de área de transferência do teclado** chega como digitação e não é bloqueado (risco residual aceito). Card input-safety item 1.
8. **Diálogo aberto durante a troca de idioma pelo sistema** mantém o texto antigo, porque a mensagem já está resolvida em `arguments`. Cards split-history item 2 e registered-people-list item 1.
9. **Dropdown de sugestões pode abrir sozinho** após um re-render com foco no campo. Card seamless-language item 3.

## 8. Aderência ao estado atual
| Fonte | Diz | Código | Situação |
|---|---|---|---|
| SDD seamless-language §2/§3 e `modules/motion.md` | "as 5 Activities" com `configChanges` | 6 Activities (inclui `HistoryActivity`, do SDD split-history); LC-01 já testa as 6 | **texto desatualizado**; código e teste aderentes |
| SDD tap-outside-keyboard §3 | usa `currentFocus` | usa `window.decorView.findFocus()` (`MotionActivity.kt:108`) | divergência de implementação, mesmo efeito (KB-01..04 verdes no contrato) |
| SDD bill-split-v1 §3.6 | o botão afunda 8 dp via `StateListAnimator` | `stateListAnimator=@null` no tema; o afundamento é um deslocamento de 8 dp no `state_pressed` do drawable | **divergência de mecanismo**; o efeito visual descrito se mantém |
| SDD bill-split-v1 §3.6 | cascata com 60 ms entre itens | `layout_cascade` com `delay="23%"` de 260 ms (cerca de 60 ms). `@integer/motion_list_stagger_ms` (60) é declarado mas **não é usado** em lugar nenhum | aderente no efeito; recurso morto |
| `modules/motion.md` | "BACK: espelho exato" | BACK exit gira de 0 a +4° com anticipate; FORWARD enter gira de -4 a 0 com overshoot. CA-37 só confere quais recursos formam os pares | espelho de direção, não reversão literal; aceitável, mas a frase "exato" é imprecisa |
| SDD input-safety §2 | colar bloqueado em `etName` e `etAmount` | também em `etDescription` (SDD expense-description) | aderente (escopo ampliado por SDD posterior) |
| Constituição v5, decisão de troca de idioma | `configChanges` + `renderScreen()` no lugar | idêntico | aderente |
| `modules/motion.md` cabeçalho | base constitution v3 | constituição está na v5 | metadado antigo (só o topo foi atualizado neste rito) |

## 9. Testes que cobrem o módulo
| Arquivo (`app/src/test/java/br/com/trevisansystems/billsplit/`) | IDs |
|---|---|
| `ui/TransitionSpecTest.kt` | CA-37 |
| `ui/ScreensTest.kt` | CA-38, CA-39, CA-43 (e CA-28 de navegação do menu) |
| `ui/SeamlessLanguageTest.kt` | LC-01, LC-02, LC-03, LC-04, LC-05, LC-06, LC-07, LC-10, LC-11, LC-12, LC-13 (e RL-04) |
| `ui/TapOutsideKeyboardTest.kt` | KB-01, KB-02, KB-03, KB-04 |
| `ui/ClickGuardTest.kt` | IS-01 |
| `ui/InputSafetyScreensTest.kt` | IS-02, IS-03, IS-04, IS-05, IS-07, IS-12, IS-13, IS-15 |
| `data/IdempotencyTest.kt` | IS-08, IS-10 (parte de dados do SDD input-safety) |
| `ui/ViewModelsTest.kt` | IS-06, IS-09, IS-14 (trava de envio e chave `requestId` nos ViewModels) |

Sem teste automatizado: CA-40 (escala 0, verificação cognitiva), LC-08 (medição no aparelho), o caminho abaixo do API 34 e `CubistBackdropView`.

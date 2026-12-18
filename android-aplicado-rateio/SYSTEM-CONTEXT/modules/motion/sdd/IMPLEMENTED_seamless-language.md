# SDD — Troca de idioma sem recriar telas (sem quadro preto)

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 · **versao 3** (corrigido apos test-review e senior review)
> Categoria: **Correcao** · Nivel: **SDD-L2**
> Classificacao: escopo = base `MotionActivity` (modulo motion) + as 5 telas (menu, people, expenses, split, settings) + manifest; risco = medio (todas as telas mudam de ciclo de vida na troca de idioma; estado de formulario precisa sobreviver); reversivel; sem persistencia nem rede nova. Correcao em multiplos modulos -> L2.
> Aprovacoes: pre-aprovadas pelo desenvolvedor (entrevista de bootstrap). Relato do desenvolvedor: "ao trocar de idioma o app esta piscando preto, essa mudanca de logica de string precisa ser imperceptivel". Assinatura HMAC pendente, executada pelo desenvolvedor.
> SDDs relacionados: `modules/app/sdd/IMPLEMENTED_bill-split-v1.md` (CA-25, CA-32, CA-38..CA-46), `modules/expenses/sdd/IMPLEMENTED_amount-mask.md`.
> Correcao v2: test-review APROVADO COM AJUSTES (`.sea-runtime/runs/seamless-language/test-review.result.md`): LC-10 (spinner de idioma), LC-11 (tela parada), cascata definida em codigo, asserts negativos. Historico em `history/`.
> Correcao v3: senior SIM COM CONDICOES (`.sea-runtime/runs/seamless-language/senior-review.result.md`): abaixo do API 33 o AppCompat nao avisa a Activity quando o idioma muda durante onCreate; re-render passa a ser condicionado a mudanca de locales/layoutDirection, verificada tambem em onStart (LC-12, LC-13).
> altera-ui: sim (remove o quadro preto; nenhuma animacao ou token visual novo)

## 1. Contexto e delta
`AppCompatDelegate.setApplicationLocales` gera uma mudanca de configuracao `locale|layoutDirection`. Nenhuma Activity declara tratar essa mudanca, entao o Android destroi e recria cada tela da pilha. Medido no Pixel 6a (API 36): gravacao de tela durante a troca pt-BR -> en mostra 2 quadros com luminancia media 0 (~33 ms totalmente pretos) entre o idioma antigo e o novo. O mesmo acontece no primeiro uso, quando o menu aplica pt-BR por padrao.

## 2. Escopo
Dentro: as 5 Activities declaram `android:configChanges="locale|layoutDirection"` e, ao receber `onConfigurationChanged`, re-renderizam o conteudo no mesmo window (re-inflate com os recursos do novo idioma, re-liga listeners e coletores); o estado de tela vem dos ViewModels e reaparece igual; animacoes de entrada (shards, cascata da lista) nao sao reexecutadas na re-renderizacao.
Fora: outras mudancas de configuracao (rotacao, tema, fonte) continuam recriando a Activity como hoje; nenhuma transicao visual nova entre idiomas; foco/cursor do teclado podem ser perdidos na troca (o usuario esta na tela de Configuracoes).

## 3. Contrato tecnico
```kotlin
abstract class MotionActivity : AppCompatActivity() {
  protected abstract fun renderScreen()                       // setContentView + listeners + observeWhileStarted { ... }
  protected fun observeWhileStarted(block: suspend CoroutineScope.() -> Unit)  // job ligado a renderizacao atual
  // onCreate: renderScreen(); depois back button + insets
  // render(): cancela os jobs da renderizacao anterior, renderScreen(), back button + insets e guarda a chave locales|layoutDirection
  // onConfigurationChanged e onStart: render() so se a chave atual diferir da renderizada; nao toca shards
}
```
- Coletores sao `StateFlow` (estado atual reaparece ao recoletar); eventos (`SharedFlow` sem replay) nao sao repetidos.
- `SplitActivity` so agenda a cascata quando o `SplitState.Ready` e uma instancia nova (nao em re-render). A cascata sai do XML (`android:layoutAnimation`) e e definida em codigo so nesse momento; um Ready novo depois de um re-render (voltar a tela, `onStart` -> `load()`) volta a animar.
- `SettingsActivity` le o idioma selecionado de `AppCompatDelegate.getApplicationLocales()` a cada render e nao chama `setApplicationLocales` ao restaurar a selecao (sem ping-pong).
- Risco aceito: o cancelamento dos coletores da renderizacao anterior nao e observavel por teste sem fake de flow; a implementacao cancela os jobs explicitamente.
- Manifest: as 5 `<activity>` com `android:configChanges="locale|layoutDirection"`. Rotacao NAO entra (CA-25/CA-43/CA-46 seguem valendo).

## 4. Criterios de aceite
| ID | Trilha | Precondicao | Gatilho | Postcondicao observavel |
|---|---|---|---|---|
| LC-01 | ui | — | ler `ActivityInfo.configChanges` das 5 Activities | todas contem `CONFIG_LOCALE` e `CONFIG_LAYOUT_DIRECTION`; nenhuma contem `CONFIG_ORIENTATION` nem `CONFIG_SCREEN_SIZE` |
| LC-02 | ui | Configuracoes aberta em pt-BR | mudanca de configuracao para `en` | mesma instancia de Activity, nao destruida; textos em ingles ("Settings") e nenhum texto pt ("Configurações") visivel |
| LC-03 | ui | Lancar Despesas em pt-BR com valor "4,50", "Despesa Compartilhada" marcada e um erro ja exibido e assentado | mudanca para `en` | mesma instancia; campo mostra "4,50"; checkbox marcada; Spinner desabilitado; rotulo em ingles e nao em pt; o erro nao reaparece |
| LC-04 | ui | Ratear Conta pronta com Maria, Jose, Pedro (cascata agendada no primeiro Ready) | mudanca para `en`; depois parar e voltar a tela | mesma instancia; 3 linhas com os mesmos nomes e valores; total em ingles e nao em pt; a cascata nao e reagendada na troca; o Ready seguinte volta a agendar |
| LC-05 | ui | Cadastro de Pessoas em pt-BR com nome digitado "Ma" | mudanca para `en` | mesma instancia; campo segue "Ma"; botao em ingles |
| LC-06 | ui | menu em pt-BR | mudanca para `en` | mesma instancia; botoes em ingles; os 4 botoes seguem abrindo as telas (FORWARD) |
| LC-07 | ui | menu e uma tela nao-raiz, com shards ja parados | mudanca para `en` | os shards nao sao disparados pela re-renderizacao |
| LC-10 | ui | Configuracoes em pt-BR | usuario escolhe English (locales do app = en) e a configuracao muda | spinner mostra English (posicao 1) apos o re-render; os locales do app seguem "en" (sem voltar a pt) |
| LC-11 | ui | menu abriu Configuracoes e esta parado (STOPPED) | mudanca para `en` com o menu parado; depois volta ao menu | mesma instancia do menu; textos em ingles; os shards de volta tocam ao retornar |
| LC-12 | ui | menu renderizado em pt-BR | os recursos da Activity passam a `en` sem `onConfigurationChanged` (caminho do AppCompat abaixo do API 33) e a tela volta a STARTED | mesma instancia; textos em ingles |
| LC-13 | ui | qualquer tela renderizada | `onConfigurationChanged` com o mesmo locale e direcao | conteudo nao e re-inflado (mesma view raiz) |
| LC-08 | manual | Pixel 6a, Configuracoes | trocar pt-BR -> en -> pt-BR gravando a tela | nenhum quadro com luminancia media < 150 (fundo creme ~222) durante a troca |
| LC-09 | logica | (preservacao) suite atual | `./gradlew testDebugUnitTest` | 60 testes anteriores verdes; os demais LC verdes |

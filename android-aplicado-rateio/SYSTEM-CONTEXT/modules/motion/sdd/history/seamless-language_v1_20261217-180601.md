# SDD — Troca de idioma sem recriar telas (sem quadro preto)

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 · **versao 1**
> Categoria: **Correcao** · Nivel: **SDD-L2**
> Classificacao: escopo = base `MotionActivity` (modulo motion) + as 5 telas (menu, people, expenses, split, settings) + manifest; risco = medio (todas as telas mudam de ciclo de vida na troca de idioma; estado de formulario precisa sobreviver); reversivel; sem persistencia nem rede nova. Correcao em multiplos modulos -> L2.
> Aprovacoes: pre-aprovadas pelo desenvolvedor (entrevista de bootstrap). Relato do desenvolvedor: "ao trocar de idioma o app esta piscando preto, essa mudanca de logica de string precisa ser imperceptivel". Assinatura HMAC pendente, executada pelo desenvolvedor.
> SDDs relacionados: `modules/app/sdd/IMPLEMENTED_bill-split-v1.md` (CA-25, CA-32, CA-38..CA-46), `modules/expenses/sdd/IMPLEMENTED_amount-mask.md`.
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
  // onConfigurationChanged: cancela os jobs da renderizacao anterior, renderScreen() de novo, back button + insets; nao toca shards
}
```
- Coletores sao `StateFlow` (estado atual reaparece ao recoletar); eventos (`SharedFlow` sem replay) nao sao repetidos.
- `SplitActivity` so agenda a cascata da lista quando o `SplitState.Ready` e uma instancia nova (nao em re-render).
- Manifest: as 5 `<activity>` com `android:configChanges="locale|layoutDirection"`. Rotacao NAO entra (CA-25/CA-43/CA-46 seguem valendo).

## 4. Criterios de aceite
| ID | Trilha | Precondicao | Gatilho | Postcondicao observavel |
|---|---|---|---|---|
| LC-01 | ui | — | ler `ActivityInfo.configChanges` das 5 Activities | todas contem `CONFIG_LOCALE` e `CONFIG_LAYOUT_DIRECTION`; nenhuma contem `CONFIG_ORIENTATION` nem `CONFIG_SCREEN_SIZE` |
| LC-02 | ui | Configuracoes aberta em pt-BR | mudanca de configuracao para `en` | mesma instancia de Activity, nao destruida; textos em ingles ("Settings") e nenhum texto pt ("Configurações") visivel |
| LC-03 | ui | Lancar Despesas em pt-BR com valor "4,50" e "Despesa Compartilhada" marcada | mudanca para `en` | mesma instancia; campo mostra "4,50"; checkbox marcada; Spinner desabilitado; rotulo em ingles |
| LC-04 | ui | Ratear Conta pronta com Maria, Jose, Pedro | mudanca para `en` | mesma instancia; 3 linhas com os mesmos valores; rotulo do total em ingles; a cascata da lista nao e reagendada |
| LC-05 | ui | Cadastro de Pessoas em pt-BR com nome digitado "Ma" | mudanca para `en` | mesma instancia; campo segue "Ma"; botao em ingles |
| LC-06 | ui | menu em pt-BR | mudanca para `en` | mesma instancia; botoes em ingles; os 4 botoes seguem abrindo as telas (FORWARD) |
| LC-07 | ui | qualquer tela | mudanca para `en` | os shards de entrada/volta nao sao disparados pela re-renderizacao |
| LC-08 | manual | Pixel 6a, Configuracoes | trocar pt-BR -> en -> pt-BR gravando a tela | nenhum quadro com luminancia media < 150 (fundo creme ~222) durante a troca |
| LC-09 | logica | (preservacao) suite atual | `./gradlew testDebugUnitTest` | 60 testes anteriores verdes |

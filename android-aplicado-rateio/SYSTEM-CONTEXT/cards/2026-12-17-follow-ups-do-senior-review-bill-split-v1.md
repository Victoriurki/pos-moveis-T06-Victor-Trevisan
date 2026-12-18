# Cards — follow-ups do senior review do bill-split-v1

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 · origem: SDD `modules/app/sdd/bill-split-v1.md` v5, `.sea-runtime/runs/bill-split-v1/senior-review.result.md` e `security-analysis.md` · cada item pede SDD proprio antes de implementar · tokens: ~900

Itens que nao tornam a entrega incorreta hoje (card-worthy), em ordem sugerida:

1. **Erro de leitura vira zeros no rateio** — `PersonRepositoryImpl.participants`/`ExpenseRepositoryImpl.all` devolvem lista vazia em `SQLException`; o rateio mostraria todos devendo R$ 0,00. Proposta: leituras com `Outcome` e `SplitState.Error(STORAGE_FAILURE)`. Conflito SDD x constitution a resolver no SDD.
2. **Despesa compartilhada sem participantes some** — lancada com o rateio vazio, nao aparece em lugar nenhum. Proposta: aviso na tela de despesa ou bloquear compartilhada sem participantes.
3. **Spinner pre-seleciona a primeira pessoa** — despesa especifica pode cair em quem nao pediu. Proposta: item "Escolha quem paga" sem valor.
4. **`load()` sem cancelar o anterior** — `onStart` repetido pode buscar a cotacao duas vezes em paralelo.
5. **Eventos perdidos com a Activity parada** — `SharedFlow` sem replay; o feedback de sucesso some se a tela parar no meio.
6. **Cotacao: robustez** — teto de sanidade para `bid`; rotulo quando `create_date` vem vazia; sinalizar quando a cotacao exibida e de cache antigo.
7. **Moeda lida na main thread** — `GetCurrency` no construtor do ViewModel le SharedPreferences.
8. **Escala de transicao** — `Motion.enabled` olha so a escala de animadores; considerar `TRANSITION_ANIMATION_SCALE`.
9. **Caminho < API 34 sem teste** — `overridePendingTransition` nao e exercitado (Robolectric fixado no SDK 35).
10. **`AppContainer.io` publico e mutavel** — existe so para os testes; trocar por injecao no construtor.
11. **Seguranca: sem certificate pinning na AwesomeAPI** — risco baixo (dado publico, sem credencial).
12. **Fontes da marca** — os prototipos usam Archivo Black e Space Mono; o app usa `sans-serif-black` e `monospace` do sistema, porque embutir as fontes exige baixar os TTF (licenca OFL).

Rodada 2 do senior review (condicoes card-worthy do veredito SIM COM CONDICOES):

13. **R2-1** — `MainViewModel` recebe `SettingsRepository` direto (`AppContainer.settings()`); as demais telas seguem ViewModel -> caso de uso. Proposta: caso de uso `ApplyDefaultLanguageOnce`.
14. **R2-2** — dropdown pode piscar sugestoes antigas por um instante quando a busca passa a nao ter resultado.
15. **R2-3** — `markLanguageDefaulted` testa e marca numa unica chamada, numa interface de dominio de moeda; separar em repositorio de preferencias de idioma.

Revisao automatizada pos-senior (`.sea-runtime/runs/bill-split-v1/code-review.result.md`):

16. **CR-2** — unicidade e busca de nome sem diferenciar caixa so funcionam em ASCII ("Jose"/"JOSE" com acento).
17. **CR-3** — limitar a leitura do corpo HTTP da cotacao a poucos KB.
18. **CR-4** — mostrar a taxa usada ("US$ 1 = R$ 5,7361") junto da data da cotacao.
19. **CR-5** — contentDescription das linhas do rateio a partir de recurso com placeholders.

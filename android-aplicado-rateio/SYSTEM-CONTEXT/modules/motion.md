# Modulo motion (animacoes cubistas/brutalistas)
atualizado: 2026-12-18 · documentação: [../documentation/motion.md](../documentation/motion.md)
> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · atualizado em 2026-12-17 11:25 -0300 · base: constitution v3 · SDD `modules/app/sdd/bill-split-v1.md` v3 · tokens: ~5200
- `ui.motion.NavDirection` (FORWARD/BACK) e `TransitionSpec.of` -> par de `res/anim`
- FORWARD: nova tela entra da direita com -4 graus assentando; origem recua para a esquerda (25%, 0,94). BACK: espelho exato
- `CubistShardsView`: tres planos (ocre/slate/terracotta) cruzam a tela no sentido da navegacao ao entrar
- Botao afunda 8dp na sombra; lista entra em cascata; erro sacode o campo; tudo desligado com escala de animacao 0

## Troca de idioma sem recriacao (SDD `motion/sdd/IMPLEMENTED_seamless-language.md`)
- As 5 Activities declaram `configChanges="locale|layoutDirection"`; `MotionActivity.renderScreen()` (abstrato) e chamado no onCreate e de novo quando locales/direcao mudam (onConfigurationChanged ou onStart). Coletores via `observeWhileStarted`, cancelados a cada render. Shards e cascata nao reexecutam no re-render.
- Toque fora do campo em foco esconde o teclado e libera o foco para `screenRoot` (SDD `motion/sdd/IMPLEMENTED_tap-outside-keyboard.md`).
- Clique duplo: `ClickGuard` por tela (600 ms) em todos os botoes, setas e dialogos; colar bloqueado em nome e valor; despesas com chave de idempotencia `requestId` (schema v4) (SDD `motion/sdd/IMPLEMENTED_input-safety.md`).

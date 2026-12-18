# SDD — Nomes de recursos em inglês (cores e drawables)

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-18 · **versao 1**
> Categoria: **Refatoracao sem mudanca de comportamento** · Nivel: **SDD-L1**
> Classificacao: escopo = nomes de recursos (res/values/colors.xml, 4 drawables) e suas referencias; risco baixo (so nomes; cores identicas); reversivel -> L1.
> Aprovacoes: pre-aprovadas (bootstrap). Relato do desenvolvedor: "alguns nomes de cor ainda estao em portugues no xml, pedi para nao usar portugues, mas sim ingles". Invariante da constituicao: "Todo identificador de codigo (... chave de recurso) e em ingles". Assinatura HMAC pendente, pelo desenvolvedor.
> altera-ui: nao (mesmos valores hex)

## 1. Contexto e delta
Varredura de todos os nomes de recurso: so as 10 cores de `colors.xml` e 4 drawables de badge estao em portugues; ids, strings, dimens, integers, estilos, animacoes e identificadores Kotlin ja estao em ingles.

## 2. Escopo
Dentro: renomear e atualizar todas as referencias (layouts, drawables, tema, Kotlin, documentacao viva: `shared/design.md`, `constitution.md`, `modules/motion.md`).
Fora: SDDs `IMPLEMENTED_*` e arquivos em `history/` (registro historico, nao reescrito); textos ao usuario (seguem em portugues).

## 3. Contrato tecnico
| Antes | Depois |
|---|---|
| creme_fundo | cream_background |
| tinta | ink |
| ocre_acao | ochre_action |
| ocre_pressionado | ochre_pressed |
| ardosia | slate |
| terracota | terracotta |
| branco_campo | field_white |
| creme_desabilitado | cream_disabled |
| cinza_quente | warm_gray |
| transparente | transparent |
| bg_badge_ardosia / bg_badge_ocre_acao / bg_badge_terracota / bg_badge_tinta | bg_badge_slate / bg_badge_ochre_action / bg_badge_terracotta / bg_badge_ink |
Valores hex inalterados.

## 4. Criterios de aceite
| ID | Trilha | Gatilho | Postcondicao observavel |
|---|---|---|---|
| EN-01 | logica | ler os campos de `R.color` e `R.drawable` | os 10 nomes de cor e os 4 drawables em ingles existem; nenhum dos nomes em portugues existe |
| EN-02 | logica | ler os valores das cores novas | iguais aos hex anteriores (#EFE6D2, #111111, #E0A93B, #C8912A, #3D5A73, #A44A2A, #FFFFFF, #E2D8C2, #5C554C, #00000000) |
| EN-03 | logica | `./gradlew testDebugUnitTest lintDebug` | suite verde, lint sem erros |

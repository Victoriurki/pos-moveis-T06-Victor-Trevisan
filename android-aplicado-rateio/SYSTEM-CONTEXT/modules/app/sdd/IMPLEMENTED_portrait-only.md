# SDD — App só em retrato

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-18 · **versao 1**
> Categoria: **Correcao de comportamento (configuracao)** · Nivel: **SDD-L1**
> Classificacao: escopo = AndroidManifest (6 Activities); risco baixo; reversivel -> L1.
> Aprovacoes: pre-aprovadas (bootstrap). Pedido do desenvolvedor: "impede o app de entrar no modo paisagem" (contexto: o professor usa um Xiaomi). Assinatura HMAC pendente, pelo desenvolvedor.
> altera-ui: sim (sem modo paisagem)

## 1. Contexto e delta
As 6 Activities aceitam paisagem; os layouts foram desenhados para retrato (telas altas, alturas fixas), e em paisagem num celular de ~360dp de altura util o conteudo fica espremido.

## 2. Escopo
Dentro: `android:screenOrientation="portrait"` nas 6 Activities (menu, cadastro, despesas, rateio, historico, configuracoes).
Fora: layouts de paisagem; telas grandes — com targetSdk 36 o Android 16 ignora restricao de orientacao em telas com largura minima >= 600dp (tablets, dobraveis abertos); em celulares a trava vale.
Preservacao: o estado de tela continua sobrevivendo a recriacao (morte de processo, troca de tema), coberto pelos testes de recriacao existentes; a invariante de rotacao da constituicao passa a ler "recriacao".

## 3. Contrato tecnico
- Manifest: cada `<activity>` com `android:screenOrientation="portrait"`; `configChanges` (locale|layoutDirection) inalterado.

## 4. Criterios de aceite
| ID | Trilha | Gatilho | Postcondicao observavel |
|---|---|---|---|
| PO-01 | logica | ler `ActivityInfo.screenOrientation` das 6 Activities | todas `SCREEN_ORIENTATION_PORTRAIT` |
| PO-02 | manual | emulador de celular girado para paisagem | o app continua em retrato |
| PO-03 | logica | (preservacao) suite atual | verde |

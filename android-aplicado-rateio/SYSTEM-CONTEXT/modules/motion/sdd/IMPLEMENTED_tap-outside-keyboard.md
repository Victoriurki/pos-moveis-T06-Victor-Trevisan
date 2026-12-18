# SDD — Tocar fora do campo fecha o teclado

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 · **versao 1**
> Categoria: **Correcao** · Nivel: **SDD-L1**
> Classificacao: escopo = base `MotionActivity` (toque); risco baixo; sem dados/rede; reversivel -> L1.
> Aprovacoes: pre-aprovadas (bootstrap). Pedido do desenvolvedor: "ao clicar fora do teclado, ele seja dismissed". Assinatura HMAC pendente, pelo desenvolvedor.
> altera-ui: sim (comportamento de toque; sem visual novo)

## 1. Contexto e delta
Com um campo de texto em foco (nome, valor), tocar em qualquer area fora dele nao fecha o teclado; so o botao voltar do sistema fecha.

## 2. Escopo
Dentro: em todas as telas, um toque (ACTION_DOWN) fora do campo de texto em foco esconde o teclado e tira o foco do campo; o toque segue para o alvo normalmente (botao, checkbox, spinner continuam funcionando no mesmo toque).
Fora: arrastar/rolar fechando o teclado; o dropdown de sugestoes (janela propria) segue como esta.

## 3. Contrato tecnico
- `MotionActivity.dispatchTouchEvent`: em ACTION_DOWN, se `currentFocus` e um `EditText` e o ponto (raw) esta fora do retangulo visivel dele -> `hideSoftInputFromWindow` + `clearFocus()`; sempre chama `super`.
- A raiz `screenRoot` e `focusableInTouchMode`, para receber o foco liberado (sem devolver o foco ao primeiro campo).

## 4. Criterios de aceite
| ID | Trilha | Gatilho | Postcondicao observavel |
|---|---|---|---|
| KB-01 | ui | Lancar Despesas com `etAmount` em foco e teclado visivel; toque no titulo | teclado escondido; `etAmount` sem foco |
| KB-02 | ui | mesmo estado; toque dentro do `etAmount` | foco e teclado mantidos |
| KB-03 | ui | `etAmount` em foco; toque (down+up) na checkbox "Despesa Compartilhada" | teclado escondido e checkbox marcada no mesmo toque |
| KB-04 | ui | Cadastro com `etName` em foco; toque fora | teclado escondido; `etName` sem foco |
| KB-05 | logica | (preservacao) suite atual | verde |

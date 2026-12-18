---
id: mybad-2026-12-17-senior-rejected-bill-split-v1
data: 2026-12-17
branch: feat/rateio-de-contas
usuario: victo
regra_violada: "!implementar etapa 5 (senior review L2) — reprovacao registra mybad e retorna ao Dev"
descricao: >
  O senior review do SDD bill-split-v1 v4 reprovou (NAO) com tres achados que tornam a entrega
  incorreta num caminho real: (1) facetas de volta disparadas em todo onRestart, inclusive ao
  voltar do Home/multitarefa, contrariando a direcao explicita pedida pelo desenvolvedor e o
  invariante de direcao; (2) toque duplo em "Adicionar Despesa" grava a despesa duas vezes;
  (3) MainActivity acessa SharedPreferences diretamente, violando o invariante "Activities falam
  so com o ViewModel". QA e seguranca tinham aprovado; nenhum teste cobria esses caminhos.
impacto: "Rateio errado sem conserto pelo app (2); animacao de volta sem navegacao (1); violacao de invariante (3)"
enforcement: cognitive
---
Licao: o QA validou criterio a criterio, mas "direcao da navegacao" foi tratada como
"onRestart == volta" — proxy errado. Toda inferencia de intencao do usuario a partir de um
callback de ciclo de vida precisa de teste do caminho que NAO e navegacao (Home, bloqueio,
recriacao). Correcoes com teste de regressao no mesmo run; parecer em
`.sea-runtime/runs/bill-split-v1/senior-review.result.md`.

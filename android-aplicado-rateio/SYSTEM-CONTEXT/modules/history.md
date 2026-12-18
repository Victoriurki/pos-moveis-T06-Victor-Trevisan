# Modulo history
> atualizado: 2026-12-18 · documentação detalhada: [../documentation/history.md](../documentation/history.md)

- SDD: `history/sdd/IMPLEMENTED_split-history.md` (L3).
- `peopleToSplit` e `expenses` sao o rateio ATIVO; `splits` numera os rateios (um ativo, indice unico parcial); `splitPeople`/`splitExpenses` guardam a foto dos arquivados (pagador por `nameKey`); `auditLog` registra cada acao na mesma transacao dela.
- Fazer novo rateio (Ratear Conta, com confirmacao): arquiva e volta ao menu. Retomar (Historico, com confirmacao): arquiva o atual e restaura o escolhido. Desfazer despesa (Lancar Despesas): grava o log e apaga.
- Rateio vazio (sem pessoas e sem despesas) nunca vai para o historico: e descartado com o log ao sair dele; numeros exibidos sao a posicao entre os listados.
- Tela: `ui/history/HistoryActivity` + `HistoryViewModel` (estado unico `HistoryUi`; log amarrado ao id); dialogo generico `ui/ConfirmDialog`.

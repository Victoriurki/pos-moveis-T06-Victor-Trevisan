# Follow-ups — input-safety (2026-12-18)
1. Chip de area de transferencia do teclado (Gboard) chega como digitacao e nao e bloqueado (risco residual aceito).
2. Colar abaixo do API 31 sem teste dedicado (exige android-all 28 no Robolectric).
3. Voltar do sistema fora do guarda de clique.
4. Guarda compartilhado ignora, em silencio, um segundo controle diferente tocado em menos de 600 ms (ex.: dois X de desfazer seguidos).

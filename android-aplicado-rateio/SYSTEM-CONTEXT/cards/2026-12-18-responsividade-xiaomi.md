# Responsividade em Xiaomi (teste em 2026-12-18)

> **Resolvido** pelos SDDs `app/sdd/IMPLEMENTED_portrait-only.md` (item 4) e `app/sdd/IMPLEMENTED_xiaomi-display.md` (itens 1 e 2).

> Emulador API 30 com perfil de Redmi de entrada (720x1600, densidade 320, ~360dp de largura). Capturas em `.sea-runtime/runs/portrait-only/`.

1. **Modo escuro forcado do MIUI/HyperOS desfigura o app** (ALTO): com o tema escuro do sistema ligado e `force_dark`, creme vira marrom-escuro, ocre vira marrom, botoes brancos ficam cinza-escuro, a sombra preta some (10-menu-modo-escuro-forcado.png). Causa: o tema nao declara `android:forceDarkAllowed="false"`. Correcao de uma linha no `Theme.BillSplit`.
2. **Fonte do sistema em 150% corta textos** (MEDIO): cabecalho de altura fixa (72dp) corta a 2a linha de "LANCAR DESPESA" e "HISTORICO DE RATEIOS"; botoes, checkbox e linhas de 72dp ficam com o texto colado nas bordas (06/07/08). Correcao: trocar alturas fixas por `minHeight` + padding vertical, e `autoSizeTextType` ou `maxLines` com elipse no titulo do cabecalho.
3. Em 130% (fonte "grande" comum) tudo cabe, justo (01/02/05).
4. Paisagem escondia os botoes do menu (09) — resolvido pelo SDD portrait-only.

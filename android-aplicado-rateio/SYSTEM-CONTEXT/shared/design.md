# Shared — design (direcao B cubista / brutalista)

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 · decisao: constitution v2 · prototipo: canvas "Rateio — protótipos TrevisanSystems" (pranchetas "B · Cubista / Brutalista" e "Paleta · B") · tokens: ~700

## Paleta (`res/values/colors.xml`)
| Token | Hex | Uso | Contraste medido (WCAG) |
|---|---|---|---|
| `cream_background` | #EFE6D2 | fundo de todas as telas | ink sobre ele 15,2:1 |
| `ink` | #111111 | texto, bordas, sombras duras, bloco da seta | sobre branco 18,9:1 |
| `ochre_action` | #E0A93B | acao principal, destaque, campo de valor | ink sobre ele 8,9:1 |
| `ochre_pressed` | #C8912A | botao principal pressionado | — |
| `slate` | #3D5A73 | plano cubista, selo 02 | creme sobre ela 5,8:1 |
| `terracotta` | #A44A2A | plano cubista, selo 03 | creme sobre ela 4,7:1 |
| `field_white` | #FFFFFF | campos de texto, botoes secundarios | ink sobre ele 18,9:1 |
| `cream_disabled` | #E2D8C2 | controle desabilitado (Spinner) | cinza quente sobre ele 5,2:1 |
| `warm_gray` | #5C554C | texto secundario e desabilitado | sobre creme 5,9:1 |

## Regras
- Borda 4dp `ink` em todo controle tocavel; raio 0
- Sombra dura: deslocamento 8dp, sem desfoque (botoes); 10dp (cartao de tela)
- Botao principal: fundo `ochre_action`, texto `ink` caixa-alta, bloco de seta `ink` a direita; pressionado: afunda 8dp, sombra some, fundo `ochre_pressed`; desabilitado: borda tracejada `warm_gray`, fundo `cream_disabled`, sem seta
- Tipografia: Archivo Black (titulos/botoes, caixa-alta); Space Mono (texto e valores)
- Toque minimo 56–64dp
- Logo TrevisanSystems: tres poligonos facetados (ocre, slate, terracotta) com contorno `ink`

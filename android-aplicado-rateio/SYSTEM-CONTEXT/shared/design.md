# Shared — design (direcao B cubista / brutalista)

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 · decisao: constitution v2 · prototipo: canvas "Rateio — protótipos TrevisanSystems" (pranchetas "B · Cubista / Brutalista" e "Paleta · B") · tokens: ~700

## Paleta (`res/values/colors.xml`)
| Token | Hex | Uso | Contraste medido (WCAG) |
|---|---|---|---|
| `creme_fundo` | #EFE6D2 | fundo de todas as telas | tinta sobre ele 15,2:1 |
| `tinta` | #111111 | texto, bordas, sombras duras, bloco da seta | sobre branco 18,9:1 |
| `ocre_acao` | #E0A93B | acao principal, destaque, campo de valor | tinta sobre ele 8,9:1 |
| `ocre_pressionado` | #C8912A | botao principal pressionado | — |
| `ardosia` | #3D5A73 | plano cubista, selo 02 | creme sobre ela 5,8:1 |
| `terracota` | #A44A2A | plano cubista, selo 03 | creme sobre ela 4,7:1 |
| `branco_campo` | #FFFFFF | campos de texto, botoes secundarios | tinta sobre ele 18,9:1 |
| `creme_desabilitado` | #E2D8C2 | controle desabilitado (Spinner) | cinza quente sobre ele 5,2:1 |
| `cinza_quente` | #5C554C | texto secundario e desabilitado | sobre creme 5,9:1 |

## Regras
- Borda 4dp `tinta` em todo controle tocavel; raio 0
- Sombra dura: deslocamento 8dp, sem desfoque (botoes); 10dp (cartao de tela)
- Botao principal: fundo `ocre_acao`, texto `tinta` caixa-alta, bloco de seta `tinta` a direita; pressionado: afunda 8dp, sombra some, fundo `ocre_pressionado`; desabilitado: borda tracejada `cinza_quente`, fundo `creme_desabilitado`, sem seta
- Tipografia: Archivo Black (titulos/botoes, caixa-alta); Space Mono (texto e valores)
- Toque minimo 56–64dp
- Logo TrevisanSystems: tres poligonos facetados (ocre, ardosia, terracota) com contorno `tinta`

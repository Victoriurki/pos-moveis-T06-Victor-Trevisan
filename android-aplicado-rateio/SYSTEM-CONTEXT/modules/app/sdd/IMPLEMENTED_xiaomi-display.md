# SDD — Modo escuro forçado e fonte grande (responsividade em Xiaomi)

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-18 · **versao 1**
> Categoria: **Correcao sem impacto arquitetural** · Nivel: **SDD-L1**
> Classificacao: escopo = tema e layouts (todas as telas); sem logica, sem dados; reversivel -> L1.
> Aprovacoes: pre-aprovadas (bootstrap). Pedido do desenvolvedor: "Corrigir os dois" (modo escuro forcado e fonte grande), apos o teste de responsividade para o Xiaomi do professor (card `cards/2026-12-18-responsividade-xiaomi.md`). Assinatura HMAC pendente, pelo desenvolvedor.
> altera-ui: sim (mesmo visual em fonte normal; cresce com fonte grande; nao escurece)

## 1. Contexto e delta
Emulador com perfil Redmi (720x1600 @320): (a) com o tema escuro do sistema + force dark (padrao em muitos Xiaomi) o app e invertido: creme vira marrom-escuro, botoes brancos viram cinza; o tema nao declara `forceDarkAllowed=false`. (b) com fonte do sistema em 150%, controles de altura fixa cortam texto: cabecalho (72dp), botoes (72dp), campos (60dp), checkbox (72dp), radios (56dp).

## 2. Escopo
Dentro: `android:forceDarkAllowed=false` no tema das telas e num tema proprio dos dialogos; toda view com texto (e seus containers) passa de altura fixa para `wrap_content` + `minHeight` com o mesmo valor, e padding vertical para respiro; o selo da moeda acompanha a altura do campo de valor.
Fora: modo escuro proprio do app (paleta escura); fonte acima de 150% alem de crescer sem cortar.

## 3. Contrato tecnico
- `Theme.BillSplit`: `android:forceDarkAllowed=false` (API 29+, `tools:targetApi`); `android:dialogTheme`/`dialogTheme` = `Theme.BillSplit.Dialog` (pai AppCompat Light Dialog, sem force dark, janela transparente).
- Estilos: `BrutalButton` altura `wrap_content`, `minHeight` 72dp, paddingTop 12dp e paddingBottom 20dp (8dp da sombra dura + 12dp) — centro do texto igual ao anterior em fonte normal; `BrutalField` `wrap_content`, `minHeight` `field_height`, padding vertical 10dp.
- Layouts: cabecalhos das telas `wrap_content` + `minHeight` 72dp; CheckBox e campo de valor `wrap_content` + `minHeight` 72dp; selo da moeda `match_parent` da linha; radios de moeda `wrap_content` + `minHeight` 56dp. Icones (X, logo) seguem fixos.

## 4. Criterios de aceite
| ID | Trilha | Gatilho | Postcondicao observavel |
|---|---|---|---|
| XR-01 | logica | ler `android:forceDarkAllowed` do tema das telas e do tema dos dialogos | false nos dois |
| XR-02 | logica | inflar todos os layouts (`activity_*`, `dialog_*`, `item_*`) | nenhuma view com texto, nem nenhum de seus ancestrais, tem altura fixa em dp (so wrap_content, match_parent ou 0 com peso) |
| XR-03 | manual | emulador Redmi com fonte 150% | cabecalhos, botoes, checkbox e radios mostram o texto inteiro, sem corte |
| XR-04 | manual | emulador Redmi com tema escuro + force dark | o app mantem creme, branco, ocre e a sombra preta |
| XR-05 | manual | fonte normal | visual igual ao anterior |
| XR-06 | logica | (preservacao) suite atual | verde |

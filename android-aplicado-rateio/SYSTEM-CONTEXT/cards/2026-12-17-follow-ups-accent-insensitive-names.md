# Cards — follow-ups do SDD accent-insensitive-names

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 · origem: `.sea-runtime/runs/accent-insensitive-names/senior-review.result.md` · cada item exige SDD proprio · tokens: ~500

1. **Escritas nao latinas** (media) — remover todo `\p{Mn}` funde nomes diferentes em japones (kana com dakuten), hindi e tailandes; na migracao a fusao seria silenciosa. Proposta: remover marcas so de letras latinas (bloco Latin) ou usar ICU Transliterator.
2. **Nome so de marcas combinantes** (baixa) — passa na validacao com chave vazia e vira participante em branco. Proposta: validar `PersonName.key(name).isEmpty()` como EMPTY_NAME.
3. **Espacos Unicode raros** (baixa) — U+2009, U+202F, U+3000 nao colapsam; U+200B nao e removido.
4. **`name` legado nao normalizado na migracao** (baixa) — nomes antigos com espaco duplo seguem exibidos assim.
5. **Sem `onDowngrade`** (baixa) — instalar build v1 por cima quebra a abertura (cenario de desenvolvimento).
6. **`DEFAULT ''` em `nameKey`** (baixa) — INSERT futuro sem a chave grava `''` e colide no indice; considerar trigger ou checagem.
7. **payerId orfao na migracao** (baixa) — a subconsulta de reapontamento devolve NULL e o CHECK aborta o onUpgrade a cada abertura. Proposta: limitar o UPDATE a payerIds existentes ou COALESCE. Improvavel: a FK do v1 impede orfaos.

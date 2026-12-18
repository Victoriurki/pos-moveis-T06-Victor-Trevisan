# Modulo people (Q2)
atualizado: 2026-12-18 · documentação técnica: [../documentation/people.md](../documentation/people.md)
> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · atualizado em 2026-12-17 11:25 -0300 · base: constitution v3 · SDD `modules/app/sdd/bill-split-v1.md` v3 · tokens: ~5200
- `ui.people.RegisterPersonActivity` + `RegisterPersonViewModel`: AutoCompleteTextView (threshold 1) e botao Cadastrar
- Casos de uso: `RegisterPerson` (trim e espacos colapsados, vazio -> EMPTY_NAME, mesma pessoa ignorando acento/cedilha/caixa -> PERSON_ALREADY_REGISTERED), `SuggestNames` (contem, sem acento, ordem pela chave, max 10)
- Persistencia: `allPeople` (memoria de nomes, INSERT OR IGNORE) e `peopleToSplit` (participantes), em uma transacao

## Lista e exclusao (SDD `people/sdd/IMPLEMENTED_registered-people-list.md`)
- Cadastro mostra "Ver pessoas cadastradas (N)": lista do rateio ativo (`peopleToSplit`, desde o SDD split-history) por `nameKey`, cada linha com X que abre `DeletePersonDialog`. Excluir: despesas especificas da pessoa viram compartilhadas (total preservado) e ela sai de `peopleToSplit` e `allPeople` numa transacao.

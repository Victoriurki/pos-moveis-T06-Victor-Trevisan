# SDD — Listar e excluir pessoas na tela de cadastro

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-18 · **versao 2** (escopo ampliado: exclusao; ajustes do test-review rodadas 1 e 2)
> Categoria: **Feature nova dentro de modulo existente** · Nivel: **SDD-L2**
> Classificacao: escopo = modulos people, expenses (reatribuicao) e split (efeito no calculo); risco medio (exclusao altera dados persistidos e o rateio); reversivel por codigo, irreversivel por dado (apaga linhas) -> L2.
> Aprovacoes: pre-aprovadas (bootstrap). Pedidos do desenvolvedor: "de a opcao de listar as pessoas ja registradas na pagina cadastrar pessoa"; "nos devemos poder excluir uma pessoa da lista de rateio". Decisoes do desenvolvedor: listar **todas ja cadastradas** (todas estao no rateio); ao excluir, **"a pessoa e excluida e o total amount e redistribuido, o total amount nao muda"**; a pessoa excluida **"apaga de tudo"** (rateio e historico/sugestoes). Visual: componentes aprovados (BrutalButton.Secondary, bg_row, BrutalBadge); dialogo de confirmacao proprio (DialogFragment brutalista: painel quadrado com borda 4dp, BrutalButton), por condicao do senior review. Assinatura HMAC pendente, pelo desenvolvedor.
> Historico: `history/registered-people-list_v1_*.md`; test-review rodada 1 em `.sea-runtime/runs/registered-people-list/test-review.result.md`.
> Relacionados: `IMPLEMENTED_accent-insensitive-names.md`, `modules/motion/sdd/IMPLEMENTED_seamless-language.md`, card 3 de `cards/2026-12-17-follow-ups-seamless-language.md`.
> altera-ui: sim

## 1. Contexto e delta
A tela Cadastrar Pessoa nao mostra quem ja foi cadastrado e nao ha como tirar alguem do rateio.

## 2. Escopo
Dentro:
- Botao "Ver pessoas cadastradas (N)" / "Ocultar pessoas cadastradas"; lista de todos os nomes de `allPeople` ordenados por `nameKey`; estado vazio; atualiza apos cadastrar/excluir; aberto/fechado sobrevive a rotacao e troca de idioma.
- Cada linha tem botao de excluir; confirmacao "Excluir {nome}? As despesas que só essa pessoa pagou passam a ser divididas entre todos."; ao confirmar, numa transacao: despesas individuais pagas pela pessoa viram compartilhadas (`shared=1`, `payerId=NULL`), a pessoa sai de `peopleToSplit` e de `allPeople` (pela `nameKey`). O total da mesa nao muda.
- Dropdown de sugestoes nao reabre sozinho em re-render/reinscricao (so com lista nova).
Fora: editar nome, desfazer exclusao, exclusao em massa, excluir pela tela de despesas.
Borda: excluir a ultima pessoa com despesas e permitido; Ratear Conta mostra o estado vazio (sem participantes) e as despesas voltam a ser divididas quando alguem for cadastrado.

## 3. Contrato tecnico
```kotlin
interface PersonRepository {
  suspend fun registeredNames(): List<String>              // allPeople ORDER BY nameKey
  suspend fun delete(name: String): Outcome<Unit>          // por PersonName.key; ausente -> Success (idempotente); SQLException -> STORAGE_FAILURE
}
class ListRegisteredNames(repo, dispatcher) { suspend operator fun invoke(): List<String> }
class DeletePerson(repo, dispatcher) { suspend operator fun invoke(name: String): Outcome<Unit> }
class RegisterPersonViewModel(..., listRegisteredNames, deletePerson) {
  val registered: StateFlow<List<String>>   // init, apos cadastro com sucesso e apos exclusao
  val listOpen: StateFlow<Boolean>          // SavedStateHandle
  fun toggleList(); fun delete(name: String) // evento RegisterEvent.Deleted(name) ou Error
}
```
- `PersonDao.delete(name)` (transacao): `UPDATE expenses SET shared=1, payerId=NULL WHERE payerId IN (SELECT _id FROM peopleToSplit WHERE nameKey=?)`; `DELETE FROM peopleToSplit WHERE nameKey=?`; `DELETE FROM allPeople WHERE nameKey=?`.
- Tela: `btnShowRegistered`, `tvRegisteredEmpty`, `llRegistered` com `item_registered_person` (`tvName`, `btnDelete` com contentDescription "Excluir {nome}"); `DeletePersonDialog` (DialogFragment, sobrevive a rotacao, resposta por fragment result; um por vez) com Excluir/Cancelar; VM ignora exclusao em voo; feedback "{nome} saiu do rateio.".
- Dropdown: a Activity guarda em campo (sobrevive a re-render e reinscricao) a ultima lista de sugestoes mostrada; `showDropDown()` so quando a lista recebida tiver outro valor (o StateFlow ja descarta valores iguais; a reinscricao reentrega o ultimo).

## 4. Criterios de aceite
| ID | Trilha | Precondicao | Gatilho | Postcondicao observavel |
|---|---|---|---|---|
| RP-01 | logica | `allPeople` = Bruna, Ágata, alice | `ListRegisteredNames()` | ["Ágata", "alice", "Bruna"] |
| RP-02 | logica | banco vazio | `ListRegisteredNames()` | [] |
| RP-03 | logica | VM com Maria | init; `toggleList()` x2 | `registered` = ["Maria"]; `listOpen` false -> true -> false |
| RP-04 | logica | VM com lista aberta | cadastrar "Pedro" | `registered` = ["Maria", "Pedro"] |
| RP-05 | logica | `listOpen` = true | VM recriado com o mesmo SavedStateHandle | `listOpen` = true |
| RP-06 | ui | Maria e Pedro, pt-BR | abrir a tela | botao `register_list_show`(2); lista e vazio ocultos |
| RP-07 | ui | Bruna, Ágata, alice | tocar no botao; tocar de novo | linhas Ágata, alice, Bruna; vazio oculto; botao `register_list_hide`; depois lista oculta |
| RP-08 | ui | banco vazio | tocar no botao | `register_list_empty` visivel; contador (0) |
| RP-09 | ui | lista aberta com Maria, Pedro | cadastrar "Ana" pela tela | linhas Ana, Maria, Pedro; lista segue aberta; fechada mostra (3) |
| RP-10 | ui | lista aberta | troca para `en` | mesma instancia; lista aberta; textos em ingles |
| RP-11 | ui | popup de sugestoes aberto para "Ma" | troca para `en`; foco no novo campo; stop/start (reinscricao) | popup nao reabre; digitar "Mar" (lista nova) reabre |
| RP-12 | ui | lista aberta | rotacao (recriacao) | lista aberta com as mesmas linhas; botao `register_list_hide` |
| RP-13 | logica | Maria, Jose, Pedro; despesas: individual 30,00 paga por Maria, compartilhada 15,00, individual 10,00 paga por Jose | `DeletePerson("maria")` | Success; participantes Jose, Pedro; `allPeople` sem Maria; a de 30,00 vira compartilhada sem pagador; a de Jose fica intacta; total 55,00; rateio Jose 32,50 / Pedro 22,50 |
| RP-14 | logica | Maria cadastrada e excluida | `SuggestNames("ma")`; `RegisterPerson("Maria")` | sugestoes vazias; cadastro aceito de novo |
| RP-15 | logica | VM com Maria, Pedro | `delete("Maria")` | evento Deleted("Maria"); `registered` = ["Pedro"] |
| RP-16 | ui | lista aberta com Maria, Pedro | tocar no excluir de Maria; Cancelar | dialogo com o nome e o aviso de redistribuicao; Cancelar fecha o dialogo e nao muda tela nem banco; botao com contentDescription "Excluir Maria" |
| RP-17 | ui | mesma | tocar no excluir de Maria; Excluir | linha some; feedback "Maria saiu do rateio."; fechada mostra (1) |
| RP-19 | logica | Maria cadastrada | `DeletePerson("Ninguem")` | Success; nada muda |
| RP-20 | logica | Maria cadastrada; tabela de despesas indisponivel | `DeletePerson("Maria")` | Failure STORAGE_FAILURE; Maria segue nas duas tabelas (rollback) |
| RP-21 | logica | so Maria, com despesa individual 30,00 | `DeletePerson("Maria")`; depois cadastrar Pedro | rateio vazio sem erro; a despesa fica (compartilhada); com Pedro, ele paga 30,00 |
| RP-22 | ui | confirmacao aberta para Maria | rotacao | a confirmacao reaparece com o nome; Excluir funciona |
| RP-23 | ui | lista aberta | toque duplo no excluir | uma unica confirmacao |
| RP-18 | logica | (preservacao) suite atual | `./gradlew testDebugUnitTest` | 78 testes anteriores verdes |

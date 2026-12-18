# SDD — Listar as pessoas já cadastradas na tela de cadastro

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-18 · **versao 1**
> Categoria: **Feature nova dentro de modulo existente** · Nivel: **SDD-L2**
> Classificacao: escopo = modulo people (DAO, repositorio, caso de uso, ViewModel, tela); risco baixo-medio (leitura do banco fora da main thread; estado na rotacao/troca de idioma); sem escrita nova, sem rede; reversivel -> L2 pela regra "feature nova".
> Aprovacoes: pre-aprovadas (bootstrap). Pedido do desenvolvedor: "de a opcao de listar as pessoas ja registradas na pagina cadastrar pessoa"; decisao: **todas ja cadastradas** (tabela `allPeople`); o desenvolvedor confirmou que todas as cadastradas estao no rateio (cadastro grava nas duas tabelas e nao ha remocao), entao nao ha marcador "no rateio". Visual: componentes ja aprovados (BrutalButton.Secondary, bg_row), sem token novo. Assinatura HMAC pendente, pelo desenvolvedor.
> Relacionados: `modules/people/sdd/IMPLEMENTED_accent-insensitive-names.md` (ordem por `nameKey`), `modules/motion/sdd/IMPLEMENTED_seamless-language.md` (re-render) e card 3 de `cards/2026-12-17-follow-ups-seamless-language.md` (dropdown abrindo sozinho no re-render).
> altera-ui: sim

## 1. Contexto e delta
A tela Cadastrar Pessoa so mostra o campo com sugestoes ao digitar; nao ha como ver quem ja foi cadastrado.

## 2. Escopo
Dentro: botao "Ver pessoas cadastradas (N)" / "Ocultar pessoas cadastradas" abaixo de Cadastrar; ao abrir, lista somente leitura de todos os nomes de `allPeople`, ordenados pela chave normalizada; estado vazio; a lista e o contador se atualizam apos um cadastro; aberto/fechado sobrevive a rotacao e troca de idioma. Correcao junto: o dropdown de sugestoes nao reabre sozinho num re-render (so quando a lista de sugestoes muda).
Fora: excluir/editar pessoas, tocar num nome para preencher, busca dentro da lista, paginacao (lista simples; volume de um rateio).

## 3. Contrato tecnico
```kotlin
interface PersonRepository { suspend fun registeredNames(): List<String> }   // allPeople ORDER BY nameKey
class ListRegisteredNames(repo: PersonRepository, dispatcher: CoroutineDispatcher) { suspend operator fun invoke(): List<String> }
class RegisterPersonViewModel(..., listRegisteredNames: ListRegisteredNames) {
  val registered: StateFlow<List<String>>          // carregado no init e apos cada cadastro com sucesso
  val listOpen: StateFlow<Boolean>                 // SavedStateHandle, padrao false
  fun toggleList()
}
```
- Tela: `btnShowRegistered` (BrutalButton.Secondary) com `register_list_show` "Ver pessoas cadastradas (%1$d)" / `register_list_hide` "Ocultar pessoas cadastradas"; `llRegistered` (LinearLayout dentro do ScrollView) com uma linha `item_registered_person` (bg_row, nome em caixa alta) por pessoa; `tvRegisteredEmpty` "Ninguém cadastrado ainda." quando aberta e vazia.
- Dropdown: o coletor de sugestoes so chama `showDropDown()` quando a lista recebida e diferente (identidade) da ultima mostrada.

## 4. Criterios de aceite
| ID | Trilha | Precondicao | Gatilho | Postcondicao observavel |
|---|---|---|---|---|
| RP-01 | logica | `allPeople` = Bruna, Ágata, alice (sem passar por peopleToSplit) | `ListRegisteredNames()` | ["Ágata", "alice", "Bruna"] |
| RP-02 | logica | banco vazio | `ListRegisteredNames()` | [] |
| RP-03 | logica | VM com Maria cadastrada | init; `toggleList()` x2 | `registered` = ["Maria"]; `listOpen` false -> true -> false |
| RP-04 | logica | VM com lista aberta | cadastrar "Pedro" com sucesso | `registered` = ["Maria", "Pedro"] |
| RP-05 | logica | `listOpen` = true | VM recriado com o mesmo SavedStateHandle | `listOpen` = true |
| RP-06 | ui | Maria e Pedro cadastrados, pt-BR | abrir a tela | botao "Ver pessoas cadastradas (2)"; lista oculta |
| RP-07 | ui | mesma tela | tocar no botao | linhas "Maria" e "Pedro" visiveis na ordem; botao "Ocultar pessoas cadastradas"; tocar de novo oculta |
| RP-08 | ui | banco vazio | tocar no botao | "Ninguém cadastrado ainda." visivel; contador (0) |
| RP-09 | ui | lista aberta | cadastrar "Ana" pela tela | linha "Ana" aparece em ordem (Ana, Maria, Pedro); a lista segue aberta; ao fechar, o botao mostra (3) |
| RP-10 | ui | lista aberta com 2 nomes | troca para `en` (re-render) | mesma instancia; lista aberta com os 2 nomes; textos em ingles |
| RP-11 | ui | sugestoes ja mostradas para "Ma" com foco no campo | troca para `en` (re-render) | o dropdown nao e reaberto pelo re-render |
| RP-12 | logica | (preservacao) suite atual | `./gradlew testDebugUnitTest` | 78 testes anteriores verdes |

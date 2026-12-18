---
projeto: bill-split-utfpr
versao: 5
criado-em: 2026-12-17
criado-por: victo
branch: feat/rateio-de-contas
gerado-em: 2026-12-17 09:17:11 -0300
autorizacao: Entrevista de bootstrap respondida pelo desenvolvedor em 2026-12-17 (Kotlin; Clean leve + MVVM; SQLiteOpenHelper puro; todos os gates pre-aprovados, exceto a direcao visual, que fica para escolha do desenvolvedor entre prototipos minimalista e criativo com a marca TrevisanSystems)
atualizacao-v3: pedidos do desenvolvedor (victo, 2026-12-17) via SDD bill-split-v1 v3 - identificadores de codigo, pacotes, tabelas e colunas em ingles; textos ao usuario em pt-BR (padrao) e ingles com seletor de idioma; moeda BRL ou USD com conversao pela cotacao online do dia (AwesomeAPI) - a rede sai de fora-do-escopo; SharedPreferences entra na stack; animacoes cubistas/brutalistas sensiveis a direcao. Invariantes de nomes de tabela e de "sem rede" substituidos (registro em decisoes-arquiteturais).
atualizacao-v5: revisao obrigatoria apos os SDDs implementados ate 2026-12-18 (victo pediu "atualize o project.md e a constitution") - consolida: varios rateios com historico auditavel, novo rateio e retomada (split-history); desfazer despesa; a lista "pessoas cadastradas" mostra o rateio ativo; protecoes de entrada e idempotencia (input-safety); descricao da despesa (expense-description); composicao do valor por pessoa (share-breakdown); troca de idioma sem recriar telas (seamless-language); nomes de recursos em ingles (english-resource-names). Schema v5. Fronteiras e invariantes atualizados; nenhuma decisao anterior revertida sem registro.
atualizacao-v4: decisoes do desenvolvedor (victo, 2026-12-18) via SDD registered-people-list v2 - `allPeople` tambem alimenta a lista "pessoas cadastradas"; excluir uma pessoa apaga de `peopleToSplit` e de `allPeople` e transforma as despesas especificas dela em compartilhadas (total da mesa preservado). Dialogos seguem o visual brutalista (sem canto arredondado).
atualizacao-v2: escolha do desenvolvedor no canvas de prototipos (victo, 2026-12-17) - direcao visual B cubista/brutalista com ajustes (botoes mais clicaveis, paleta escrita); fecha o unico gate nao pre-aprovado do bootstrap. Novo invariante de tokens visuais; nenhum invariante anterior muda.
revisao-obrigatoria-apos:
  sdds-implementados: 5
ultima-revisao: 2026-12-18 (v5, apos 12 SDDs implementados)
tokens: ~4200
---

## objetivo
App Android nativo para dividir a conta de uma refeicao coletiva (BRL ou USD,
com cotacao do dia): despesas compartilhadas sao rateadas entre todos e
despesas especificas sao pagas so por quem consumiu. Entrega da Avaliacao de Android
Aplicado (Ciclo de Vida, SQLite e Listas) da pos UTFPR, seguindo o padrao de arquitetura do autor.

## invariantes
- Dinheiro e sempre `Long` em centavos no dominio e no banco; `Double`/`Float` nunca representam valor monetario
- A soma dos valores rateados exibidos e exatamente igual a soma das despesas lancadas (centavo de sobra de divisao inexata e distribuido, nunca perdido nem criado)
- Despesa compartilhada e dividida entre todas as pessoas de `peopleToSplit`; despesa especifica e cobrada integralmente e somente de quem a consumiu, ate essa pessoa ser excluida: ai ela vira compartilhada e o total da mesa nao muda
- O detalhamento do valor de cada pessoa (partes, despesas proprias, conversao, ajuste de centavos) soma exatamente o valor exibido para ela; o centavo de sobra vem do total compartilhado, nunca despesa a despesa
- Todo identificador de codigo (pacote, classe, funcao, variavel, tabela, coluna, chave de recurso) e em ingles; portugues so aparece em textos ao usuario e na documentacao
- As tabelas do enunciado sao `allPeople`, `peopleToSplit` e `expenses` (traducao de todasAsPessoas, pessoaParaRatear, Despesas); `peopleToSplit` e `expenses` sao sempre o rateio ATIVO
- O historico vive em `splits` (exatamente um ativo), `splitPeople`/`splitExpenses` (foto dos rateios arquivados, pagador por `nameKey`) e `auditLog`; o banco novo e criado pelo mesmo caminho das migracoes (v1 a v5), com schema identico ao migrado
- `allPeople` alimenta as sugestoes do AutoCompleteTextView (inclusive entre rateios); a lista "pessoas cadastradas" mostra o rateio ativo (`peopleToSplit`); excluir uma pessoa remove das duas tabelas numa unica transacao
- Toda acao que muda o rateio (pessoa entrou/saiu, despesa lancada/desfeita, rateio iniciado/arquivado/retomado) grava sua linha em `auditLog` na mesma transacao; se o log falha, a acao nao acontece
- Um rateio sem pessoas e sem despesas nunca vai para o historico: ao sair dele, e descartado junto com o seu log (decisao do desenvolvedor, SDD split-history v3); fora esse caso, arquivar e retomar nunca perdem pessoa, despesa nem linha de log
- Nomes de pessoa sao comparados por `nameKey` (sem acento, cedilha, caixa e espacos extras); o nome exibido mantem a grafia digitada
- Cada envio de despesa leva uma chave de idempotencia (`requestId`); repetir a mesma chave nunca grava duas vezes, e a chave muda sempre que o conteudo do formulario muda
- Todo botao, seta e confirmacao passa pelo guarda de toque da tela (um toque aceito por janela de `click_guard_ms`); campos de nome, valor e descricao nao aceitam colar
- A descricao da despesa e opcional, normalizada e tem no maximo 140 unidades UTF-16 (limite do Pix)
- Toda despesa guarda a moeda em que foi lancada; conversao cambial acontece so na exibicao, despesa a despesa, antes do rateio
- Toda string ao usuario existe em `values/strings.xml` (pt-BR, padrao) e em `values-en/strings.xml`, com o mesmo conjunto de chaves
- A unica chamada de rede do app e a cotacao USD-BRL; ela roda fora da main thread, nao envia nenhum dado do usuario e sua falha nunca derruba o app
- Toda transicao de tela declara a direcao (ida ou volta) e usa a animacao correspondente; animacoes sao desligadas quando a escala de animacao do sistema e 0
- A regra de dependencia da Clean Architecture nunca e invertida (ui -> domain <- data); o pacote `domain` e Kotlin puro, sem nenhum import `android.*`
- Activities nao acessam `SQLiteDatabase`, `SharedPreferences`, rede, DAOs nem repositorios diretamente; falam so com o seu ViewModel
- Repositorios e casos de uso sao instanciados exclusivamente pelo `AppContainer` (DI manual); instanciacao em Activity e proibida
- Toda operacao de repositorio que pode falhar retorna `Outcome<T>` (sucesso ou falha tipada); excecao de SQLite ou de rede nao escapa da camada `data`
- Acesso ao banco e a rede nunca roda na main thread
- O app roda so em retrato em celulares (SDD portrait-only); dado digitado em tela nao se perde em recriacao (morte de processo, troca de tema) nem na troca de idioma (estado vive no ViewModel/SavedStateHandle); a troca de idioma redesenha a tela no lugar, sem recriar a Activity
- Toda string visivel ao usuario vem de `res/values/strings.xml`; cores e dimensoes vem de recursos do tema; literal em layout ou codigo de UI e proibido
- Cores da UI vem exclusivamente dos tokens de `shared/design.md` em `res/values/colors.xml`; nenhum hex fora desse arquivo; nenhum canto arredondado (dialogos inclusive) e todo controle tocavel tem borda de 4dp em `ink`
- O app nunca e escurecido pelo sistema (`forceDarkAllowed=false` nas telas e nos dialogos) e nenhuma view com texto tem altura fixa: controles usam altura minima e crescem com a fonte do sistema (SDD xiaomi-display)
- Componentes visuais do enunciado sao obrigatorios: EditText/AutoCompleteTextView no cadastro, CheckBox e Spinner no lancamento, lista (RecyclerView) no rateio
- Acao destrutiva (excluir pessoa, desfazer despesa, novo rateio, retomar) so acontece depois de confirmacao num dialogo brutalista que explica o efeito

## stack-aprovada
linguagens:
  - Kotlin 2.x (JVM 17)
frameworks:
  - Android SDK (compileSdk 36, targetSdk 36, minSdk 24)
  - Android Views + XML + ViewBinding
  - AndroidX Lifecycle (ViewModel, SavedStateHandle, viewModelScope, StateFlow)
  - Kotlin Coroutines
  - Material Components for Android
  - AndroidX RecyclerView
testes:
  - JUnit 4 (dominio, JVM puro)
  - Robolectric (DAOs/SQLite e ViewModels sobre banco real em memoria)
  - kotlinx-coroutines-test
bancos:
  - SQLite via `SQLiteOpenHelper` (sem Room, sem ORM)
  - SharedPreferences (somente preferencia de moeda, marca de idioma padrao aplicado e cache da cotacao)
build:
  - Gradle (wrapper) + Android Gradle Plugin, version catalog em `gradle/libs.versions.toml`
servicos-externos:
  - AwesomeAPI de cotacao (`economia.awesomeapi.com.br`, USD-BRL), via HttpURLConnection + org.json da plataforma
test-command: ./gradlew testDebugUnitTest

## modulos-protegidos
[]

## fronteiras
dentro-do-escopo:
  - Menu principal com as tres opcoes do enunciado (Cadastrar Pessoas, Lancar Despesas, Ratear Conta), mais Historico de rateios e Configuracoes
  - Cadastro de pessoa com AutoCompleteTextView sugerindo nomes de `allPeople` e persistencia em `allPeople` e `peopleToSplit`; lista das pessoas do rateio e exclusao confirmada
  - Lancamento de despesa (valor, descricao opcional, Despesa Compartilhada, Quem Paga) persistido em `expenses`; lista das despesas do rateio com desfazer
  - Calculo e exibicao em lista do valor devido por pessoa, com a composicao de cada valor
  - Varios rateios: fazer novo rateio, historico com log de acoes e retomada
  - Persistencia local em SQLite (funciona offline)
  - Selecao de idioma (pt-BR padrao, ingles) e de moeda (BRL, USD)
  - Conversao de valores pela cotacao USD-BRL do dia, com cache para uso offline
  - Animacoes de transicao e interacao na linguagem cubista/brutalista
fora-do-escopo:
  - Backend proprio, sincronizacao, login ou qualquer rede alem da cotacao USD-BRL
  - Outras moedas e idiomas; cotacao historica por data de lancamento
  - Gorjeta/taxa de servico, divisao por porcentagem ou por peso
  - Dois rateios ativos ao mesmo tempo (ha so um ativo; os outros ficam no historico)
  - Editar pessoa ou despesa ja lancada (existem exclusao de pessoa e desfazer despesa); apagar rateio do historico
  - Pagamento, Pix ou integracao financeira
  - Jetpack Compose (o enunciado avalia componentes de View)

## decisoes-arquiteturais
- decisao: Identificadores em ingles, inclusive as tabelas (`allPeople`, `peopleToSplit`, `expenses`); pacote `br.com.trevisansystems.billsplit`
  motivo: pedido do desenvolvedor (2026-12-17), que escolheu traduzir tambem os nomes de tabela do enunciado
  substitui: invariante v1 "tabelas se chamam exatamente todasAsPessoas, pessoaParaRatear e Despesas"
  data: 2026-12-17

- decisao: Moeda BRL/USD com conversao pela cotacao online do dia (AwesomeAPI USD-BRL, campo `bid`), cache em SharedPreferences e fallback para a ultima cotacao conhecida
  motivo: pedido do desenvolvedor (2026-12-17); AwesomeAPI e gratuita, sem chave e traz a cotacao do dia (a Frankfurter so tem a referencia do BCE do dia anterior)
  substitui: fronteira v1 "fora-do-escopo: qualquer servico de rede"
  data: 2026-12-17

- decisao: Idioma por app via `AppCompatDelegate.setApplicationLocales` (pt-BR padrao, en)
  motivo: API oficial de idioma por app, persiste sozinha e funciona do minSdk 24 ao 36
  data: 2026-12-17

- decisao: Animacoes com `res/anim` e animators da plataforma; transicao de tela parametrizada por `NavDirection` (FORWARD/BACK)
  motivo: pedido do desenvolvedor de animacoes cubistas/brutalistas que respeitem ida e volta; sem bibliotecas novas
  data: 2026-12-17

- decisao: Kotlin com Android Views/XML e ViewBinding, nao Jetpack Compose
  motivo: o enunciado exige EditText, AutoCompleteTextView, CheckBox, Spinner e lista; Views sao o objeto de avaliacao da disciplina
  data: 2026-12-17

- decisao: Clean Architecture leve (ui / domain / data) com MVVM e DI manual por `AppContainer` na `Application`
  motivo: espelha o padrao de arquitetura do autor (Presentation -> Domain <- Data, repositorio, caso de uso, resultado tipado, DI centralizada) sem o peso de Hilt para um app de 4 telas
  data: 2026-12-17

- decisao: SQLiteOpenHelper puro com SQL explicito, sem Room
  motivo: a avaliacao cobra SQLite; SQL, ContentValues e Cursor ficam visiveis e auditaveis. Nomes de tabela traduzidos na v3 (ver decisao de identificadores em ingles)
  data: 2026-12-17

- decisao: Dinheiro em centavos (`Long`) e rateio com distribuicao deterministica do resto (primeiros participantes por ordem de cadastro recebem 1 centavo a mais)
  motivo: evita erro de ponto flutuante e garante o invariante de soma exata (ex.: R$ 10,00 / 3 = 3,34 + 3,33 + 3,33)
  data: 2026-12-17

- decisao: Navegacao por Activities com Intent explicito (MainActivity como menu)
  motivo: o tema da avaliacao e Ciclo de Vida; uma Activity por tela torna o ciclo observavel e e o modelo da disciplina
  data: 2026-12-17

- decisao: Direcao visual B cubista/brutalista com marca TrevisanSystems (planos facetados ocre/slate/terracotta sobre creme, bordas pretas de 4dp, sombra dura sem desfoque, raio zero, Archivo Black + Space Mono, botoes solidos com bloco de seta e estado pressionado que afunda)
  motivo: escolhida pelo desenvolvedor entre os prototipos A minimalista e B no canvas "Rateio — protótipos TrevisanSystems", com ajustes pedidos (botoes com mais aspecto de clicaveis; paleta escrita). Fonte dos tokens: `shared/design.md`
  substitui: "Direcao visual (minimalista x criativa) ... decididas pelo desenvolvedor a partir de prototipos" (pendente na v1)
  data: 2026-12-17

- decisao: Historico por foto: `peopleToSplit`/`expenses` seguem sendo o rateio ativo; arquivar copia para `splitPeople`/`splitExpenses` (pagador por `nameKey`) e retomar restaura; `auditLog` grava cada acao na mesma transacao
  motivo: pedido do desenvolvedor (novo rateio, historico auditavel, retomada) sem mudar a semantica das tabelas do enunciado; a migracao v3 so cria tabelas, sem reconstruir as existentes
  data: 2026-12-18

- decisao: Troca de idioma sem recriar Activities (`configChanges="locale|layoutDirection"` + `renderScreen()` no lugar)
  motivo: a recriacao mostrava quadros pretos; o desenvolvedor pediu troca imperceptivel
  data: 2026-12-17

- decisao: Protecoes de entrada: `ClickGuard` por tela (600 ms), colar bloqueado via `OnReceiveContentListener`, chave de idempotencia `requestId` com indice UNIQUE (schema v4)
  motivo: pedidos do desenvolvedor (clique duplo, colar, idempotencia); a sugestao da area de transferencia digitada pelo teclado nao e bloqueavel e ficou registrada como risco residual
  data: 2026-12-18

- decisao: Recursos (cores e drawables) com nomes em ingles (`cream_background`, `ink`, `ochre_action`...), guardados por teste
  motivo: aplica o invariante de identificadores em ingles, que as cores da v2 descumpriam
  data: 2026-12-18

## governanca
mybad_alerta_densidade: 0.3

## restricoes-de-deploy
- Build local via `./gradlew assembleDebug`; sem assinatura de release nem publicacao em loja

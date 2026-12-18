# PROJECT.md — bill-split-utfpr

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 09:40 -0300 · rito `!generate-context` (modo bootstrap) · base: `constitution.md` v1 · tokens: ~3808

## Objetivo
App Android nativo (Kotlin) para dividir a conta de uma refeicao coletiva:
despesas compartilhadas sao rateadas entre todos; despesas especificas sao pagas
so por quem consumiu. Entrega da Avaliacao de Android Aplicado (Ciclo de Vida,
SQLite e Listas), pos UTFPR Pato Branco, construida no padrao de arquitetura do autor/SEA.

Base normativa: [constitution.md](constitution.md) v3. Design: [shared/design.md](shared/design.md).

## Estado do sistema (fato observavel)
Implementado (SDD `bill-split-v1` v4): 5 telas, SQLite, cotacao USD-BRL e animacoes.
158 testes verdes, lint sem erros, fluxo do enunciado verificado em emulador. Documentacao
funcional em [documentation/visao-geral.md](documentation/visao-geral.md).

## Nivel da proposta
**Tecnologico** — stack, padroes e componentes concretos decididos na entrevista
(Kotlin, Views/XML, MVVM, Clean leve, SQLiteOpenHelper). Em aberto: direcao visual.

## Escopo funcional minimo
- Problema: dividir uma conta de restaurante com itens compartilhados e individuais
- Fluxo principal: cadastrar participantes -> lancar despesas -> ver quanto cada um paga
- Resultado: lista "Nome - R$ valor" cuja soma e exatamente o total lancado
- Fora do escopo: ver `fronteiras` da constitution (edicao/exclusao, multiplos eventos, gorjeta, rede)

## Modulos
| Modulo | Responsabilidade | Questao |
|---|---|---|
| [menu](modules/menu.md) | Tela inicial | Q1 |
| [people](modules/people.md) | Cadastro com sugestao (AutoComplete) | Q2 |
| [expenses](modules/expenses.md) | Lancamento de despesa | Q3 |
| [split](modules/split.md) | Rateio e lista | Q4 |
| [settings](modules/settings.md) | Idioma e moeda | extra |
| [exchange-rate](modules/exchange-rate.md) | Cotacao USD-BRL do dia | extra |
| [motion](modules/motion.md) | Animacoes cubistas/brutalistas | extra |
| [persistence](modules/persistence.md) | SQLite e SharedPreferences | Q2-Q4 |

## Mapa de dependencia entre modulos
```mermaid
flowchart LR
  subgraph ui["ui (Activities + ViewModels)"]
    M["menu"] --> P["pessoas"]
    M --> D["despesas"]
    M --> R["rateio"]
  end
  subgraph domain["domain (Kotlin puro)"]
    UC["casos de uso"] --> CR["CalculadoraDeRateio"]
    UC --> RI["interfaces de repositorio"]
  end
  subgraph data["data (persistencia)"]
    RP["repositorios"] --> DAO["DAOs"] --> DB[("SQLite: allPeople, peopleToSplit, expenses")]
  end
  P --> UC
  D --> UC
  R --> UC
  RP -. "implementa" .-> RI
  DI["AppContainer (DI manual)"] --> UC
  DI --> RP
```

## Fluxo principal de execucao
```mermaid
sequenceDiagram
  actor U as Usuario
  participant A as Activity
  participant VM as ViewModel
  participant UC as Caso de uso
  participant RP as Repositorio
  participant DB as SQLite
  U->>A: acao (cadastrar / adicionar / abrir rateio)
  A->>VM: evento
  VM->>UC: invoke (Dispatchers.IO)
  UC->>RP: operacao
  RP->>DB: SQL via DAO
  DB-->>RP: Cursor / id
  RP-->>UC: "Resultado<T>"
  UC-->>VM: "Resultado<T>"
  VM-->>A: StateFlow (estado de tela)
  A-->>U: renderiza
```

## Integracoes externas
AwesomeAPI de cotacao USD-BRL (periferica, com cache) — ver [exchange-rate](modules/exchange-rate.md).

## Decisoes aprovadas
Ver `decisoes-arquiteturais` da constitution. Resumo: Views/XML; Clean leve + MVVM;
DI manual; SQLiteOpenHelper puro; dinheiro em centavos; Activities por tela.

## Pontos em aberto
1. (resolvido) Direcao visual B cubista/brutalista — constitution v2
2. Edicao/exclusao de pessoas e despesas e "nova conta" (zerar evento) — fora do escopo v1
3. Pessoa cadastrada no rateio depois de despesas ja lancadas entra no rateio de TODAS as compartilhadas (regra do enunciado; registrado como suposicao)

## Pontos de baixa confianca / suposicoes
- Tabelas traduzidas por decisao do desenvolvedor (todasAsPessoas -> allPeople, pessoaParaRatear -> peopleToSplit, Despesas -> expenses)
- O botao Cadastrar grava em ambas as tabelas (todasAsPessoas com INSERT OR IGNORE; pessoaParaRatear rejeita duplicata)
- Comparacao de nomes sem diferenciar maiusculas (COLLATE NOCASE) e com trim

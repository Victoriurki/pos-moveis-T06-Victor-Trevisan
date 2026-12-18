# PROJECT.md — bill-split-utfpr

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 09:40 -0300 (rito `!generate-context`, modo bootstrap) · **atualizado em 2026-12-18** a pedido do desenvolvedor · base: `constitution.md` v5 · tokens: ~4300

## Objetivo
App Android nativo (Kotlin) para dividir a conta de uma refeição coletiva. As despesas compartilhadas são rateadas entre todos, e as despesas específicas são pagas só por quem consumiu. É a entrega da Avaliação de Android Aplicado (Ciclo de Vida, SQLite e Listas), da pós UTFPR Pato Branco, construída no padrão de arquitetura do autor/SEA.

Base normativa: [constitution.md](constitution.md) v5. Design: [shared/design.md](shared/design.md). Documentação por módulo: [documentation/](documentation/).

## Estado do sistema (fato observável)
- **SDDs implementados:** 14, todos `IMPLEMENTED_` (lista abaixo).
- **Testes:** 160 verdes (JUnit4 + Robolectric), lint sem erros.
- **Banco:** schema **v5**.
- **Verificação:** fluxo do enunciado conferido em emulador e no Pixel 6a.
- **Entrega:** publicada em `github.com/Victoriurki/pos-moveis-T06-Victor-Trevisan`, pasta `android-aplicado-rateio/`. Na cópia pública, as menções internas foram neutralizadas.
- **Assinaturas HMAC:** pendentes, executadas pelo desenvolvedor com `.sea-runtime/register_approvals_*.py --confirm`.

| SDD | Nível | Módulo | O que entrega |
|---|---|---|---|
| [bill-split-v1](modules/app/sdd/IMPLEMENTED_bill-split-v1.md) | L2 | app | Enunciado Q1–Q4, idioma, moeda com cotação, animações |
| [accent-insensitive-names](modules/people/sdd/IMPLEMENTED_accent-insensitive-names.md) | L2 | people | "José" = "Jose" (nameKey, schema v2) |
| [amount-mask](modules/expenses/sdd/IMPLEMENTED_amount-mask.md) | L1 | expenses | Máscara de centavos por moeda |
| [seamless-language](modules/motion/sdd/IMPLEMENTED_seamless-language.md) | L2 | motion | Troca de idioma sem recriar telas |
| [rate-label](modules/split/sdd/IMPLEMENTED_rate-label.md) | L1 | split | Valor e data da cotação usada |
| [tap-outside-keyboard](modules/motion/sdd/IMPLEMENTED_tap-outside-keyboard.md) | L1 | motion | Tocar fora fecha o teclado |
| [registered-people-list](modules/people/sdd/IMPLEMENTED_registered-people-list.md) | L2 | people | Lista e exclusão de pessoas |
| [split-history](modules/history/sdd/IMPLEMENTED_split-history.md) | L3 | history | Vários rateios, histórico auditável, retomada, desfazer despesa (schema v3) |
| [input-safety](modules/motion/sdd/IMPLEMENTED_input-safety.md) | L2 | motion | Clique duplo, colar bloqueado, idempotência (schema v4) |
| [expense-description](modules/expenses/sdd/IMPLEMENTED_expense-description.md) | L2 | expenses | Descrição opcional da despesa (schema v5) |
| [share-breakdown](modules/split/sdd/IMPLEMENTED_share-breakdown.md) | L2 | split | Composição do valor de cada pessoa |
| [english-resource-names](modules/app/sdd/IMPLEMENTED_english-resource-names.md) | L1 | app | Cores e drawables com nomes em inglês |
| [portrait-only](modules/app/sdd/IMPLEMENTED_portrait-only.md) | L1 | app | App só em retrato |
| [xiaomi-display](modules/app/sdd/IMPLEMENTED_xiaomi-display.md) | L1 | app | Sem modo escuro forçado; fonte grande sem cortes |

## Nível da proposta
**Tecnológico.** Stack, padrões e componentes concretos foram decididos na entrevista: Kotlin, Views/XML, MVVM, Clean leve e SQLiteOpenHelper. A direção visual foi escolhida no canvas de protótipos: B, cubista/brutalista.

## Escopo funcional
- **Problema:** dividir uma conta de restaurante com itens compartilhados e individuais.
- **Fluxo principal:** cadastrar participantes → lançar despesas → ver quanto cada um paga e do que esse valor é composto.
- **Ciclo:** fazer novo rateio (o atual vai para o histórico) e retomar um rateio arquivado. Desfazer despesa, excluir pessoa e todas as ações ficam no log do histórico.
- **Resultado:** lista "Nome – valor" cuja soma é exatamente o total lançado, e o detalhamento de cada pessoa soma exatamente o valor dela.
- **Fora do escopo:** ver `fronteiras` da constituição (dois rateios ativos ao mesmo tempo, edição de lançamentos, outras moedas, rede além da cotação).

## Módulos
| Módulo | Responsabilidade | Questão |
|---|---|---|
| [menu](modules/menu.md) | Tela inicial, idioma padrão no primeiro uso | Q1 |
| [people](modules/people.md) | Cadastro com sugestão, nomes sem acento, lista e exclusão | Q2 |
| [expenses](modules/expenses.md) | Lançamento (valor com máscara, descrição, compartilhada, pagador), lista e desfazer | Q3 |
| [split](modules/split.md) | Rateio, lista, cotação usada, composição do valor | Q4 |
| [history](modules/history.md) | Rateios, auditoria, novo rateio, retomada | extra |
| [settings](modules/settings.md) | Idioma e moeda | extra |
| [exchange-rate](modules/exchange-rate.md) | Cotação USD-BRL do dia com cache | extra |
| [motion](modules/motion.md) | Transições, troca de idioma no lugar, teclado, guarda de toque | extra |
| [persistence](modules/persistence.md) | SQLite (schema v5) e SharedPreferences | Q2–Q4 |

## Mapa de dependência entre módulos
```mermaid
flowchart LR
  subgraph ui["ui (Activities + ViewModels)"]
    M["menu"] --> P["people"]
    M --> D["expenses"]
    M --> R["split"]
    M --> H["history"]
    M --> S["settings"]
  end
  subgraph domain["domain (Kotlin puro)"]
    UC["casos de uso"] --> CR["SplitCalculator + ShareBreakdown"]
    UC --> RI["interfaces de repositorio"]
  end
  subgraph data["data (persistencia e rede)"]
    RP["repositorios"] --> DAO["DAOs"] --> DB[("SQLite v5: allPeople, peopleToSplit, expenses, splits, splitPeople, splitExpenses, auditLog")]
    RP --> NET["AwesomeAPI USD-BRL + cache"]
  end
  P --> UC
  D --> UC
  R --> UC
  H --> UC
  S --> UC
  RP -. "implementa" .-> RI
  DI["AppContainer (DI manual)"] --> UC
  DI --> RP
```

## Fluxo principal de execução
```mermaid
sequenceDiagram
  actor U as Usuario
  participant A as Activity
  participant VM as ViewModel
  participant UC as Caso de uso
  participant RP as Repositorio
  participant DB as SQLite
  U->>A: acao (cadastrar / adicionar / desfazer / novo rateio / retomar)
  A->>A: guarda de toque e confirmacao (acoes destrutivas)
  A->>VM: evento
  VM->>UC: invoke (Dispatchers.IO)
  UC->>RP: operacao
  RP->>DB: SQL via DAO, numa transacao com a linha de auditLog
  DB-->>RP: Cursor / id
  RP-->>UC: "Outcome<T>"
  UC-->>VM: "Outcome<T>"
  VM-->>A: StateFlow (estado de tela) e eventos
  A-->>U: renderiza
```

## Integrações externas
AwesomeAPI de cotação USD-BRL. É periférica, com cache do dia e fallback para a última cotação. Ver [exchange-rate](modules/exchange-rate.md).

## Decisões aprovadas
Ver `decisoes-arquiteturais` da constituição v5. Em resumo:
- **Base:** Views/XML; Clean leve + MVVM; DI manual; SQLiteOpenHelper puro; dinheiro em centavos; uma Activity por tela.
- **Histórico:** por foto, com auditoria transacional.
- **Telas:** troca de idioma sem recriar a Activity.
- **Entrada:** guarda de toque, colar bloqueado e idempotência.
- **Identificadores:** todos em inglês.

## Pontos em aberto
Itens de cards ainda não transformados em SDD. Cada um exige um SDD novo.
- [cards/](cards/): pendências por ciclo. As principais são:
  - o chip da área de transferência do teclado não é bloqueável;
  - Ratear Conta recarrega e repete a animação ao voltar da Home;
  - não há teste de colar abaixo do API 31 (exige outro runtime do Robolectric);
  - não há edição de despesa;
  - o rateio migrado da v2 não tem log das ações antigas.
- Uma pessoa cadastrada depois de despesas já lançadas entra no rateio de TODAS as compartilhadas. É a regra do enunciado, registrada como suposição.

## Pontos de baixa confiança / suposições
- As tabelas foram traduzidas por decisão do desenvolvedor (todasAsPessoas → allPeople, pessoaParaRatear → peopleToSplit, Despesas → expenses).
- O botão Cadastrar grava nas duas tabelas: `allPeople` com INSERT OR IGNORE e `peopleToSplit`, que rejeita duplicata por `nameKey`.
- O "Início" de um rateio migrado da v2 é a hora da migração, não a do primeiro lançamento.
- Retomar um rateio devolve às sugestões uma pessoa excluída entre ciclos. A regra é assumida no SDD split-history.

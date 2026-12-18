# Discovery — rateio de contas em refeicao coletiva

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` (sem ticket; arquivo sem commit, conforme rito) · gerado em 2026-12-17 09:48 -0300 · rito `!discovery` · tokens: ~1900
> Validacao do entendimento: pre-aprovada pelo desenvolvedor na entrevista de bootstrap (2026-12-17). Jira: nao aplicavel (projeto academico, sem integracao configurada).
> Fonte primaria: enunciado `Av-android-aplicado-2026.docx` (UTFPR, Especializacao em Programacao para Dispositivos Moveis) e seus 4 wireframes.

## 1. Problema definido
Em refeicoes coletivas, parte da conta e comum (comida, bebida compartilhada) e
parte e individual. Dividir "tudo por igual" cobra de quem nao consumiu os itens
individuais; calcular na mao e lento e sujeito a erro de centavos.

## 2. Objetivo principal do sistema
Informar quanto cada participante deve pagar, rateando igualmente as despesas
compartilhadas e atribuindo integralmente as despesas especificas a quem consumiu.

## 3. Atores envolvidos
- Usuario do app (quem organiza a divisao, opera o aparelho sozinho)
- Participantes (cadastrados como dado; nao interagem com o app)
- Avaliador da disciplina (consome o codigo; criterios: Ciclo de Vida, SQLite, Listas)

## 4. Fluxo principal esperado
1. Menu principal -> Cadastro de Pessoas: digita o nome (sugestoes de nomes ja vistos) e cadastra; repete para cada participante
2. Menu -> Lancar Despesas: informa valor; marca "Despesa Compartilhada" ou escolhe "Quem Paga"; adiciona; repete
3. Menu -> Ratear Conta: ve a lista "Nome - R$ valor"

Exemplo de aceite do enunciado: 3 pessoas; jantar 45,00 (compartilhado); bebida 15,00
(compartilhada); bebida do Jose Pereira 10,00 -> Maria da Silva 20,00 · Jose Pereira 30,00 · Pedro Lima 20,00.

## 5. Restricoes conhecidas
- Android nativo; componentes obrigatorios: EditText/AutoCompleteTextView, Button, CheckBox, Spinner, lista
- SQLite com tabelas `todasAsPessoas`, `pessoaParaRatear`, `Despesas`
- `todasAsPessoas` = memoria de nomes para sugestao; `pessoaParaRatear` = quem participa
- Spinner "Quem Paga" ignorado (sugerido desabilitar) quando a despesa e compartilhada
- Padrao de arquitetura do autor/SEA: constitution v1 (Clean leve + MVVM, centavos, strings em recurso)

## 6. Riscos iniciais percebidos
- R1: arredondamento — R$ 100,00 / 3 nao fecha em duas casas; somar cotas pode divergir do total (mitigado pelo invariante de soma exata)
- R2: perda de dados digitados em rotacao (tema "Ciclo de Vida" da avaliacao)
- R3: acesso ao banco na main thread (ANR/StrictMode)
- R4: duplicidade de participante (mesmo nome cadastrado duas vezes no rateio dobra a divisao)
- R5: despesa especifica sem participante cadastrado (Spinner vazio)
- R6: parse de valor pt-BR ("45,00" vs "45.00")

## 7. Hipoteses abertas
- H1: um unico evento por vez (nao ha "nova conta"); para recomecar, limpar dados do app
- H2: pessoa adicionada depois de despesas ja lancadas participa de todas as compartilhadas
- H3: nomes comparados sem diferenciar maiusculas, apos trim
- H4: sugestao do AutoComplete por "contem" (nao so prefixo), a partir de 1 caractere

## 8. Pontos que ainda dependem de validacao
- Direcao visual (minimalista x criativa) com logo TrevisanSystems — gate nao pre-aprovado
- Edicao/exclusao de pessoas e despesas (fora do escopo v1, candidato a SDD futuro)

## SDDs beneficiados
- SDD rateio-de-contas-v1 — 2026-12-17
- SDD bill-split-v1 — 2026-12-17 (IMPLEMENTED)
- SDD accent-insensitive-names — 2026-12-17 (IMPLEMENTED)
- SDD amount-mask — 2026-12-17 (IMPLEMENTED, L1)
- SDD seamless-language — 2026-12-17 (IMPLEMENTED, L2)
- SDD rate-label — 2026-12-17 (IMPLEMENTED, L1)
- SDD tap-outside-keyboard — 2026-12-17 (IMPLEMENTED, L1)
- SDD registered-people-list — 2026-12-18 (IMPLEMENTED, L2)
- SDD split-history — 2026-12-18 (IMPLEMENTED, L3)
- SDD input-safety — 2026-12-18 (IMPLEMENTED, L2)
- SDD expense-description — 2026-12-18 (IMPLEMENTED, L2)
- SDD share-breakdown — 2026-12-18 (IMPLEMENTED, L2)
- SDD english-resource-names — 2026-12-18 (IMPLEMENTED, L1)
- SDD portrait-only — 2026-12-18 (IMPLEMENTED, L1)
- SDD xiaomi-display — 2026-12-18 (IMPLEMENTED, L1)

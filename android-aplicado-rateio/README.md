# Rateio de Contas

**Autor: Victor Trevisan** — Avaliação da disciplina **Android Aplicado — Ciclo de Vida, SQLite e Listas** (pós UTFPR — Campus Pato Branco). Aplicativo de divisão de contas de mesa em **Kotlin nativo com Views (XML)**, persistência em **SQLite (`SQLiteOpenHelper`)** e arquitetura **Clean leve + MVVM**.

| Menu | Lançar despesa | Pessoas cadastradas |
|---|---|---|
| ![Menu](docs/screenshots/01-menu.png) | ![Lançar despesa](docs/screenshots/02-lancar-despesa.png) | ![Pessoas cadastradas](docs/screenshots/03-pessoas-cadastradas.png) |

## 1. Enunciado × implementação

| Questão | Pedido | Onde está |
|---|---|---|
| 1 | Menu principal com Cadastrar Pessoas, Lançar Despesas e Ratear Conta | `ui/menu/MainActivity` (mais um quarto botão, Configurações) |
| 2 | Cadastro com `EditText`/`AutoCompleteTextView` que sugere nomes da tabela de todas as pessoas e grava na tabela de quem participa do rateio | `ui/people/RegisterPersonActivity` (`AutoCompleteTextView`, threshold 1); tabelas `allPeople` e `peopleToSplit` |
| 3 | Valor, CheckBox "Despesa Compartilhada" que desabilita o Spinner "Quem Paga", botão "Adicionar Despesa", tabela de despesas | `ui/expense/AddExpenseActivity`; tabela `expenses` |
| 4 | Lista com nome e valor a pagar de cada pessoa | `ui/split/SplitActivity` (`RecyclerView`) |

Exemplo do enunciado, conferido no aparelho e em teste automatizado: jantar compartilhado de R$ 45,00 + bebida compartilhada de R$ 15,00 + bebida de R$ 10,00 só do José → **Maria R$ 20,00, José R$ 30,00, Pedro R$ 20,00**.

Os nomes de tabela do enunciado foram traduzidos para inglês, como todo identificador de código: `todasAsPessoas` → `allPeople`, `pessoaParaRatear` → `peopleToSplit`, `Despesas` → `expenses`. Os textos ao usuário seguem em português.

## 2. Funcionalidades além do enunciado

- **Idioma** português (padrão) ou inglês, escolhido em Configurações. A troca acontece **na mesma tela, sem recriar a Activity** e sem piscar preto.
- **Moeda** real ou dólar. Despesas lançadas em moedas diferentes são convertidas pela **cotação USD-BRL do dia** ([AwesomeAPI](https://economia.awesomeapi.com.br/json/last/USD-BRL)), com cache para uso offline. O rateio mostra a cotação usada, por exemplo "US$ 1 = R$ 5,7361 · 17/12/2026 09:05".
- **Campo de valor com máscara de centavos**: aceita só dígitos, usa os separadores da moeda e não aceita zero à esquerda.
- **Nomes iguais ignorando acento, cedilha, caixa e espaços**: "José Pereira" e "jose  pereira" são a mesma pessoa, tanto no cadastro quanto na busca.
- **Lista de pessoas cadastradas** com exclusão confirmada. As despesas que só a pessoa excluída pagou passam a ser compartilhadas, e **o total da mesa não muda**.
- **Visual cubista/brutalista**: paleta própria, bordas de 4dp, sem cantos arredondados e com transições que respeitam a direção (ida ou volta).
- Tocar fora do campo fecha o teclado.

## 3. Ambiente

| Item | Versão |
|---|---|
| JDK | 17 |
| Android Gradle Plugin | 9.1.0 (Kotlin embutido) |
| Gradle (wrapper) | 9.3.1 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 24 |
| Testes | JUnit4 + Robolectric 4.18.1 (rodando em SDK 35) |

No Android Studio: **File → Open → `android-aplicado-rateio/`**. Cada pasta do repositório é um projeto Gradle independente.

## 4. Como executar

```bash
cd android-aplicado-rateio

# APK de debug (gerado em app/build/outputs/apk/debug/app-debug.apk)
./gradlew assembleDebug

# instalar e abrir num emulador ou aparelho conectado
./gradlew installDebug
adb shell am start -n br.com.trevisansystems.billsplit/.ui.menu.MainActivity
```

## 5. Arquitetura

```
br.com.trevisansystems.billsplit
├── domain/   Kotlin puro: modelos, Money (centavos em Long), SplitCalculator, AmountMask, PersonName, RateText, casos de uso
├── data/     SQLiteOpenHelper (schema v2), DAOs, repositórios, cotação (HttpURLConnection + cache)
├── di/       AppContainer: injeção manual, único lugar que instancia repositórios e casos de uso
└── ui/       uma Activity + um ViewModel por tela; motion/ com transições e a base MotionActivity
```

- A regra de dependência é `ui → domain ← data`; o domínio não importa `android.*`.
- Operações que podem falhar devolvem `Outcome<T>`, e nenhuma exceção de SQLite ou de rede sai da camada `data`.
- Dinheiro é sempre `Long` em centavos. A soma do rateio é exatamente o total: o centavo de sobra vai para a primeira pessoa cadastrada.

## 6. Banco de dados

- **`allPeople`**: `_id`, `name`, `nameKey`. Histórico de nomes; alimenta as sugestões e a lista de cadastradas.
- **`peopleToSplit`**: `_id`, `name`, `nameKey`. Quem participa do rateio.
- **`expenses`**: `_id`, `amountCents`, `currency`, `shared`, `payerId`. Uma constraint `CHECK` garante que despesa compartilhada não tem pagador e despesa individual tem.

A versão 2 do schema acrescentou `nameKey` (nome sem acento, em minúsculas) com índice `UNIQUE`. A migração v1→v2 funde duplicatas e reaponta as despesas. Um banco novo é criado pelo mesmo caminho da migração, então os dois têm schema idêntico, e há teste que compara os dois.

## 7. Ciclo de vida

- Estado de formulário (valor, checkbox, pagador, nome digitado, lista aberta) vive no `ViewModel` com `SavedStateHandle`, e sobrevive à rotação e à morte do processo.
- Banco e rede rodam fora da main thread (`Dispatchers.IO` injetado), coletados com `repeatOnLifecycle(STARTED)`.
- A troca de idioma não recria telas: as Activities declaram `configChanges="locale|layoutDirection"` e se redesenham no lugar. A confirmação de exclusão é um `DialogFragment`, por isso sobrevive à rotação.

## 8. Testes

```bash
cd android-aplicado-rateio
./gradlew testDebugUnitTest lintDebug
# resultado esperado: 100/100 testes verdes e lint sem erros
```

Os testes cobrem domínio (centavos, rateio, conversão, máscara, nomes), banco (migração, unicidade, exclusão com rollback), ViewModels (estado, eventos, rotação) e telas via Robolectric (navegação, troca de idioma no lugar, teclado, lista e exclusão).

## 9. Engenharia (SEA)

O projeto foi conduzido com o framework SEA: constituição do projeto, contexto do sistema, SDD por mudança, testes escritos antes do código (fase red), QA, segurança e revisão sênior. Tudo está em [`SYSTEM-CONTEXT/`](SYSTEM-CONTEXT/):

- `constitution.md`: invariantes, stack aprovada e decisões arquiteturais;
- `modules/*/sdd/IMPLEMENTED_*.md`: um SDD por entrega, com critérios de aceite rastreados nos testes;
- `cards/`: pontos levantados nas revisões e deixados para depois;
- `shared/design.md`: paleta e regras visuais.

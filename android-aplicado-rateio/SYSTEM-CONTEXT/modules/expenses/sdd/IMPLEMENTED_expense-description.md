# SDD — Descrição opcional da despesa

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-18 · **versao 2** (ajustes do test-review)
> Categoria: **Feature nova dentro de modulo existente** · Nivel: **SDD-L2**
> Classificacao: escopo = expenses (campo, regra, lista), persistence (schema v5), history (log e foto); risco baixo-medio (migracao; texto livre do usuario no banco e na tela); reversivel (v5 so acrescenta colunas) -> L2.
> Aprovacoes: pre-aprovadas (bootstrap). Pedido do desenvolvedor: "Ao lancar uma despesa, devemos poder por uma descricao opcional do que se refere aquele valor, de maneira analoga ao que fazemos com uma transferencia bancaria". Visual: componentes aprovados (BrutalField, BrutalLabel). Assinatura HMAC pendente, pelo desenvolvedor.
> Relacionados: `modules/history/sdd/IMPLEMENTED_split-history.md` (log e foto), `modules/motion/sdd/IMPLEMENTED_input-safety.md` (colar bloqueado; chave muda com o conteudo).
> altera-ui: sim (um campo e o texto das linhas)

## 1. Contexto e delta
A despesa guarda so valor, moeda, compartilhada e pagador. Nao ha como dizer a que ela se refere ("Jantar", "Bebida do José"), nem na lista nem no historico.

## 2. Escopo
Dentro:
- Campo "Descrição (opcional)" abaixo do valor, uma linha, ate **140 caracteres** (limite da descricao do Pix), digitacao livre; colar bloqueado como nos demais campos.
- Normalizacao: espacos nas pontas removidos e internos colapsados; em branco = sem descricao (NULL).
- Limite em unidades UTF-16 (o mesmo do `LengthFilter` do Android): 70 emojis cabem, 71 nao. Mais de 140 apos normalizar: `DESCRIPTION_TOO_LONG` (a tela ja limita a digitacao; a regra protege o dominio).
- Aparece na lista "Despesas lançadas", no log do Historico (lancada e desfeita) e e mantida na foto do rateio arquivado e na retomada.
- Mudar a descricao e mudar o envio: a chave de idempotencia troca; descricao limpa apos sucesso; sobrevive a rotacao.
Fora: editar a descricao de despesa ja lancada; busca por descricao; descricao no rateio por pessoa.

## 3. Contrato tecnico
```kotlin
object ExpenseDescription { const val MAX_LENGTH = 140; fun normalize(raw: String?): String? }   // domain
data class Expense(..., val description: String? = null)
data class ExpenseLine(..., val description: String?)
data class AuditEntry(..., val description: String?)
class AddExpense { suspend operator fun invoke(amountText, shared, payerId, requestId: String? = null, description: String? = null) }
interface ExpenseRepository { suspend fun add(amountCents, currency, shared, payerId, requestId: String? = null, description: String? = null) }
```
- Schema v5: `ALTER TABLE expenses ADD COLUMN description TEXT`, idem em `splitExpenses` e `auditLog`. `onCreate` = v1..v5.
- Validacao no caso de uso, nesta ordem: valor, descricao, pagador.
- Linha da lista: `expense_line_*` seguido de " — descricao" quando houver (`expense_line_described`). Log: `audit_*` seguido de " — descricao" (`audit_described`).

## 4. Criterios de aceite
| ID | Trilha | Precondicao | Gatilho | Postcondicao observavel |
|---|---|---|---|---|
| DS-01 | logica | — | `normalize` de "  Jantar   do  dia ", "   ", null, "Pix\tJosé", "Bebida\ndo&nbsp;José" | "Jantar do dia", null, null, "Pix José", "Bebida do José" |
| DS-02 | logica | — | `AddExpense("45,00", shared, description = "Jantar")`; sem descricao; com 141 caracteres; com 140 | gravada com "Jantar" (em `lines()`); sem: null; 141: Failure DESCRIPTION_TOO_LONG e nada gravado; 140: Success; 141 com espacos nas pontas (139 limpo): Success; 70 emojis: Success; 70 emojis + 1: Failure; ordem: valor invalido vence descricao longa, descricao longa vence pagador ausente |
| DS-03 | logica | despesa "Jantar" | ler o log; desfazer | EXPENSE_ADDED e EXPENSE_UNDONE com descricao "Jantar" |
| DS-04 | logica | rateio com despesa "Jantar" | novo rateio; retomar | a despesa restaurada mantem "Jantar" |
| DS-05 | logica | VM de Lancar | digitar descricao; recriar VM; mudar descricao; adicionar com sucesso | descricao sobrevive; a chave troca ao mudar; descricao chega ao repositorio; campo limpo apos sucesso |
| DS-06 | ui | Lancar | ler o campo; lancar 45,00 compartilhada "Jantar" | campo com hint `expense_description_hint` e limite 140; linha "R$ 45,00 · compartilhada — Jantar"; colar no campo nao faz nada |
| DS-07 | ui | Historico com o rateio da despesa "Jantar" arquivado | abrir o log | linha termina com " — Jantar" |
| DS-09 | logica | despesa gravada com a chave K e descricao "Jantar"; processo morreu antes da chave nova | o formulario volta com K; so a descricao muda para "Bebida"; adicionar | a chave troca; as duas ficam gravadas |
| DS-08 | logica | (preservacao) | `./gradlew testDebugUnitTest` | verde; ajuste tecnico: AN CA-08 e HS-07 esperam versao 5 |

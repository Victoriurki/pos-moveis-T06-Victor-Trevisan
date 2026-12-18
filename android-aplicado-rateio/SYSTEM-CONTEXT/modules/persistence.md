# Modulo persistence (data)
atualizado: 2026-12-18 · documentação: [../documentation/persistence.md](../documentation/persistence.md)
> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · atualizado em 2026-12-17 · SDDs: `app/sdd/IMPLEMENTED_bill-split-v1.md`, `people/sdd/IMPLEMENTED_accent-insensitive-names.md` · tokens: ~600

`BillSplitDbHelper` (`billsplit.db` **v2**, foreign keys ON), `PersonDao`, `ExpenseDao`, repositorios `*RepositoryImpl` devolvendo `Outcome<T>`.

## Schema v2
Caminho unico: `onCreate` cria o v1 e aplica `upgradeToVersion2`, entao banco novo e migrado sao identicos.
```sql
CREATE TABLE allPeople (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE COLLATE NOCASE,
  nameKey TEXT NOT NULL DEFAULT '');
CREATE TABLE peopleToSplit (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE COLLATE NOCASE,
  nameKey TEXT NOT NULL DEFAULT '');
CREATE UNIQUE INDEX idx_allPeople_nameKey ON allPeople(nameKey);
CREATE UNIQUE INDEX idx_peopleToSplit_nameKey ON peopleToSplit(nameKey);
CREATE TABLE expenses (_id INTEGER PRIMARY KEY AUTOINCREMENT, amountCents INTEGER NOT NULL CHECK (amountCents > 0),
  currency TEXT NOT NULL CHECK (currency IN ('BRL','USD')), shared INTEGER NOT NULL CHECK (shared IN (0,1)),
  payerId INTEGER REFERENCES peopleToSplit(_id),
  CHECK ((shared = 1 AND payerId IS NULL) OR (shared = 0 AND payerId IS NOT NULL)));
```

## Nomes
- `PersonName.display`: trim + espacos (inclusive NBSP e tab) colapsados — o que e gravado e exibido
- `PersonName.key`: display sem acentos/cedilha (NFD sem `\p{Mn}`) em minusculas `Locale.ROOT` — o que e comparado e buscado
- "José Pereira", "Jose Pereira", "JOSÉ  PEREIRA" sao a mesma pessoa; a primeira grafia cadastrada e a que fica
- Migracao v1 -> v2 funde grafias equivalentes: mantem o menor `_id`, reaponta `expenses.payerId` e apaga as duplicatas

## Schema v3 (SDD `history/sdd/IMPLEMENTED_split-history.md`)
- So cria tabelas: `splits`, `splitPeople`, `splitExpenses`, `auditLog`; dados da v2 viram o rateio #1. `onCreate` = v1 + v2 + v3 (caminho unico).

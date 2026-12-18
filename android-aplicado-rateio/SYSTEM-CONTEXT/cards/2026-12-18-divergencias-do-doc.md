# Divergencias encontradas pelo !doc (2026-12-18)

> Fonte: documentos `documentation/*.md` gerados pelo rito `!doc` (9 modulos, 36 diagramas Mermaid). Cada item exige SDD proprio antes de mudar codigo.

## Constituicao x codigo
1. **Leituras engolem erro** (persistence, split, history): `participants`, `all`, `lines`, `suggestNames`, `registeredNames`, `summaries` e `audit` devolvem lista vazia em `SQLException` em vez de `Outcome`. Com o banco falhando, o rateio pode mostrar todos com R$ 0,00 sem erro visivel. (Reforca o card 1 do bill-split-v1.)
2. **Dimensoes literais em layout** (menu, people, expenses e demais telas): ex. 36dp, 150dp, 13sp. Fere "literal em layout ou codigo de UI e proibido"; mover para `dimens.xml`.
3. **Escala de transicao do sistema**: `Motion.enabled` olha so a escala de animadores; a invariante "animacoes desligadas na escala 0" e cumprida em parte.

## Riscos tecnicos
4. Conversao USD->BRL pode estourar `Long` com `bid` muito alto (sem teto) e valor maximo (exchange-rate).
5. Corpo HTTP da cotacao lido sem limite (`readText()`); `OutOfMemoryError` nao capturado.
6. Qualquer `SQLiteConstraintException` no cadastro vira PERSON_ALREADY_REGISTERED, inclusive falha do `auditLog`.
7. Despesas convertidas em compartilhadas pela exclusao de uma pessoa nao tem linha propria no log (so PERSON_REMOVED).
8. Historico: N+1 consultas por rateio e lista reconstruida a cada emissao; sem limite de tamanho.
9. `GetCurrency` / `markLanguageDefaulted` leem SharedPreferences na main thread.
10. Sem CHECK de tamanho de `description` nem de `auditLog.currency` no banco (regras so no dominio); sem `onDowngrade`.

## Documentacao desatualizada (fora dos SDDs IMPLEMENTED_, que sao historicos)
11. `modules/*.md` ainda citam "base: constitution v3" no cabecalho; `modules/persistence.md` nao cobre v4/v5 nem `SplitDao`; `modules/settings.md` nao cita a troca de idioma no lugar; `modules/menu.md` diz "sem ViewModel" e 4 botoes (sao `MainViewModel` e 5). A versao atual de cada modulo esta em `documentation/<modulo>.md`.
12. `motion_list_stagger_ms` declarado e nao usado.
13. Card CR-4 do bill-split-v1 ja resolvido pelo SDD rate-label (pode ser fechado).

## Sem teste automatizado
14. `SettingsViewModel.onCurrencySelected` / RadioGroup; CA-40 e LC-08 (manuais); `CubistBackdropView`; migracoes v3->v5 e v4->v5 isoladas; leitura com `SQLException`; caminho abaixo do API 34 das transicoes.

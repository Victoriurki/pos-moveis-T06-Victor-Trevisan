# Modulo settings
> atualizado: 2026-12-18 · documentação detalhada: [../documentation/settings.md](../documentation/settings.md)
> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · atualizado em 2026-12-17 11:25 -0300 · base: constitution v3 · SDD `modules/app/sdd/bill-split-v1.md` v3 · tokens: ~5200
- `ui.settings.SettingsActivity`: Spinner de idioma (Portugues/English via `AppCompatDelegate.setApplicationLocales`) e RadioGroup de moeda (Real/Dolar americano)
- `PrefsSettingsRepository` (SharedPreferences `settings`, padrao BRL); `GetCurrency`/`SetCurrency`

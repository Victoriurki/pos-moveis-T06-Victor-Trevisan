# Infra — build e testes

> Metadados: usuario `victo` · branch `feat/rateio-de-contas` · gerado em 2026-12-17 09:40 -0300 · rito `!generate-context` (modo bootstrap) · base: `constitution.md` v1 · tokens: ~3808

Fatos medidos em prototipo descartavel (2026-12-17):
- Gradle 9.3.1 (wrapper) + Android Gradle Plugin 9.1.0; o AGP 9 traz Kotlin embutido (nao aplicar `org.jetbrains.kotlin.android`)
- compileSdk/targetSdk 36, minSdk 24; Android SDK em `~/Library/Android/sdk` (`local.properties`, nao versionado)
- JDK 17 (Homebrew) para o Gradle
- Robolectric 4.18.1: **SDK 36 exige Java 21**; com JDK 17 o sandbox falha. Mitigacao: `app/src/test/resources/robolectric.properties` com `sdk=35`
- Comando de teste (constitution): `./gradlew testDebugUnitTest` — 160 testes verdes em 2026-12-17
- Lint: `./gradlew lintDebug` — 0 erros; avisos aceitos registrados em `.sea-runtime/runs/bill-split-v1/qa.result.md`
- Rede: permissao INTERNET so para a AwesomeAPI (HTTPS); `allowBackup=false` + `data_extraction_rules.xml`
- Emulador usado na verificacao: AVD `flutter_emulator_2` (API 36), headless
- Build do APK: `./gradlew assembleDebug` -> `app/build/outputs/apk/debug/app-debug.apk`

Limitacao SEA: o `gate_runner` nao tem runner para `.kt` (sai com codigo 3); os gates
`tests_authored` e `qa_approved` usam o caminho sancionado `--attest`, com a saida real
do Gradle anexada como evidencia.

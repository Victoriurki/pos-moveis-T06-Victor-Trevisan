# Follow-ups — seamless-language (senior review 2026-12-17)
1. Teste em Robolectric sdk<33 (ex.: 28) para o primeiro uso e a troca em Configuracoes; exige baixar android-all 28 (autorizacao do desenvolvedor). Hoje mitigado por LC-12.
2. Shards FORWARD do primeiro uso no API 33+ cortados pelo re-render assincrono do idioma padrao (cosmetico, uma vez). Opcao: aplicar o idioma padrao na Application antes da primeira Activity.
3. Dropdown de sugestoes do Cadastro pode abrir sozinho apos re-render com foco no campo (tratar no ciclo da lista de pessoas).
4. Evento SharedFlow emitido na janela entre cancelar e reinscrever coletores e perdido (aceito; igual a stop/start).

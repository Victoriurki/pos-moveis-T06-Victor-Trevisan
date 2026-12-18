# Follow-ups — registered-people-list (senior review 2026-12-18)
1. Confirmacao aberta durante troca de idioma pelo sistema (Android 13+) mantem o texto no idioma antigo.
2. Erro na exclusao reaproveita RegisterEvent.Error e sacode o campo de nome (alvo errado); criar evento proprio.
3. Lista reconstruida duas vezes por emissao (coletores de registered e listOpen); combinar os fluxos.
4. Acessibilidade: foco do TalkBack volta ao topo apos excluir (removeAllViews); btnShowRegistered sem stateDescription aberto/fechado.
5. Evento Deleted emitido com a Activity parada se perde (SharedFlow sem replay), aceito.

# Rodada 26: backup no Google Drive com login Google, e APK de teste com chave fixa

## O que mudou
- O backup no Drive deixou de usar o seletor de arquivos (um arquivo escolhido à mão) e passou a usar
  login Google (AuthorizationClient, play-services-auth 22.0.0) com o escopo drive.file. O Karasu só
  enxerga o que ele mesmo criou no Drive.
- O app cria a pasta "Karasu" no Drive e envia cada backup como um arquivo novo. Guarda os últimos N
  (configurável: 1, 2, 3, 5 ou 10; padrão 5). Só apaga os backups do próprio app (nome começa com o
  application id), então o APK de teste e o app principal não apagam os backups um do outro.
- Regra mantida: se a pasta já tem backups quando o celular entra na conta (celular novo,
  reinstalação), o envio fica pausado e o app oferece restaurar antes de mandar qualquer coisa.
- Grupo Google Drive nas configurações: botão oficial "Continuar com o Google" (guia de marca do
  Google: G colorido, fundo branco ou quase preto, contorno do Google, formato pílula), conta com foto,
  nome e e-mail, selo do Drive na foto, linha de status com ponto colorido, botões Fazer backup e
  Restaurar, lista para escolher qual backup restaurar, número de backups guardados e Desconectar.
- O APK de teste é assinado no CI com a karasu-teste.jks (secrets TEST_*). O resumo do job mostra o
  certificado (apksigner verify --print-certs).

## Por que
O seletor de arquivos dependia do app do Drive como provedor e de uma permissão que se perdia; não
dava histórico. O login liga o app ao cliente OAuth Android pelo pacote + SHA-1, sem client id no código.

## Clientes OAuth (projeto karasu-517714)
- App principal: eu.kanade.tachiyomi.karasu + SHA-1 da chave de release (5C:C0:E7:...:F6:11).
- APK de teste: eu.kanade.tachiyomi.debugKarasu + SHA-1 da karasu-teste.jks.
- A API do Google Drive precisa estar ativada no projeto; sem ela o Drive responde 403
  accessNotConfigured e o app mostra a mensagem do Google.

## O que conferir no aparelho
1. Entrar com a conta: escolhe a conta, aceita o acesso ao Drive, aparece foto/nome/e-mail.
2. Fazer backup: a pasta Karasu aparece no Drive com o arquivo .tachibk.
3. Restaurar: abre a lista com data, origem e tamanho; restaurar funciona.
4. Desconectar e entrar de novo: o envio fica pausado e o app oferece restaurar.
5. Backup automático: chega no Drive sem abrir a tela.

## Correção: APK de 07cfe7b não instalava ("pacote parece ser inválido")
- O APK publicado conferido fora do CI: assinaturas v1 (jarsigner), v2 e v3 (apksigtool) válidas,
  alinhamento 4 bytes e .so em 16 KB certo, resources.arsc sem compressão, manifesto normal.
- A única diferença de processo para os APKs que instalavam: o APK saía do Gradle assinado e era
  assinado de novo com apksigner (acrescentando v3). Agora o Gradle assina uma vez com a chave de
  teste, como antes, e o CI roda zipalign -c -P 16 e apksigner verify --verbose antes de publicar.

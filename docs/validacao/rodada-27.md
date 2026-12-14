# Rodada 27

## Backup no Drive ("Fazer backup" falhava com "Invalid backup destination")

Causa: o botão do cartão do Google Drive chamava `BackupCreatorJob.startNow(context, pastaDeBackups.uri, ...)`.
No modo manual, `BackupCreator.createBackup` usa a URI recebida como o próprio arquivo de destino.
Como era uma pasta, `file.isFile` dava falso e o job falhava com "Invalid backup destination".
O botão também exigia uma pasta local, que o Drive não precisa.

Correção:
- `BackupCreatorJob.startDriveNow` cria o backup num arquivo do cache do app, envia para a pasta Karasu do Drive e apaga a cópia do cache. Não usa pasta local.
- O backup automático, quando não há pasta local escolhida, também vai só para o Drive se ele estiver conectado.
- Mensagens de erro do backup e do Drive saem em português/inglês do app (`BackupCreatorException`, `DriveBackup.describe`), não as mensagens cruas em inglês. O detalhe técnico vai para o log.
- Notificação nova "Backup enviado ao Google Drive" quando dá certo.
- O ponto do status "Nenhum backup enviado ainda" deixou de ser vermelho (era `secondary`, que no Sumi é vermelho), agora é neutro.

## Tela de duplicados quebrada

Causa: cada linha tinha capa, texto com os dois botões e o selo lado a lado. Os botões ficavam dentro da coluna do texto, que só tinha a sobra da largura, e o "Excluir" quebrava uma letra por linha. A linha centralizava verticalmente a capa contra o texto alto, então a capa descia abaixo do título.

Correção: linha alinhada ao topo (capa, texto, selo ou anel "Manter" com rótulo). Os botões têm uma linha própria na largura do cartão, lado a lado quando cabem (>= 320dp) e empilhados quando não. Capítulos em linha própria com plural. "Mesmo id" virou "Mesma obra nos monitoramentos". Fonte de extensão não instalada mostra "Fonte não instalada" em vez do número.

Regra do mantido (sem mudança): o de mais capítulos, a não ser que o usuário escolha outro.

## Traduções

- Strings novas conferidas nas duas línguas; marcadores (%1$s, %d) iguais entre inglês e português em todas as strings.
- Textos que estavam escritos direto no código e apareciam em inglês para o usuário: troca de ícone do app (título, resumo, diálogo e nomes dos ícones), aviso de cookies apagados, falha ao juntar registros, avisos de abrir versão antiga/experimental das configurações.
- "Tachiyomi" trocado por "Karasu" nos textos que o usuário vê; WebView sempre no feminino.
- Telas só de desenvolvedor (Zona de perigo, Storybook, informações de depuração) continuam em inglês; não aparecem no app principal.

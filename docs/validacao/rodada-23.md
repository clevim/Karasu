# Rodada 23

Base: 8686a4c (rodada 22, que passou na 22ª validação). Esta rodada traz duas features pedidas pelo Clevs e duas correções pequenas das observações da 22ª validação.

## F1. Backup no Google Drive

Onde fica: Configurações > Dados e armazenamento, grupo novo "Google Drive", logo abaixo de Backup e restauração.

Como funciona: o usuário escolhe uma vez um arquivo no Google Drive pelo seletor de arquivos do sistema (o mesmo do restaurar). Pode criar um arquivo novo ("Arquivo de backup no Google Drive", nome sugerido karasu_drive_backup.tachibk) ou usar um que já existe ("Usar um arquivo que já está no Drive", para outro celular ou depois de reinstalar). O app guarda uma permissão persistente de leitura e escrita nesse arquivo. Daí em diante, todo backup, automático ou manual, é criado na pasta local como antes e copiado por cima desse arquivo no Drive (`BackupCreatorJob` chama `DriveBackup.copyFrom`). Com o arquivo escolhido aparecem: "Fazer backup no Drive agora", "Restaurar do Drive", "Parar o backup no Drive" e uma linha de estado (última cópia, erro ou acesso perdido).

Por que um arquivo pelo seletor e não a API do Drive com login Google:
- A API REST do Drive exige OAuth com um cliente Android registrado no Google Cloud (pacote e SHA-1 da chave). Isso só o Clevs poderia criar, e o APK de teste do CI é assinado com chaves de debug que mudam a cada runner, então o login falharia no APK de teste.
- Pelo seletor, quem fala com o Drive é o app Google Drive (provedor de documentos do sistema). Não há login dentro do Karasu, nem projeto no Google Cloud, nem permissão nova no manifesto. O Drive envia o arquivo quando houver internet.
- Limite: o Drive não oferece pastas para ACTION_OPEN_DOCUMENT_TREE, então no Drive fica um arquivo só (sobrescrito). O histórico continua na pasta local de backups.

O que o Clevs precisa: só o app Google Drive instalado e com a conta conectada no celular.

Arquivos: `karasu/data/backup/DriveBackup.kt` (novo), `BackupPreferences` (três chaves de estado do app, fora dos backups, para um backup restaurado em outro celular não trazer um link sem permissão), `AppModule` (Koin), `BackupCreatorJob`, `BackupNotifier.showDriveBackupError`, `SettingsDataScreen.getDriveBackupGroup`.

Detalhes que valem conferir:
- A cópia abre o arquivo com "wt" (trunca), e só usa "w" se o provedor recusar "wt". Sem truncar, um backup menor deixaria o final do anterior e o arquivo ficaria corrompido.
- Uma falha na cópia nunca reprova o backup: o arquivo local existe. Ela vira uma notificação ("A cópia no Google Drive falhou") e a linha de estado nas configurações. SecurityException (permissão revogada, arquivo apagado no Drive) vira "O Karasu não consegue mais escrever no arquivo do Drive. Escolha o arquivo de novo."
- Escolher outro arquivo solta a permissão do anterior. "Parar" solta a permissão e mantém o arquivo no Drive.
- "Restaurar do Drive" passa pelo mesmo validador e pelo mesmo diálogo do restaurar comum.

## F2. Obras do mesmo autor ou do mesmo gênero

Sem configuração, é comportamento do app, como o Clevs pediu.

Antes: tocar no autor abria a barra flutuante de texto do sistema (ou, vindo de uma fonte, ia direto para a busca global sem perguntar). Tocar num gênero abria a mesma barra flutuante. Era fora do estilo Sumi e pouco claro.

Agora (`MangaDetailsController.showSearchMenu`):
- Tocar no autor abre o menu de tinta com: "Na biblioteca", "Em {fonte}", "Em todas as fontes" e "Copiar". Com mais de um nome (autor e artista diferentes, ou nomes separados por vírgula ou ponto e vírgula), cada nome vira um submenu "Obras de {nome}" com as mesmas opções.
- Tocar num gênero abre o menu de tinta com: "Na biblioteca", "Em {fonte}" e "Copiar" (busca global por gênero não faz sentido).
- Chip novo "Mesmo autor" na fileira de atalhos da série (quando há autor), que abre o mesmo menu a partir do chip.
- Segurar continua copiando. Tocar no título continua como antes.
- As telas de busca são as que já existiam (`FilteredLibraryController`, `BrowseSourceController` com a busca, `GlobalSearchController`, `searchWithGenre`).
- Cada entrada tem id próprio porque o cartão de tinta toca a entrada pelo id (`performIdentifierAction`); com ids repetidos tocaria a entrada errada.

Para conferir: o menu abre do ponto tocado no formato final desde o 1º quadro, como os outros menus de tinta; submenu troca no lugar; texto do autor some sob a tinta e volta ao fechar; ninguém fica sobreposto.

## C1. Gesto novo que não desliza durante os 100 ms de espera (observação da 22ª validação)

Repetiu? Não. Era uma observação teórica da 22ª validação, não uma falha vista.

Causa: `handleOnBackStarted` chamava `cancelBackSettle`, que descarta o estado pendente sem aplicar. Se o gesto novo não desliza nada (teclado aberto, seleção, busca aberta), as páginas ficavam onde o gesto anterior soltou.

Correção: `handleOnBackStarted` guarda o pendente antes de descartar e, se o gesto novo não desliza, aplica. Se desliza, segue como antes (o gesto novo pega as páginas de onde estão, A1 não muda).

## C2. Comentário desatualizado em color_ink_switch.xml

O comentário ainda dizia que a cor era aplicada no Theme.Base, que a R22 tirou. Agora diz de onde ela é lida.

## Para conferir

1. Configurações > Dados e armazenamento: grupo Google Drive no lugar certo, no estilo Sumi, textos sem corte.
2. Sem arquivo escolhido: só os dois itens de escolher arquivo. Com arquivo: as cinco linhas e o estado.
3. Menu de busca do autor (um nome e vários nomes), do gênero e do chip "Mesmo autor": abertura, submenu, fechamento, toque em cada entrada leva à tela certa.
4. Fileira de atalhos com o chip novo: alinhamento e rolagem.
5. C1: gesto de voltar sem deslizar logo depois de soltar um voltar que não saiu da página.
6. Regressão: os 6 pontos da 22ª validação.

Nota de compilação: sem SDK local. O CI do commit compila e roda os testes antes do pedido de validação.

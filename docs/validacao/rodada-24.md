# Rodada 24

Base: 6652839 (rodada 23). Esta parte cobre o que o agente de revisão de código da 23ª validação achou. O resto do relatório (regressão completa) entra quando chegar.

## D1. Submenu do autor cortado (visível)

Repetiu? Não é o mesmo erro de rodadas anteriores. Os menus de tinta com submenu existiam (ordenar, filtros), mas nenhum tinha um submenu mais longo que a lista de cima. A busca por autor da rodada 23 foi a primeira a ter isso.

Causa: em `InkPopupMenu.show`, ao abrir um submenu a janela fazia `window.update(window.width, min(card.measuredHeight, window.height))`. O `window.height` ali é a altura da lista de cima, então o submenu nunca passava dela. Com 2 nomes (2 linhas em cima, 4 no submenu) somiam "Em todas as fontes" e "Copiar"; com 3 nomes, "Copiar". O `min` vem do 8fc7ae3, quando os submenus eram sempre menores.

Correção: o submenu mede a própria altura, limitada ao mesmo teto da lista de cima (70 % da tela, depois disso rola). A janela é reposicionada a partir do botão (`update(anchor, x, y, w, h)`): aberta para cima, o y passa a ser `-altura nova`, então a borda de baixo continua no botão. Se o submenu mais alto passar a cair sob a barra de baixo, ele abre para cima, como a lista de cima faria com essa altura.

## D2. Subtítulo do arquivo do Drive piscando (visível)

Causa: o nome vinha de um `produceState` que começava em null a cada composição da tela, e o fallback era `Uri.lastPathSegment`, que para o Drive é o id cru do documento (longo, às vezes em duas linhas). Ao chegar o nome, o texto trocava e as linhas de baixo subiam.

Correção: o nome é salvo nas preferências quando o arquivo é escolhido (e atualizado a cada cópia, para pegar um arquivo renomeado no Drive). A tela lê o valor salvo na hora. Sem nome salvo mostra um texto fixo, "O arquivo escolhido no Drive". O id cru não aparece mais.

## Pontos menores do Drive

- Parar ou trocar de arquivo não zerava a última cópia: `set` e `clear` apagam também `lastDriveBackupTimestamp`.
- A falha do Drive no backup manual usava `ID_BACKUP_COMPLETE` e substituía "Backup criado" (perdia Compartilhar). Agora tem id próprio (`ID_BACKUP_DRIVE_ERROR`, -504), um construtor próprio (não mexe nas ações do compartilhado) e `BigTextStyle` para ler o motivo inteiro.
- Arquivo apagado no Drive dá `FileNotFoundException`, não `SecurityException`. Os dois viram "O Karasu não consegue mais escrever no arquivo do Drive. Escolha o arquivo de novo."
- "Usar um arquivo que já está no Drive" virava destino de escrita na hora. Num celular novo, o próximo backup automático podia sobrescrever o backup bom antes de restaurar. Agora o arquivo existente entra pausado: nada é escrito nele até restaurar (o botão Restaurar do diálogo chama `resume`) ou tocar em "Fazer backup no Drive agora". Ao escolher, o app já lê o arquivo e abre o diálogo de restaurar. A linha de estado explica a pausa.
- "Restaurar do Drive" não dava retorno enquanto validava: agora mostra "Lendo o backup do Drive" antes de abrir o diálogo.
- `DriveBackup.set` consulta o provedor (nome), então roda fora da thread principal.

## Código morto e comentários

- `onQuickAction` recebe o chip tocado (`anchor`). O chip "Mesmo autor" passa por ele como os outros, sem desvio no holder; o ramo `SAME_AUTHOR` deixou de ser morto.
- `showFloatingActionMode` agora só serve o título: saíram `isTag`, autor e artista diferentes, `authorText`, `artistText`, `isGlobalSearch`, os itens de autor e artista do menu do título e o menu `manga_details_tag.xml`.
- KDoc de `putBackIfStayed` atualizado com as rodadas 22 e 23.
- `color_ink_switch.xml`: o comentário dizia "a mesma para todo tema", mas há o valor claro e o valor de `values-night`.

## Para conferir

1. Submenu do autor com 2 e 3 nomes: todas as entradas visíveis, aberto para baixo e para cima (autor perto do pé da tela), borda de baixo no botão quando abre para cima, sem pulo.
2. Drive: subtítulo sem piscar ao abrir a tela e ao voltar a ela; trocar e parar zeram a última cópia.
3. Escolher arquivo existente: diálogo de restaurar abre; cancelar deixa a linha "Pausado"; restaurar ou fazer backup agora tira a pausa.
4. Falha do Drive não substitui "Backup criado".
5. Regressão: os pontos da 23ª validação e os 6 da 22ª.

Nota de compilação: sem SDK local. O CI do commit compila e roda os testes antes do pedido de validação.

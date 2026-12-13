# Rodada 17

Base: cd3fa6c (rodada 16, validação passou). Três pontos que o Clevs achou testando o APK no celular.

## 1. Leitor: título grande passando por baixo do botão de marcador

Repetiu? Não, é a primeira vez (as capturas da validação usam títulos curtos).

Causa (no código): `ReaderInkMenu.apply` adicionava à Toolbar primeiro a pill do título e depois o disco do marcador. A Toolbar mede as vistas próprias na ordem em que foram adicionadas, cada uma com o espaço que as anteriores já ocuparam. A pill era medida como se o disco não existisse, então um título longo ficava mais largo que o vão e era centralizada por cima do disco.

Correção: o disco é adicionado antes, e a pill ganhou 8dp de margem dos dois lados. A pill agora cabe entre o X e o marcador e corta o título com reticências.

Para conferir: um mangá de título longo, menu aberto, pill sem encostar no X nem no marcador.

## 2. Migração: folha "Dados a incluir na migração" abrindo fora do formato final

Repetiu? Sim, em parte. A regra "toda abertura segue o formato final desde o 1º quadro" (rodadas 7 e 8) foi aplicada em todas as folhas pelo `E2EBottomSheetDialog`, e esta folha usa a mesma classe. Por que a correção não chegou nela: o layout dela era diferente das outras. Era uma caixa transparente da altura inteira, com o painel arredondado 32dp abaixo do topo e o botão Migrar flutuando nesse vão. Além disso, o diálogo punha no quadro da folha um gradiente retangular (`bg_sheet_gradient`). A tinta cresce no contorno do quadro, então desenhava essa caixa (topo 32dp acima, gradiente atrás) e o painel de verdade só aparecia quando o conteúdo surgia. No print ainda se vê a faixa escura atrás do botão.

Correção: a folha virou um painel só, como as outras: raiz com `bottom_sheet_rounded_background`, sem o vão de 32dp, e o botão Migrar dentro do painel, na linha do título (sem sombra). O gradiente no quadro saiu, e o `bg_sheet_gradient.xml`, que só esta folha usava, foi apagado.

Para conferir: abrir Migração, Selecionar fontes, Migrar: a tinta deve ter a forma do painel desde o 1º quadro, sem faixa atrás do botão.

## 3. Mesclar fonte e voltar: as duas telas paradas meio transparentes uma sobre a outra

Repetiu? Não, é a primeira vez.

O que o print mostra: a busca de mesclar deslocada para a direita e a página do mangá deslocada para a esquerda, as duas pela metade da opacidade. É exatamente o estado que o gesto de voltar (voltar preditivo, Android 14+) deixa enquanto o dedo se move (`BackHandlerControllerInterface.handleOnBackProgressed`): a página de cima desliza e esmaece, a de baixo aparece.

Causa: o gesto desliza as páginas antes de saber o que soltar vai fazer. Ao soltar, o primeiro voltar fecha o campo de busca (`pressingBack` → `collapseActionView`). Na busca de mesclar aberta a partir de uma página de mangá que está na `SearchActivity` (o que acontece quando se abre o mangá tocando no título dentro do leitor), fechar o campo reenviava o voltar pelo dispatcher, no meio do voltar que fechou o campo, em vez de sair direto da busca. Quando esse caminho não chega a tirar a busca do topo, nada devolvia as páginas ao lugar.

Não consegui reproduzir o caminho exato aqui (preciso do aparelho ou da validação para o gesto preditivo). Por isso a correção tem duas partes:
- `MergeSearchController.onActionViewCollapse`: fechar o campo sai da busca de mesclar direto (`popCurrentController`), em qualquer activity, só se ela ainda estiver no topo.
- Rede de segurança em `MainActivity` (vale para qualquer tela): se, 100 ms depois de soltar o gesto, a mesma página continua no topo e ainda deslizada, ela volta ao lugar em 150 ms e a de baixo some de novo.

Para conferir: abrir o mangá pelo título no leitor, Mesclar, voltar com o gesto: deve voltar à página do mangá. Com o campo de busca aberto e o gesto voltar cancelado no meio, nada fica deslizado.

## Compilação

Não compilo localmente (sem Android SDK). O commit só foi reportado depois do CI ("Build app" e "Build test APK") passar.

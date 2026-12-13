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

## 4. Página do mangá, tema claro: autores e status ilegíveis sobre a capa

Repetiu? Não, é a primeira vez.

Causa: atrás do topo da página fica a capa borrada (alpha 0,72 no estilo novo) com um esmaecimento por cima (`gradient_shape`). Esse esmaecimento era transparente na metade de cima e só ficava opaco embaixo. A linha de autores e status (11sp, cor secundária) ficava na metade de cima, sobre a capa quase pura. No escuro passava, no claro não, dependendo da capa.

Correção: `MangaHeaderHolder.applyInkLayout` põe no fundo da capa um esmaecimento novo (`InkHeroScrim`) que segue o texto: transparente no alto, chega a 90% da cor da página 140dp acima da linha de autores e fica assim dali para baixo. Ele mede a posição da linha a cada desenho e redesenha quando ela muda. Vale para os dois temas e para todos os temas de cor.

Para conferir: tema claro, mangá com capa clara e colorida: autores e status legíveis; o alto da capa continua aparecendo.

## 5. Aparência: todos os temas de cor no estilo novo, com chave entre aparência nova e antiga

Pedido novo. Antes, o estilo novo vinha preso ao tema Washi/Sumi (`Theme.Tachiyomi.Sumi` levava `karasuInkStyle=true`, as fontes Mincho, os estilos de folhas, menus, pills e cartões). Os outros temas de cor só tinham a aparência antiga.

O que mudou:
- `Theme.Tachiyomi.Sumi` agora tem só as cores. Todo o resto virou uma camada separada, `ThemeOverlay.Karasu.Ink` (themes.xml), sem nenhuma cor própria: as cores que ela usa vêm do tema de baixo por `?attr` (o fundo das folhas é `?attr/colorPrimaryVariant`, snackbar é `?attr/colorOnBackground` sobre `?attr/background`, texto principal é a cor do texto do tema).
- `ThemeOverlay.Karasu.Ink.Neutrals`: os temas antigos não definem linha fina nem texto secundário e cairiam no cinza violeta padrão do Material, que fica estranho em verde, vermelho ou laranja. No estilo novo eles recebem tinta neutra: preto (claro) ou branco (escuro) com força fixa (linha 38%, linha fina 12/14%, texto secundário 70%). O Washi/Sumi mantém os dele.
- Preferência nova `karasu_ink_look` (padrão: ligada) e a chave "Aparência nova (tinta)" em Ajustes > Aparência, acima dos temas. Mudar a chave recria a tela.
- `ThemeUtil.applyKarasuLook` põe a camada por cima do tema escolhido. É chamada no `setThemeByPref` e no começo de `getThemeWithExtras` (cada `getTheme()`), antes do preto absoluto, que escolhe a variante pela camada (com a camada, o preto absoluto mantém os cartões elevados). Não faz nada se a chave está desligada ou a camada já está. Um `setTheme()` posterior com um tema de cor (o tema da splash, por exemplo) zera `karasuInkStyle`, porque `Theme.Base` define false, e a chamada seguinte põe a camada de novo. A WebView com preto absoluto também usa a variante certa.

Contraste conferido por script (cores dos XML, WCAG), no estilo novo, claro e escuro:
- texto sobre o cartão elevado: 8,6 a 16 em todos;
- texto secundário (neutro) sobre o cartão: 5,5 a 9,5 em todos (Washi 5,3, Sumi 6,4);
- texto sobre a pill cheia (cor de destaque): 3,1 a 21, menos Padrão escuro (2,9), o mesmo par dos botões na aparência antiga;
- cartão contra o fundo: Lima escuro tem as duas cores iguais, então o cartão aparece só pela linha fina (1,6); nos outros, 1,04 a 1,56 mais a linha fina, como o próprio Sumi (1,09).

Limite que não mudei: o destaque de alguns temas claros fica abaixo de 3:1 sobre o fundo (Lima 2,7, Safira 2,5, Yotsuba 3,2, Morango 3,5). Isso vale para os títulos de seção e textos em cor de destaque nas duas aparências, porque é a cor do próprio tema; mudar o destaque mudaria a identidade desses temas.

Atenção para a validação: o `SumiDarkScreens` (Robolectric) que monta as telas com `Theme_Tachiyomi_Sumi` vai perder o estilo novo, porque o tema agora só tem cores. Para manter as telas com tinta, aplicar `R.style.ThemeOverlay_Karasu_Ink` depois do `setTheme` (no Sumi não precisa do Neutrals). Para conferir outros temas, aplicar o tema de cor, depois `ThemeOverlay_Karasu_Ink` e `ThemeOverlay_Karasu_Ink_Neutrals`.

Para conferir: Ajustes > Aparência, chave ligada, trocar entre vários temas (Padrão, Lima, Morango, Lavanda, Drácula, Tako) no claro e no escuro: folhas, menus, pills, barra de baixo, cartões e títulos em Mincho em todos. Chave desligada: aparência antiga, inclusive com as cores Washi/Sumi.

## Compilação

Não compilo localmente (sem Android SDK). Cada commit desta rodada só foi reportado depois do CI ("Build app", "Build test APK", testes e prints) passar.

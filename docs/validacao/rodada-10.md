# Rodada 10 de validação: dois erros do teste manual do APK a5cb42a

Branch `feat/New-Design`. Clevs testou na mão o APK de teste (commit `a5cb42a`) e achou dois
erros novos. Este arquivo explica a causa de cada um, o que mudou e onde suspeitar se ainda
falhar. As pistas são pontos de partida, não certeza. Vale a animação montada; um quadro isolado
que ninguém percebe não reprova. Se o resultado da 9ª validação chegar, os itens dela entram
aqui também.

## 1. Monitoramento com um serviço só: o círculo do logo sai cortado acima do card

**Como aparece:** mangá sem rastreio, folha "Monitoramento" com uma linha só ("Adicionar
monitoramento"). O círculo do logo do serviço fica com a metade de cima fora do card, cortado.

**Causa:** em `TrackHolder.inkLogo` (commit `d05fe3c`, rodada "monitores centralizados") a linha
sem rastreio ancorava o fundo do disco em `status_container`. Só que `status_container` está no
`track_group`, que fica `GONE` quando não há rastreio (só o botão `add_tracking` aparece). No
`ConstraintLayout` uma view `GONE` vira um ponto no topo do pai, então o disco de 44dp ficava
preso entre o topo do card e o topo do card: centrado em y = 0, metade acima da borda. Não tem a
ver com haver um ou vários serviços; toda linha sem rastreio tinha o erro. Com um serviço só ela
é a única linha, por isso ficou à vista.

**Comparação com rodadas anteriores:** é um efeito colateral da correção dos "monitores
descentralizados" (`d05fe3c`). Aquela correção valia para a linha com rastreio, onde
`status_container` está visível, e foi aplicada igual na linha sem rastreio, que nenhum teste de
tela cobria.

**Mudança:** linha sem rastreio ancora o disco no próprio card (`PARENT_ID` em cima e embaixo),
com 8dp de margem acima e abaixo, então o card cresce para caber o disco inteiro e o botão
"Adicionar monitoramento" fica centrado ao lado. Linha com rastreio não muda.

**Onde suspeitar:** `TrackHolder.inkLogo` (`ui/manga/track/TrackHolder.kt`) e o
`add_tracking` em `res/layout/track_item.xml`. Conferir com um mangá sem rastreio e um serviço
logado, e também com dois serviços (um rastreado, outro não).

## 2. Pílula Extensões/Migração em Navegar perde a ligação com a barra depois de abrir e fechar

**Como aparece:** ao entrar em Navegar a pílula das abas sai da barra de baixo por um pescoço de
tinta. Depois de abrir a folha de extensões e fechar, a pílula volta solta, sem pescoço, e a
barra fica fechada embaixo dela.

**Causa:** `InkGooView` tem um estado `parted` (o pescoço rompeu). Abrindo a folha, a pílula sobe
com ela, o pescoço afina até romper e `parted` vira `true`. Para juntar de novo, a regra era
`gap <= reach * 0.5f` (o vão até a barra menor que metade do alcance). A pílula de Navegar foi
posta de propósito mais longe da barra (rodada `30ca121`: `INK_NECK_ROOM` de 10dp no
`peekHeight` e o card 8dp acima do fundo das abas), para o pescoço aparecer. Medindo no print do
Clevs: corpo da pílula com cerca de 116px de altura, alcance 0,75 x 116 = 87px, metade 43px; o vão
em repouso é cerca de 54px. Então em repouso o vão fica sempre acima da metade do alcance e a
pílula nunca mais junta. Na primeira vez funciona porque começa com `parted = false` e o pescoço
existe até o vão chegar ao alcance inteiro.

**Comparação com rodadas anteriores:** a regra de juntar veio com a reescrita da tinta
(`9641ab6`). O comentário dela dizia "junta quando volta a metade da distância em que rompeu",
mas o código usava metade do alcance, que é outra coisa. Na biblioteca a gota fica colada na
barra (vão perto de zero), por isso lá nunca apareceu. A mesma falha valia para a barra que some
ao rolar a lista em Navegar: a pílula soltava e não juntava mais quando a barra voltava.
Nenhum teste fazia abrir, fechar e parar; os testes de quadros só olham a abertura.

**Mudança:**
- Regra nova em `InkBlend.rejoins` (`util/view/ink/InkGeometry.kt`), testada na JVM. Em
  movimento continua igual (só junta dentro de metade do alcance, sem piscar no limite). Parada
  (mesmo corpo e mesma barra que o quadro anterior), junta em qualquer ponto até 95% do alcance,
  desde que 2dp mais perto do que o vão em que rompeu por drenagem. Essa folga impede o ciclo de
  romper e juntar a cada quadro se a pílula parar exatamente onde rompeu.
- `InkGooView.compute` guarda o fundo do corpo e a barra do quadro anterior para saber se está
  parada, e `drainedAt` guarda o vão em que rompeu (rompido por barra saindo ou por sair de cima
  da barra conta como "sem limite").
- Ao juntar, o pescoço volta crescendo a partir de um fio (`rejoin`, animação que já existia).
- Teste novo em `InkGeometryTest`: pílula do tamanho da de Navegar, em repouso acima da metade do
  alcance; sobe até romper, desce sem juntar no meio do caminho, junta parada e o contorno fica
  ligado; parada onde rompeu, não junta.

**Onde suspeitar:** se ainda voltar solta, ver se `compute` roda pelo menos um quadro com a
pílula já parada depois do `STATE_COLLAPSED` (o `setBottomSheetTabs(0f)` chama `invalidate` no
`InkGooView`, o que dispara o `OnPreDrawListener`). Se o vão de repouso no aparelho passar de 95%
do alcance, o pescoço inicial também quase não existe; aí o ajuste é em `INK_NECK_ROOM`
(`BrowseController`, perto da linha 940) ou no recorte de 8dp do card em `setUpInkSheet`.

## O que validar

1. Mangá sem rastreio, um serviço logado: abrir "Monitoramento". O disco do logo inteiro dentro
   do card, centrado na linha, com o texto ao lado.
2. Mesmo com dois serviços e um rastreado: as duas linhas certas.
3. Navegar: pílula ligada à barra ao entrar; abrir a folha, fechar; a pílula volta e o pescoço
   cresce de novo até a barra. Repetir duas ou três vezes.
4. Navegar: rolar a lista até a barra sumir e voltar; o pescoço volta junto.
5. Biblioteca: a gota das categorias continua como antes (ligada, solta ao arrastar, volta).

## Ainda aberto da rodada 9

- Teste `menu` do `InkOpeningFramesTest` (falha no quadro 0 no CI); os PNGs em
  `app/build/ink-frames/menu/f00.png` e `f01.png` dizem se é o desenho ou o teste.
- Distância título e subtítulo (68 contra 61px) e selos 8 a 9px além da margem: sem saber as
  telas, não mexi. Se a validação apontar as telas, entram na próxima.

# Rodada 10 de validação: dois erros do teste manual do APK a5cb42a e Navegar do design A

Branch `feat/New-Design`. Clevs testou na mão o APK de teste (commit `a5cb42a`) e achou dois
erros novos, pediu Navegar igual ao design decidido e mandou pontos do leitor. Este arquivo explica a causa de cada um, o que mudou e onde suspeitar se ainda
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

## 3. Navegar como no quadro "Navegar A · Sumi" do design decidido

**Por que não entrou.** O design está no artefato de canvas (quadro `project/Navegar-A.dc.html`).
Na galeria de aprovação, Navegar ficou marcada "mudar" com a nota "Gosto mais do jeito que tava
hoje igual o plano do design a". Eu li como "manter como está hoje" e anotei Navegar, Extensões e
Migração como "manter". O pedido era o contrário: igual ao plano do design A. Por isso faltaram o
status das fontes e a organização da tela. Extensões e Migração seguem como estão, com a pílula e
a tinta líquida (confirmado por Clevs).

**O que mudou.**

- Status das fontes com checagem real (`ui/source/SourceStatus.kt`). Um GET ao endereço do site de
  cada fonte, com os cabeçalhos da própria fonte; só a linha de status é lida, nunca a página. No
  máximo 4 ao mesmo tempo, e cada fonte de novo só depois de 10 minutos. O resolvedor de
  Cloudflare do app fica de fora, então a checagem nunca abre WebView escondida. Regras
  (`SourceStatusRules.classify`, com teste `SourceStatusRulesTest`):
  - sem resposta (sem endereço, sem conexão, tempo esgotado) ou erro 5xx: **fora** (cinza);
  - desafio do Cloudflare (403/503 com `server: cloudflare` ou `cf-mitigated: challenge`): o site
    respondeu, então **no ar**; o app passa pelo desafio quando a fonte é aberta;
  - 429 ou resposta acima de 2,5 s: **lenta** (âmbar);
  - qualquer outra resposta, 404 na raiz incluso: **no ar** (verde).
  Fonte local, Recomendações, Lançamentos e fontes sem endereço válido ficam sem ponto, em vez de
  um ponto errado. O ponto fica no canto superior esquerdo do card (o alfinete segue à direita).
- Uma seção só, "Suas fontes", com a legenda "● no ar ● lenta ● fora" na ponta do título
  (`LangHolder`). Ordem: fixadas primeiro (anel no acento), depois por nome. Sem seções por
  idioma e sem "Usada por último"; quando há mais de um idioma, o nome leva o idioma.
- Barra de busca: "Buscar em todas as fontes" e, na ponta, a contagem "N fontes" (plural certo;
  `FloatingToolbar.countText`, vindo de `getSearchCount()` do controller). A contagem some
  quando a busca abre e nas outras telas.
- Buscas recentes como pílulas contornadas logo abaixo da barra (`InkRecentSearches`). Toque
  busca de novo, toque longo tira da fila. Guarda as 8 últimas buscas globais.
- Card "Extensões com atualização" com contagem, nomes e o botão "Atualizar" que agora atualiza
  todas de verdade (`ExtensionBottomSheet.updateAllFromCard`, o mesmo caminho do "Atualizar
  tudo" da lista, com o mesmo aviso da primeira vez). Abre a folha junto, para seguir os
  downloads. Tocar no card só abre a lista.
- Título da tela: segue "Navegar", o nome da aba; "Procurar" era só o rótulo do quadro.
- Ordem do topo: buscas recentes, card de atualizações, "Para você" (Recomendações e Lançamentos),
  "Suas fontes". Os dois primeiros são cabeçalhos que entram no topo; quando um aparece ou some,
  os dois saem e voltam na ordem (`refreshInkUpdates`).

**Onde suspeitar.** Ponto nunca aparece: `SourceStatusChecker.check` só é chamado em
`setSources`; ver se a fonte é `HttpSource` e se o `baseUrl` é válido. Contagem fora do lugar ou
presa em outra tela: `MainActivity.setFloatingToolbar` e `onTitleChanged` (`countText =
searchCount`). Legenda cortada em tela estreita: `LangHolder.legend()`.

## 4. Leitor: número da página cortado na barra de baixo

**Causa.** A pílula de baixo (`ReaderNavView`, um ConstraintLayout) centra a coluna "página N de
M" + trilho e centra as setas. Como o rótulo fica em cima do trilho, o trilho ficava abaixo das
setas. A correção da 2ª validação (`94370b4`) subia a coluna inteira (`translationY`) até o meio
do trilho encontrar o meio das setas. Isso empurra a coluna metade da altura do rótulo para
cima: com o número em Mincho 18sp (mais alto que o resto em 13sp), a coluna sobe uns 12dp e o
topo do rótulo passa uns 6dp da borda interna da pílula, que corta o desenho. Daí o "1" cortado
e o texto colado no topo.

**O que mudou** (`ReaderInkMenu.styleBottomPill`). A coluna não se move mais. Quem desce são as
setas e os pincéis de carregamento que ficam no lugar delas, até o meio do trilho. O rótulo fica
inteiro dentro da pílula e o trilho continua alinhado com as setas.

**Onde suspeitar.** Se o rótulo ainda tocar a borda: a altura da pílula vem da coluna (rótulo +
24dp do trilho) mais 6dp de padding em cima e embaixo; ver se algo volta a mexer em
`readerSeekbar.translationY`.

## 5. Leitor: ícone dos ajustes de leitura no lugar de "Aa"

"Aa" lê como tamanho de texto, e esse botão abre modo de leitura, layout, cores e escala. Escolhi
o ícone de ajustes (`ic_tune_24dp`, os controles deslizantes), 18dp no mesmo chip redondo de
"Auto" e "Traduzir". É o mesmo desenho que o app usa para ajustes e filtros, então encaixa no
design. A descrição para leitor de tela segue "Ajustes de leitura".

## 6. Aviso do LeakCanary com o leitor aberto

"Found 1 retained objects" quer dizer que um objeto que o LeakCanary vigia (uma Activity, uma
view raiz de diálogo ou menu, um ViewModel) ainda estava na memória 5s depois de ser
descartado. Com o app aberto, ele só analisa a memória quando junta 5; um só ainda não prova
vazamento: pode ser algo que solta logo depois, ou um vazamento conhecido do Android ou do
fabricante. Revisei o leitor e a tinta atrás de referências que durem mais que a tela: nenhum
objeto global (`InkReveal`, `InkPopupMenu`, `InkShapes`, `SourceStatusChecker`) guarda view ou
Activity; o `ReaderInkMenu` só põe ouvintes nas views da própria janela, que morrem com ela. Não
achei causa no código. Para saber de verdade: tocar na notificação, o LeakCanary analisa a
memória e mostra o caminho do objeto retido; um print desse caminho mostra onde está.

## 7. Leitor: barra de baixo menor e tinta nas pílulas

**Por que era grande.** O `Slider` do Material guarda uma altura de toque (48dp ou mais) seja qual
for a altura que o layout pede; os 24dp pedidos em `styleBottomPill` não valiam. O trilho fino
fica no meio dessa altura, com espaço vazio em cima e embaixo. Somando o rótulo, os 6dp de
padding e as setas de 40dp, a pílula passava de 90dp.

**O que mudou** (`ReaderInkMenu.styleBottomPill`). Margens negativas no slider, medidas depois do
layout pela altura real dele: o vazio de cima fica sob o rótulo e o de baixo passa do pé da
coluna, então a pílula embrulha só o rótulo e o trilho (9dp entre o meio do trilho e cada
borda). Rótulo 12sp com o número em 15sp (era 13 e 18), padding 4dp, setas 36dp. A área de
toque do slider continua do tamanho inteiro; o rótulo fica por cima dela e pega os próprios
toques, para um toque em "página N de M" não pular a página. As setas descem até o meio do
trilho como no item 4.

**Tinta nas pílulas: sim, só ao ligar e desligar.** Auto e Traduzir, quando ligam, recebem a
tinta do acento: uma gota na borda de onde fica o ícone se espalha até cobrir a pílula, sempre
dentro do contorno final dela (nada quadrado), e a linha fina do acento aparece junto; ao
desligar, a tinta volta. 320ms. Não pus tinta no aparecer e sumir do menu: ele abre e fecha a
cada toque na página durante a leitura, e uma animação de tinta ali, três vezes, pesaria na
leitura; as pílulas seguem a pílula de baixo no fade, como já faziam. O botão de ajustes não
liga nem desliga, então não tem estado para a tinta.

**Onde suspeitar.** Pílula ainda alta: ver as margens do slider no `addOnLayoutChangeListener`
(se o slider medir diferente, a conta usa a altura real). Tinta que não aparece: `InkChipFill`
só anima quando a pílula está visível; fora disso o estado é posto direto.

## O que validar

1. Mangá sem rastreio, um serviço logado: abrir "Monitoramento". O disco do logo inteiro dentro
   do card, centrado na linha, com o texto ao lado.
2. Mesmo com dois serviços e um rastreado: as duas linhas certas.
3. Navegar: pílula ligada à barra ao entrar; abrir a folha, fechar; a pílula volta e o pescoço
   cresce de novo até a barra. Repetir duas ou três vezes.
4. Navegar: rolar a lista até a barra sumir e voltar; o pescoço volta junto.
5. Biblioteca: a gota das categorias continua como antes (ligada, solta ao arrastar, volta).
6. Navegar: barra com "Buscar em todas as fontes" e "N fontes" na ponta; a contagem some ao
   abrir a busca e ao trocar de aba.
7. Navegar: fazer uma busca global e voltar: a busca aparece como pílula; tocar busca de novo;
   toque longo tira.
8. Navegar: seção "Suas fontes" com a legenda; fixadas primeiro; pontos aparecem aos poucos,
   verde, âmbar ou cinza, e fonte local sem ponto.
9. Leitor: abrir o menu; "página N de M" inteiro dentro da pílula, número sem corte, setas na
   altura do trilho. Trocar de capítulo (os pincéis no lugar das setas) e ver o mesmo.
10. Leitor: pílula de baixo baixa (rótulo e trilho, sem vazio grande); arrastar o trilho funciona
    na altura toda; tocar no rótulo não muda a página. Ligar e desligar Auto e Traduzir: a tinta
    enche e esvazia dentro da pílula, sem canto quadrado.
11. Leitor: o chip de ajustes mostra o ícone de controles deslizantes e abre os ajustes.
12. Com extensão para atualizar: card com contagem e nomes; "Atualizar" abre a lista e começa os
   downloads; tocar no card só abre a lista.

## Ainda aberto da rodada 9

- Teste `menu` do `InkOpeningFramesTest` (falha no quadro 0 no CI); os PNGs em
  `app/build/ink-frames/menu/f00.png` e `f01.png` dizem se é o desenho ou o teste.
- Distância título e subtítulo (68 contra 61px) e selos 8 a 9px além da margem: sem saber as
  telas, não mexi. Se a validação apontar as telas, entram na próxima.

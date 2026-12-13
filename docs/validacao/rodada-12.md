# Rodada 12: falhas das validações 9, 10 e 11 e pedidos do Clevs

Base: c130eb5 (rodada 11, ainda na fila de validação). Tudo abaixo entra junto com ela.
As pistas da validação foram conferidas no código antes de mexer; onde a causa real não era a
apontada, está dito.

## 1. Gaveta da biblioteca: entalhes q01 a q15 e salto no fim (R6, R7, R8, R10)

**Causa de verdade:** a mesma do teste do menu. `InkReveal.animate` (linha 186) troca o fundo da
view por uma cópia sem o fio (`hairline = true`), feita com
`constantState?.newDrawable(view.resources)`. O fundo da gaveta é um `GradientDrawable()` criado
em código (`FilterBottomSheet.inkShape`), que guarda densidade 160; `newDrawable(res)` reescala o
raio para a densidade da tela. A 440 dpi os cantos de 28dp (77px) viravam ~212px. Durante toda a
abertura o papel da gaveta ficava com cantos enormes, mais curvos que a tinta (que recorta com o
raio certo): nas duas bordas aparecia o conteúdo sem papel atrás (o "L" de "Lua", o ícone do
livro sobre "Unre…") e os cantos redondos da barra por baixo, que é o entalhe. No `onEnd` o fundo
original volta de uma vez: o salto do fim.

**Por que repetiu:** a cópia entrou no 6ca460f, a rodada da 6ª validação, que é quando o entalhe
apareceu. Na rodada 9 mexi em `InkReveals.sheetFrom`, que a gaveta nem usa (ela usa
`InkReveal.sheet`), e na pista desta validação (cantos da barra por baixo da tinta) a barra
estava certa: o `draw` da gaveta já cobre os cantos até `top + into` enquanto `join` sobe. O que
não cobria era o papel reescalado. Errei a causa duas vezes porque olhei a forma da tinta, que
sempre esteve certa, e não o fundo que ela recorta.

**Correção:** `newDrawable()` sem `resources` (InkReveal.kt:186). A cópia sai com o mesmo raio,
seja o fundo do XML ou do código. É a única chamada assim no app
(`ControllerExtensions.kt:476` já usa `newDrawable()`).

**Confirmado pelo print do Clevs no aparelho (17h24):** durante a abertura o fio do contorno já
estava no formato final, com cantos de 28dp, mas o preenchimento subia como uma cúpula e deixava
os dois cantos de cima vazios até o fim. O fio é desenhado pelo `HairlineOverlay` com a forma da
tinta (certa); o preenchimento é o papel copiado com o raio ×2,75 (errado). São a mesma falha que
a validação viu como entalhe: uma correção só resolve as duas. O APK que ele testou é anterior a
esta rodada.

**Conferir:** q01 a q15 da gaveta sem entalhe e sem conteúdo fora do papel; o papel enche os
cantos de cima desde o q01, junto com o fio; `-end` igual ao q15.

## 2. Teste `menu` do InkOpeningFramesTest (f0, desde a rodada 9)

Mesma causa e mesma correção do item 1, como a validação mostrou. No app os menus usam o fundo do
XML e não tinham o defeito; a gaveta da biblioteca tinha. O teste deve passar agora (6 de 6).

## 3. Pill Extensões/Migração não religa à barra (R10)

**Causa (confirmada no código):** em repouso a pill só religa se `still` for verdadeiro, e isso
pede dois `compute` seguidos no mesmo lugar. `compute` só roda no `OnPreDraw`; o `invalidate()`
feito ali cai no quadro que já está sendo desenhado e não agenda outro. Quando o último movimento
para, ninguém mais desenha, e a pill fica solta para sempre.

**Correção:** `InkGooView` guarda `awaitingRest` (solta e mexeu desde o quadro anterior) e, nesse
caso, o pré-desenho pede mais um quadro com `postInvalidateOnAnimation()`. No quadro seguinte
`still` é verdadeiro: religa se estiver no alcance, e para de pedir quadros. Nunca vira laço:
parada, `awaitingRest` fica falso.

**Conferir:** a mesma simulação da validação (subir a folha até romper e descer; barra sai e
volta): a pill religa em até um quadro depois de parar.

## 4. Degrau no pé da pill de abas em Navegar (R8, R10)

**Causa:** a rodada 9 acertou a altura do fio da tinta (`lineBase` no centro do traço da barra),
mas sobrou outra coisa. A barra é desenhada por cima do `InkGooView`, e a abertura que apaga o fio
da barra (`InkNavPill.opening`, desenhada da cor do papel de `y - 0,5` a `y + 1,5 traço`) ia de pé
a pé. Perto do pé o fio do pescoço corre quase reto sobre o fio da barra, então a abertura apagava
também esse começo do fio do pescoço. O que sobrava era o fio do pescoço aparecendo só quando já
tinha subido acima da abertura (y2450, 1px), e o fio da barra parando no pé (y2451–2453): o
degrau, com espessura e brilho diferentes.

**Primeira correção (61beff8), trocada:** `InkBlend.risenAt` fazia a barra manter o próprio fio
até onde o pescoço já subiu um traço, e só abrir dali para dentro. Revendo o desenho depois dos
prints do Clevs (pill-extensoes.jpg e pill-migracao.jpg, tirados às 17h32 com um APK de antes da
rodada 12: o APK de 7104d7d saiu às 17h33), isso ainda deixava um toco: entre o pé e o ponto
calculado, o fio da barra continuava por dentro do pescoço, colado por baixo da curva, e acabava
de repente onde a abertura começava. Ali a linha passava de 4px (fio da barra + fio do pescoço) a
2px num degrau por baixo. Menor que o de antes, mas ainda um degrau, e com a mesma origem: duas
linhas diferentes tentando parecer uma.

**Correção (esta rodada):** uma linha só, desenhada do mesmo caminho. A abertura volta a ir de pé a
pé, e a barra desenha por cima da própria costura o trecho do fio do pescoço que a costura cobre
(`InkNavPill.setOpeningLine`, recortado à faixa da costura e à abertura). O caminho é o
`linePath` do `InkGooView`, levado para as coordenadas da barra, com a mesma `Paint` (mesma
espessura, cor e alfa). No pé, o fio do pescoço começa no centro do traço da barra (`lineBase`,
rodada 9) e sai na horizontal, então o fio da barra e o do pescoço se encontram como uma curva
contínua, com a mesma largura. `risenAt` saiu do código. O teste novo em `InkGeometryTest`
confere, com e sem drenagem e em quatro alturas, que o fio do pescoço começa e termina sobre a
base e sai dela na horizontal, sem dobrar para trás. Vale também para a pill de categorias da
biblioteca, que usa a mesma view.

## 5. Selos fora da margem (01-library, library-horizontal-tabs)

**Causa:** o `include` do selo em `manga_grid_item.xml` fica a 3dp da borda do item, e o card da
capa a 6dp. O selo ficava 3dp (8px) para fora da capa, e com a capa encostada na margem da página,
para fora da margem. Na lista (02-library-display) o selo fica dentro da linha, por isso estava
certo.

**Decisão:** no Sumi o selo é um carimbo na capa, dentro do canto: 10dp do início e do topo do
item (4dp dentro da capa). Fora do Sumi fica como era.

## 6. Ícone de Stats com a dobra fechada (R6 a R10)

**Causa:** qualquer dobra desenhada dentro do canto (triângulo de 5 ou 6 de 24 com traço 2 ou
1,75) tem três traços que, a 18dp, deixam menos de 2px de espaço entre si: fecha e vira um
triângulo cheio. Mexer na medida não resolve, só muda o quanto fecha.

**Correção:** o canto da página agora é cortado na diagonal, sem dobra por dentro, e ganhou uma
linha curta de título acima das duas linhas de texto. Não há parte de dentro para fechar.

## 7. Onboarding: nenhuma prévia cortada para mostrar que rola

**Causa:** com espaço fixo de 16dp entre prévias de 110dp, numa tela de 430dp três prévias
terminavam 1dp antes da borda e a quarta não aparecia.

**Correção:** o espaço entre prévias é escolhido pela largura real da linha (12 a 20dp), para que
de 28dp a 60% da próxima prévia apareça. Se nenhum espaço servir, volta aos 16dp.

## 8. "0 fontes" com a Fonte local na lista

**Decisão:** a contagem continua sem a fonte local (a busca de Navegar não passa por ela), mas
com zero fontes a contagem some da barra. Assim não aparece "0 fontes" com uma fonte na tela.

## 9. Título ao subtítulo (ReleaseCalendarController 74px, KoreaderFilterController 98px)

Não mexi e preciso de um dado. As duas telas usam a barra grande do Sumi; a do KOReader tem o
mesmo esquema da tela de Fontes quebradas (explicação como primeiro item, 8dp em cima). Sem saber
qual elemento a validação mede como subtítulo nem qual é a medida certa (nas rodadas 9 e 10 foram
61 e 68px em telas sem nome), mexer às cegas pode quebrar as que estão certas.

**Pedido à validação:** dizer qual texto é o subtítulo em cada uma e qual tela serve de
referência, com a medida dela. Entra na rodada seguinte.

## 10. Biblioteca: com o menu todo aberto, o swipe para baixo não move nada (validação da R11)

**Causa (confirmada no código):** o `InkGooView` da biblioteca era filho do `libraryLayout` (um
CoordinatorLayout) logo depois da `FilterBottomSheet`, do tamanho da tela, para desenhar por cima
dela. O `BottomSheetBehavior` arrasta pela `ViewDragHelper`, e `findTopChildUnder` escolhe o filho
mais alto na ordem dos filhos cujos limites contêm o dedo, sem olhar visibilidade nem se ele aceita
toque. Com a tinta depois da gaveta, era sempre a tinta que ele achava; `tryCaptureView` recusa
qualquer view que não seja a gaveta, então o arrasto nunca começava. Em Navegar a tinta fica antes
da folha, e lá o arrasto funciona.

**Por que a rodada 11 não resolveu:** a R11 mudou o que acontece quando a gaveta é arrastada a
partir de aberta (`draggedFromOpen` → esconder). Esse código está certo, mas nunca rodava: o
arrasto nem começava. O problema era antes, na escolha de qual view o dedo pega.

**Correção:** a tinta passa para antes da gaveta na ordem dos filhos (a `ViewDragHelper` agora acha
a gaveta) e desenha por cima dela pelo Z (`translationZ` de 8dp, acima dos 7dp que a gaveta tem no
layout padrão; no Sumi ela é plana). O seletor de categorias (`category_hopper_frame`) recebe o
mesmo Z e continua depois da tinta, então segue desenhado por cima dela. Nenhum dos dois tem
contorno, então não ganham sombra. O seletor continua depois da gaveta na ordem, mas os limites
dele são do tamanho do próprio seletor, presos no topo (`gravity top`, movido por `translationY`):
não cobrem a gaveta aberta. Os snackbars (15dp) continuam acima de tudo.

## 11. Navegar: na volta de uma fonte a pill Extensões/Migração fica sem tinta (validação da R11)

**Causa:** a tinta só lê onde estão a pill e a barra num `OnPreDrawListener`, e só redesenha
quando alguma coisa pede um quadro. Na volta, a última leitura caiu no meio da transição
(`lastBottom` 2473 contra 2382 da posição final). Depois disso a posição final foi assentada sem
que outro quadro passasse pela tinta: por exemplo pelo pré-desenho do próprio CoordinatorLayout,
que posiciona a folha depois que a tinta já leu. A tinta ficou desenhada onde estava no meio do
caminho: 91px abaixo do texto, enfiada na barra (o "calombo") e com o texto solto.

**Mesma família do "não religa" da rodada 10:** lá era a pill parada, que só sabe que parou numa
segunda leitura no mesmo lugar, e nada pedia essa segunda leitura. A R12 (61beff8) resolveu só esse
caso (`awaitingRest`, quando rompida e em movimento). Aqui a tinta não estava rompida, então aquela
correção não cobria.

**Correção de base (uma para todas as telas):**
- No pré-desenho, sempre que o que a tinta leu mudou, ela pede mais um quadro
  (`postInvalidateOnAnimation`) e lê de novo. Só para quando duas leituras seguidas batem. Isso
  substitui o `awaitingRest` da R12, que era um caso particular disso.
- Um `OnDrawListener` relê as entradas (pill, folha, barra, presença e a posição da própria
  tinta) depois de todos os pré-desenhos do quadro. Se mudaram depois da leitura, pede mais um
  quadro. Cobre o que se move depois que a tinta leu, num quadro que não volta a passar por ela.
- Vale para Navegar, para a pill de categorias da biblioteca (religar e gaveta) e para qualquer
  outra tinta que use o `InkGooView`.

## 12. Pill Extensões/Migração sem estado de selecionado (pedido do Clevs)

O Clevs pediu: como tocar já abre a tela daquela opção, e a troca de aba fica em cima dessa tela,
a pill não precisa de ponto vermelho, fonte maior nem troca de cor. Os dois itens ficam iguais.

**O que mudou:** `applyInkWordTabs(plain = true)`: as duas palavras na mesma fonte (sem serifa) e
no mesmo tamanho (14sp), escolhida ou não, então nada pula ao tocar. `setInkTabsChosen(0..1)` diz
quanto a escolha aparece: 0 na pill (mesma cor, sem ponto), e sobe com a abertura da folha
(`progress * 2`), quando as abas no topo da folha aberta passam a mostrar qual está escolhida, pela
cor e pelo ponto. Antes, as cores e o ponto não respeitavam a abertura: o ponto ignorava o tint e
as palavras são views próprias, que não recebem `setTabTextColors`.

**Pill menor (liberado pelo Clevs):** entra 84dp de cada lado (era 72dp) e começa 6dp abaixo do
topo da fileira de abas (era 2dp). A base continua no mesmo lugar, então o pescoço e a junção com
a barra não mudam. O texto fica centrado na pill (`paddingBottom` de 4dp nas abas simples). O toque
continua na fileira inteira de 48dp.

**Onde mais:** a outra lista de abas com palavras (`TabbedBottomSheet`, abas roláveis dentro de
folhas) fica como estava: lá as abas são a própria troca de página, e mostrar a escolhida é o que
elas fazem. Não há outra pill de abas que abre tela ao tocar.

## 13. Fim da curva da pill parecendo quebrado (pedido do Clevs)

É o item 4 desta rodada, no aparelho. A causa e a correção nova estão lá: a barra agora desenha o
trecho do fio do pescoço que a costura dela cobria, do mesmo caminho e com a mesma espessura, e a
junção é uma curva contínua de uma linha só.

## 14. Teste `menu` do InkOpeningFramesTest agora em f3 (CI do 7104d7d)

Depois da correção do f0 (item 2), o mesmo teste parou no f3: "square corner at (1116,572) of
ink 736,484..1126,582, radius 49, card 468,484..1128,1364". Não é a mesma falha voltando: o teste
para no primeiro quadro que reprova, então o f3 nunca tinha sido medido antes.

Causa, no próprio teste: ele só contava como tinta o pixel perto da cor do papel ou da cor do
conteúdo. No f3 o menu já cresceu do canto, mas o conteúdo ainda está aparecendo (alfa uns 35%),
então quase todo o miolo é uma mistura das duas cores e não contava. Sobravam só as duas faixas
de papel puro, o respiro de 8dp no topo (y 484..505) e à direita (x 1106..1126). A caixa medida
saiu dessas faixas: a base 582 é só onde a faixa da direita encontra a curva do canto de baixo de
um retângulo bem maior (a semente de 40dp, uns 110px, raio uns 55px). O ponto testado (1116,572)
cai em cima dessa curva real, onde o pixel de borda conta como tinta. O canto do menu está
redondo; o que estava errado era a caixa.

Correção: `isInk` conta também a cor na linha entre o papel e o conteúdo (o conteúdo no meio do
fade, com tolerância de 12 em volta da mistura). A caixa passa a ser a silhueta inteira. As
checagens continuam iguais e estritas: nada de tinta fora do card, cantos da caixa têm de ser
fundo, e qualquer cor que não seja papel, conteúdo ou mistura dos dois segue fora. Nenhum teste
desligado nem afrouxado.

## Só num quadro isolado

f1 q01 (logo recortado) e f1 q02 (incógnito cortado): os dois estão nos cantos do card durante a
abertura. Se o card usar um fundo criado em código com fio, era a mesma cópia reescalada do item 1;
conferir se sumiram. f7 (dobra com o fio fechando de q00 a q06) não tem relação; não mexido.

## Checklist para a validação

1. InkOpeningFramesTest 6 de 6 (menu f0 e f3, ver o item 14).
2. Gaveta da biblioteca q01 a q15 sem entalhe e sem salto no `-end`.
3. Pill de Navegar religa depois de romper (folha e barra), em até um quadro parada.
4. Pé da pill de abas em Navegar: um fio só, sem degrau, dos dois lados; mesmo na pill de
   categorias da biblioteca (ver o item 14).
5. Selos dentro da capa em 01-library e library-horizontal-tabs.
6. Ícone de Stats legível a 18dp.
7. Onboarding: parte da próxima prévia aparece nas duas linhas.
8. Navegar só com a fonte local: sem "0 fontes" na barra.
9. Itens da rodada 11 (status pela API, card abre em Popular, erro legível, tinta no Tentar
   novamente, swipe fecha o menu).
10. Item 9 desta rodada: responder qual é o subtítulo e a referência.
11. Biblioteca: com o menu todo aberto, o swipe para baixo fecha (e a tinta segue por cima da
    gaveta, com o seletor por cima da tinta).
12. Navegar: abrir uma fonte e voltar; a pill Extensões/Migração volta com a tinta ligada à barra,
    sem calombo, em até dois quadros parada.
13. Pill Extensões/Migração: as duas palavras iguais (mesma fonte, tamanho e cor, sem ponto);
    abrindo a folha, a escolhida aparece aos poucos no topo. Pill um pouco menor.
14. Junção da pill com a barra (Navegar e biblioteca): um fio só, mesma espessura, curva contínua,
    sem toco do fio da barra por dentro do pescoço.

## Ainda aberto

- Print do LeakCanary pedido ao Clevs.
- Item 9 (título ao subtítulo), à espera da resposta da validação.

# Rodada 12: falhas das validações 9 e 10 (sobre 0e5c88b)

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

**Correção:** `InkBlend.risenAt(traço, join)` calcula, para o arco ou para o pescoço drenado
(cúbica), onde cada lado já subiu um traço acima da base. A barra mantém o próprio fio até ali e
só abre dali para dentro, então os dois fios viram uma linha só. Vale também para a pill de
categorias da biblioteca, que usa a mesma view. Teste novo em `InkGeometryTest`: o contorno passa
por esses pontos, um traço acima da base, com e sem drenagem.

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

## Só num quadro isolado

f1 q01 (logo recortado) e f1 q02 (incógnito cortado): os dois estão nos cantos do card durante a
abertura. Se o card usar um fundo criado em código com fio, era a mesma cópia reescalada do item 1;
conferir se sumiram. f7 (dobra com o fio fechando de q00 a q06) não tem relação; não mexido.

## Checklist para a validação

1. InkOpeningFramesTest 6 de 6 (menu f0).
2. Gaveta da biblioteca q01 a q15 sem entalhe e sem salto no `-end`.
3. Pill de Navegar religa depois de romper (folha e barra), em até um quadro parada.
4. Pé da pill de abas em Navegar: um fio só, sem degrau, dos dois lados; mesmo na pill de
   categorias da biblioteca.
5. Selos dentro da capa em 01-library e library-horizontal-tabs.
6. Ícone de Stats legível a 18dp.
7. Onboarding: parte da próxima prévia aparece nas duas linhas.
8. Navegar só com a fonte local: sem "0 fontes" na barra.
9. Itens da rodada 11 (status pela API, card abre em Popular, erro legível, tinta no Tentar
   novamente, swipe fecha o menu).
10. Item 9 desta rodada: responder qual é o subtítulo e a referência.

## Ainda aberto

- Print do LeakCanary pedido ao Clevs.
- Item 9 (título ao subtítulo), à espera da resposta da validação.

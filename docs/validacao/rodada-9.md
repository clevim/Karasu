# Rodada 9 de validação: correções da 8ª

Branch `feat/New-Design`. Este arquivo vai no commit (a pasta `docs/` está no `.gitignore`, por
isso o `rodada-8.md` não chegou na rodada passada; os dois agora entram com `git add -f`).
Ele explica a causa de cada item da 8ª validação, o que mudou no código e onde suspeitar se
ainda falhar. As pistas são pontos de partida, não certeza. Regra desta rodada: vale a
animação montada; um quadro isolado que ninguém percebe não reprova.

## Visível na animação

### 1. A gota cobre "e Sal" com a lista parada (R1 a R8)

**Decisão de design: aceitar a gota como botão flutuante.** Ela é o botão das categorias e fica
sobre a lista como qualquer botão flutuante do Android; um halo ou véu da cor do fundo apagaria
um pedaço dos cards em toda rolagem, que é pior. O que precisa valer, e agora vale, é o fim da
lista ficar livre dela (item 3). Não é mais um erro a reprovar enquanto o fim da lista estiver
livre.

### 2. Toque na parte de baixo da gota abria Navegar (novo, causa dos toques errados de R6 e R7)

**Causa:** a `BottomNavigationView` está acima do hopper na ordem z e a faixa de 6dp acima da
pílula (`InkNavPill.pillTop`) é transparente, mas a view inteira recebia o toque. A gota afunda
nessa faixa e até na própria pílula.

**Mudança:** a barra agora é `InkBottomNavigationView` (`util/view/InkBottomNavigationView.kt`,
trocado em `main_activity.xml`). No `ACTION_DOWN` ela devolve `false` quando o toque cai acima de
`pillTop` ou quando `passThrough` diz que o ponto está na gota/pílula. Devolvendo `false` no
down, o pai oferece o gesto às views de baixo. A `LibraryController` registra `passThrough` com
o retângulo da pílula na tela (`getLocationOnScreen`, largura e altura vezes a escala, 4dp de
folga) e o retira em `onDestroyView`.

**Onde suspeitar:** se o toque ainda for para Navegar, conferir se a gota está dentro do
retângulo de `roundedCategoryHopper.root` (a gota é desenhada pelo `InkGooView`, que pode
passar um pouco para baixo do card).

### 3. A pílula aberta cobre a última linha (R7, R8)

**Causa:** o padding de baixo da lista era fixo (`50dp + barra`) e `applyHopperFold` não o
mudava quando a pílula abria.

**Mudança:** `updateRecyclerBottom()` calcula o padding pelo topo real da pílula ou da gota na
tela: `max(50dp, topo da barra − topo do card + 8dp) + altura da barra`. Roda ao fim de cada
dobra/desdobra (`hopperFold` 0 ou 1, num `post`) e depois do padding inicial em
`setRecyclerLayout`.

### 4 e 5. Gaveta aberta por botão: "L" de "Lua", entalhes, salto no fim; chip "Unre…" com o ícone do livro por cima (R6 a R8)

**Causa (confirmada no código, era a pista do validador):** em `InkReveals.sheetFrom` a forma
tinha raio nos quatro cantos e só virava reta embaixo (`b = h + r`) a meio pixel do fim. Os
cantos de baixo arredondados ficavam sobre o fio da barra durante 15 quadros, abrindo dois
entalhes por onde a lista aparecia, e no fim o canto fechava de uma vez. Por que as correções
de R6 e R7 não seguraram: elas mexiam na velocidade e no raio, nunca na regra de quando a borda
de baixo vira reta.

O chip tinha uma segunda causa: o conteúdo da gaveta entrava pelo tempo (`contentAlpha`, quase
inteiro aos 34% da animação), quando a tinta ainda era uma coluna estreita. Chips e textos
cortados ficavam sobre a lista.

**Mudança na forma** (`InkGeometry.kt`, `InkReveals.sheetFrom`): a borda de baixo pousa aos
poucos. `land = smoothstep((bottom − (h − r)) / r)`: enquanto a borda está a mais de `r` do pé,
a forma é a gota redonda; no último `r` os lados se afastam da borda (`inset = r·(1 − land)`)
e o fundo desce para `h + r·land`, então o canto vai virando reto sem entalhe, e no fim já é a
forma de repouso, sem salto.

**Mudança no conteúdo** (`InkReveal.kt`, `contentByCover`): para gaveta e gaveta por botão, o
conteúdo entra pela área que a tinta já cobre, comparada com a área da tinta pousada:
`alpha = smoothstep((cobertura − 0,5) / 0,4)`. Enquanto a tinta cobre menos da metade, o
conteúdo não aparece.

**Teste novo** em `InkGeometryTest`: "a sheet from a button lands in its own shape with no notch
and no jump". Quadro a quadro (16ms), com a forma já na largura toda, a profundidade do entalhe
no pé tem de ficar abaixo de 1px; nos quadros de pouso, o fundo não pode saltar mais que `r/2`;
e a forma tem de pousar. Com a geometria antiga o teste falha; com a nova, os 12 testes passam.

**Onde suspeitar:** se ainda aparecer entalhe, olhar o valor de `land` no quadro (a forma usa
`radius` do `InkShapes.SHEET`); se o conteúdo ainda vazar, conferir `landedCover` (é calculado
uma vez com `frame(OPEN_S, …)`).

## Panorama

### Corvo 212px abaixo em Duplicados e Páginas salvas (R5 a R8)

**Causa (confirmada):** `EmptyScreen` lia a posição com `onGloballyPositioned` e guardava em
estado. Nessas duas telas, que mostram o carregando antes do vazio, a leitura vinha de antes de
a tela assentar. Por que R6 e R7 não seguraram: trocaram qual posição era lida, mas continuaram
lendo de uma passada anterior.

**Mudança:** o corvo é posicionado dentro do próprio `Modifier.layout`, na hora de pôr a caixa:
`y = altura da janela × INK_EMPTY_CROW_Y − centro do corvo − topo da área na janela`, limitado à
área livre. Sem estado, sem segunda passada.

### Título da migração cortado em "Source migr…" (R5 a R8)

**Causa (confirmada):** `CenteredToolbar.onLayout` reservava uma largura simétrica
(`2 × min(espaço à esquerda, espaço à direita)`) e usava a largura que o Toolbar já tinha
medido, que vinha cortada.

**Mudança:** mede o título na largura natural; se cabe centralizado, fica no centro; se não,
desliza para o lado com espaço (`coerceIn(leftBound, rightBound − w)`) e só corta quando é mais
largo que todo o espaço entre os ícones.

### Corvo dos detalhes encostando em "AUTORA EXEMPLO · ONGOING" (novo)

**Causa:** o `InkCoverPlaceholder` centralizava o corvo no fundo inteiro, mas no telefone o
fundo continua por baixo do autor e do título.

**Mudança:** o placeholder recebe a faixa livre do herói (abaixo da barra, até 16dp antes da
linha do autor) e centraliza o corvo nela, com tamanho até 72% da faixa.

### Novidades: "Sun, Dec 6" em x63 e "Today" em x49 (novo)

**Causa (confirmada):** em `DateItem`, `sectionText.updatePadding(if (isInk) 20.dpToPx else
18.dpToPx)` passava o valor no primeiro parâmetro, que é o lado esquerdo. Todo cabeçalho depois
do primeiro ganhava 20dp de recuo em vez de 16dp (4dp = 14px a 440dpi).

**Mudança:** `updatePadding(top = …)`.

### Apresentação: prévias de tema cortadas em x1136 (novo)

**Causa:** as fileiras rolam de lado, mas estavam dentro de dois paddings de 16dp (o da tela e o
do passo), então a prévia que sai da tela era cortada reto na borda do conteúdo.

**Mudança:** as fileiras passam por cima dos dois paddings até a borda da tela (`bleed`) e têm
padding interno de 32dp, então começam alinhadas com o texto e saem pela borda da tela.

### Linha de informação em Compose diferente da View, "here." órfão (R7, R8)

**Mudança:** o texto em Compose usa `LineBreak.Heading` (quebra equilibrada, igual ao
`breakStrategy="balanced"` da versão em View). A versão anterior usava `LineBreak.Paragraph`,
que em linhas curtas ainda deixava uma palavra sozinha.

## Parciais

- **Ícone de Estatísticas com a dobra quase fechada:** `ic_brief.xml` com dobra de 6 (era 5)
  e traço 1,75 (era 2); a 18dp a parte de dentro da dobra fechava.
- **Degrau de 1dp no fio do pé da pílula de abas em Navegar:** o `GradientDrawable` da barra
  desenha o traço por dentro da borda (centro em `topo + 0,5dp`), e o fio da tinta terminava no
  topo exato, meio traço acima. Agora o fio da tinta usa uma base própria (`lineBase`) no centro
  do traço da barra e é recortado em `base + traço`.
- **Título ao subtítulo 68px numa tela e 61px noutra; selos passando 8 a 9px da margem:** o
  relatório não diz quais telas. Não mexi para não arriscar quebrar o que está certo; se
  aparecer de novo, por favor, dizer o nome das telas.

## Só num quadro isolado

Não mexidos, pela regra desta rodada: filtro cortado q01–02, texto fantasma q01, cortes
pequenos f2b q01–03, f1 q01–02, f5 q02–03.

## InkOpeningFramesTest

- `conscryptMode OFF` já estava no commit 77332c5.
- **Animação inteira no primeiro passo:** o coreógrafo do Robolectric rodava solto. Agora o
  teste usa `ShadowChoreographer.setPaused(true)` e `setFrameDelay(16ms)`: um quadro real por
  passo de 16ms, só pelo relógio.
- **Fixture quadrada em repouso:** os cards de teste agora têm fundo arredondado com o raio de
  cada forma (`DIALOG`, `MENU`, `SHEET` só em cima) e `clipToOutline`, como os do app.

## Sem dado ainda

- Fling para recolher a pílula: pode ser o mesmo toque do item 2; vale repetir.
- `inkTop=-222` no quadro 0 do d-sheet: invisível; não mexi.

## Adendo: CI do 7fff963

O app compila. Dos 6 testes de abertura, 5 passam (diálogo, gaveta e gaveta por botão
passaram a valer depois da troca do coreógrafo e da fixture). O do menu falhou no quadro 0:
a tinta tinha 94px em vez dos 110px da semente de 40dp, cortada à direita e embaixo, e o canto
de baixo à direita leu como quadrado. O quadro 0 era capturado logo depois do `start()`, antes
de qualquer quadro ser desenhado com o coreógrafo pausado. Agora o primeiro quadro checado é o
primeiro vsync (16ms). Se o menu ainda falhar, os PNGs ficam em `app/build/ink-frames/menu`:
vale olhar o f00 e o f01 para ver o que corta a semente. Na validação 8 os menus já abriam
redondos desde o q00 no app, então a suspeita é o teste, não o app.

Depois do ajuste do primeiro vsync, o menu falha igual no CI, com estes números (px da janela):
card 468,484..1128,1364; tinta 1018,498..1112,592; na linha do meio da tinta ela vai de 1019 a
1097, na coluna do meio de 513 a 592. Ou seja, a tinta do f0 não encosta no canto do card
(fica 14px abaixo do topo e 16px antes da direita) e não é um círculo: é mais estreita no meio
do que na caixa toda. Os artefatos do CI não abrem daqui. Pedido para a validação: abrir
`app/build/ink-frames/menu/f00.png` e `f01.png` e dizer o que é essa forma (sombra, linha fina,
conteúdo ou a própria tinta). No app, o menu da 8ª validação abria redondo desde o q00.

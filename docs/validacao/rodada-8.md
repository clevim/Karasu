# Rodada 8 de validação: a tinta reescrita sobre uma base única

Branch `feat/New-Design`. Este arquivo explica como a tinta (aberturas de card, menu, diálogo,
gaveta e a gota/pílula ligada à barra) é desenhada depois da reescrita, para quem valida saber
onde olhar quando algo quebra. As pistas de "onde suspeitar" são pontos de partida, não certeza.

## Por que reescrever

As rodadas 1 a 7 corrigiram sintomas em cima de várias formas diferentes, e os mesmos erros
voltavam:

| Sintoma no aparelho | Causa de base |
| --- | --- |
| Diálogo com sombra quadrada | A forma crescia no retângulo da janela inteira (maior que o card pelos insets do fundo), com raio 28 contra 24 do card. |
| Aberturas que nascem quadradas e arredondam depois | O recorte usava `Outline.setPath`, que só recorta a partir do API 33 (commit do AOSP "Enable path clipping for View outlines", `Outline.canClip`). Do 30 ao 32 o card aparecia sem recorte. Além disso o conteúdo levava um `clipBounds` retangular por dentro da tinta, que cortava letras. |
| Gaveta de filtros em arco, títulos cortados | Mesma raiz: caminho que não recorta + recorte retangular do conteúdo + recorte de canvas extra. |
| Gota/pílula quebrada na junção com a barra | Quatro views desenhavam pedaços da junção, cada uma com suas constantes (32/28/20/6dp duplicados); a junção era um `Path.op(UNION)` de curvas que não tinham a mesma tangente. |
| Testes Robolectric verdes e aparelho errado | O modo de desenho padrão do Robolectric (software legado) ignora recorte por outline e sombra de elevação, então os prints nunca mostravam o problema. |

## A base escolhida e por quê

1. **Uma forma só por quadro.** Todo card, menu, diálogo, gaveta, gota e pílula é um `InkRect`:
   retângulo com um raio, sempre no máximo o raio final e no máximo metade do menor lado. Cada
   quadro de uma abertura é o card final crescendo de onde ele vem. Nunca existe quadro quadrado
   nem em arco.
2. **Recorte por retângulo arredondado.** O outline da view é sempre `setRoundRect`, que recorta e
   projeta sombra em todos os níveis de API. A borda de baixo reta de uma gaveta é um retângulo
   arredondado que passa `r` para baixo da tela. Recorte, sombra e linha fina saem da mesma forma.
   O conteúdo é filho da view, então o outline já o recorta; não há mais `clipBounds` retangular.
3. **Junção com a barra por filete redondo ("rolling ball").** Em cada lado, um círculo de raio k
   encosta no topo reto da barra e no corpo; o arco entre os dois toques é o contorno. É a forma
   geométrica da união suave circular (smooth-min) de duas formas, o jeito que uma gota encosta
   numa superfície: o pé encosta reto na barra (a linha fina continua sem quina) e entra no corpo
   pela tangente do próprio corpo. Os pés ficam sempre no trecho reto da barra (k é resolvido por
   bisseção).
4. **Pescoço que drena.** Ao subir, o filete estica (`InkBlend.stretch`) e o pescoço drena
   (`InkBlend.drain`): os pés se aproximam do corpo e as tangentes alongam, então a cintura afina
   aos poucos e se solta sozinha quando vira um fio (menos de 0,75px). As duas pontas que sobram
   voltam para os corpos com a mola rápida. Volta a juntar só quando o corpo chega a metade da
   distância em que soltou (histerese), a partir de um fio que engrossa.
5. **Tempo por molas em segundos.** Tamanho usa mola criticamente amortecida (nunca passa do card
   final, então nunca corta a própria borda). Posição pode usar mola 0,9 (um leve passar e voltar,
   como líquido achando o nível). A largura vai na frente e a altura vem 45ms depois, para escorrer
   e não estourar.
6. **Geometria em Kotlin puro.** Nada de Android em `InkGeometry.kt`, então cada quadro é testado
   na JVM e renderizado em PNG sem emulador.

Por que não as outras opções pesquisadas:

- Blur + limiar de alfa (o "gooey" clássico): precisa de RenderEffect (API 31+) ou shader AGSL
  (API 33+), é caro por quadro e borra texto e linha fina. Descartado.
- `androidx.graphics.shapes.Morph`: avaliado; como todas as nossas formas são retângulos
  arredondados, a interpolação de bordas e raio já é um morph exato. Não precisou.

## Referências e o que foi tirado de cada uma

| Referência | O que foi aproveitado |
| --- | --- |
| varun.ca/metaballs (Varun Vachhar) | Conector de metaball por pontos de tangência e alças de bezier cujo afastamento diminui com a distância: a ideia do pescoço que afina e solta, usada no `drain`. |
| gamedev.net, "smooth SDF blending" / smooth-min polinomial | A união suave circular de raio k é exatamente um filete de raio k: base matemática do `InkBlend`. |
| Nadieh Bremer, observable de metaballs com arcos tangentes | Montar o contorno só com arcos tangentes, sem quina. |
| laewoong (gooey no Android) e o artigo do proandroiddev sobre metaball em Compose | Mostraram o custo e os artefatos do blur + limiar; motivo de descartar. |
| Material motion (material-components, Motion.md) | Rigidez das molas: rápida 1400, padrão 700, lenta 300; molas espaciais com leve passar para posição, molas de efeito sem passar para tamanho e cor. |
| AOSP "Enable path clipping for View outlines" e javadoc de `Outline.canClip` | Só retângulo, círculo e retângulo arredondado recortam antes do API 33: por isso tudo virou `setRoundRect`. |
| Robolectric `@GraphicsMode(NATIVE)` e Roborazzi | Por que os prints antigos não mostravam recorte nem sombra; caminho para os testes de tela. |

## Quem desenha o quê

| Classe | Arquivo | Desenha |
| --- | --- | --- |
| `InkRect`, `InkMotion`, `InkReveals`, `InkBlend` | `util/view/ink/InkGeometry.kt` | Toda a geometria: quadros das aberturas, molas, junção com a barra, pescoço, pontas. Kotlin puro. |
| `InkShapes` | `util/view/InkShapes.kt` + `res/values/sumi_shapes.xml` | Os raios, num lugar só. Um teste confere que o XML e o código são iguais. |
| `InkReveal` | `util/view/InkReveal.kt` | Aplica um quadro de `InkReveals` ao outline da view (`setRoundRect`), à linha fina por cima e ao alfa do conteúdo. Fechar roda os mesmos quadros ao contrário, 1,5x mais rápido. |
| `InkGooView` | `util/view/InkGooView.kt` | A pílula (categorias na biblioteca, abas no Navegar) e sua junção com a barra ou com a gaveta de filtros, como um contorno único de `InkBlend.outline`. Abre a linha fina da barra entre os pés. |
| `InkNavPill` | `util/view/InkNav.kt` | A barra de baixo. Expõe `radius` e `pillRect`, de onde sai o trecho reto (`InkBase`). |
| `FilterBottomSheet` | `ui/library/filter/FilterBottomSheet.kt` | Gaveta que sai da barra: usa `InkReveal.sheet` com `base` = topo da barra; o desenho só vai até dentro da barra. |
| `InkAlertDialog`, `InkDropdownMenu` | `karasu/presentation/component/ink/` | As versões Compose: mesmos quadros (`InkReveals.card`, `InkReveals.menu`), recorte por `Outline.Rounded`. |
| `InkPopupMenu`, `OverflowDialog`, `E2EBottomSheetDialog`, `materialAlertDialog` | vários | Chamam `InkReveal.menu`, `.sheet`, `.sheetFrom`, `.dialog`. |

## De onde vem a forma de cada quadro

Tempo `t` em segundos desde o início. `settle(t, k)` é a mola criticamente amortecida
`1 - (1 + wt)e^(-wt)`, `w = sqrt(k)`. `LAG` = 0,045s.

| Abertura | Quadro |
| --- | --- |
| Gaveta (`sheet`) | largura total; altura = base x `settle(t, 700)`; topo com raio `min(raio, w/2, altura)`; fundo passa `r` abaixo da view (reto). |
| Gaveta de botão (`sheetFrom`) | gota de 36dp no botão; lados com `settle(t, 700)`, descida com `settle(t - LAG, 560)`; ao chegar no fundo vira borda reta. |
| Diálogo (`card`) | gota de 56dp no meio do card (dentro dos insets do fundo, não da janela); largura `settle(t, 700)`, altura `settle(t - LAG, 560)`; raio do card (24dp) em todo quadro. |
| Menu (`menu`) | gota de 40dp no canto do botão; largura `settle(t, 1400)`, altura `settle(t - LAG, 700)`; raio 20dp. |
| Pílula subindo (`InkGooView.rise`) | gota de 24dp na barra -> coluna da altura da pílula com `spring(t, 700, 0,9)` -> pílula com `settle(t - 0,06, 700)`; interpolação de `InkRect`. |
| Junção com a barra | `InkBlend.outline(corpo, base, stretch(10dp, gap), ..., drain(gap, 0,75 x menor lado))`. |

Duração de uma abertura: `InkReveal.OPEN_S` = tempo até `settle(t, 560)` ficar a 0,2% do fim + LAG
(perto de 0,4s). O conteúdo entra entre 4% e 34% da abertura; ao fechar sai antes da tinta.

## Tamanhos do tema (`InkShapes` / `sumi_shapes.xml`)

| Superfície | Raio |
| --- | --- |
| Barra de baixo | 32dp |
| Gaveta que sai da barra | 28dp |
| Gaveta comum | 24dp |
| Diálogo | 24dp |
| Menu | 20dp |
| Filete de junção em repouso | 10dp (cresce 0,62px por px de distância) |

## O que mudou nesta rodada

- Novo `InkGeometry.kt` e os testes `InkGeometryTest` (quadros sempre dentro do card final, raio
  nunca maior que o final nem que metade do lado, pés no trecho reto da barra, pé chegando reto na
  barra, cintura só diminui ao subir, solta só quando vira fio, nunca solta antes de 10dp de
  distância) e `InkShapesTest`.
- `InkReveal` reescrito sobre `InkReveals`: só `setRoundRect`, sem `clipBounds` no conteúdo, sem
  `setPath`/`setConvexPath`. Removido o parâmetro `clipContent`.
- `InkGooView` reescrito sobre `InkBlend`: um contorno só para pílula e pescoço, sem `Path.op`, sem
  constantes próprias de raio; histerese para soltar e juntar.
- `InkAlertDialog` e `InkDropdownMenu` (Compose) com os mesmos quadros e `Outline.Rounded`; raio do
  diálogo Compose passou de 28 para 24dp, igual ao das views.
- Raios centralizados em `InkShapes`; `sumi_menu_background.xml` usa `@dimen/sumi_radius_menu`.
- Pendentes de rodadas anteriores que entram junto: ícone de notificação (camada monocromática
  do launcher reduzida para caber no círculo), linhas das configurações em Compose com 54dp como as
  de View, recuo das linhas quebradas no esquema do backup em Depuração, contagem "1 série" no
  plural certo, botões do leitor só com o menu e mais perto da barra.

## Onde suspeitar se algo quebrar

| Se aparecer | Olhar primeiro |
| --- | --- |
| Canto quadrado ou sombra quadrada em qualquer abertura | `InkReveal.animate`, provedor de outline: deve sempre cair em `setRoundRect`. Ver se a view clipa (`clipToOutline`) e se o fundo dela tem o mesmo raio de `InkShapes`. |
| Diálogo crescendo fora do card | `InkReveal.dialog`: `decor.background.getPadding(inset)` devolvendo zero. |
| Conteúdo aparecendo antes da tinta ou cortado | `InkReveal.contentAlpha`; o conteúdo precisa ser filho da view animada. |
| Gaveta de filtros não cobrindo a barra ou passando dela | `FilterBottomSheet.draw` (`clipRect` até dentro da barra) e `barTop()`. |
| Pé da gota passando do canto da barra | `InkGooView.compute`: `base.straightLeft/Right` vindos de `InkNavPill.radius` e `pillRect`. |
| Pescoço sumindo grosso ou piscando | `InkGooView.compute/part/rejoin` (histerese) e `InkBlend.drain` (`REACH` 0,75). |
| Linha fina da barra fechada embaixo da gota | `InkGooView.onDraw`, `pill.opening` com `join.footLeft/Right`. |
| Raio diferente no fim da animação (pulo no último quadro) | `InkShapes` contra o raio do fundo da view; `InkShapesTest` cobre os drawables. |

## Como foi verificado nesta rodada

- `InkGeometryTest` e `InkShapesTest` rodando na JVM (8 + 1 testes, todos passando).
- Renderização dos quadros em PNG fora do Android (mesma geometria) para olhar subida, pescoço
  afinando, soltura e pílula afundada na barra.
- Compilação e testes do app pelo CI (Build PR).

## Segunda parte da rodada 8: o que faltava da 7ª validação

Antes de pedir a 8ª validação, estes itens foram fechados. Cada um com a causa achada no código.

| Item da 7ª validação | Causa | Correção |
| --- | --- | --- |
| Dobra da pílula de categorias cortando o conteúdo num retângulo | O conteúdo da pílula (setas e nome) levava um `clipBounds` retangular do tamanho do card escalado, enquanto a tinta era um estádio. Nas pontas aparecia o corte reto. | `InkFold` em `InkGeometry.kt` calcula cada quadro da dobra (largura, altura, centro, afundamento, cor). O conteúdo é recortado pelo próprio outline com `setRoundRect` e raio = metade do menor lado, nas coordenadas do conteúdo (escala líquida 1, então o raio não vira elipse). Sem `clipBounds`. |
| Lâmina de uns 3dp ao dobrar | Ao rolar a lista, a pílula afundava na barra; o corpo já solto era cortado na linha da barra e desenhado inteiro acima dela, sobrando uma fatia fina. | `InkBlend.sinkFade`: o corpo solto que afunda na barra perde presença na mesma medida, e some antes de virar fatia (`InkGooView.onDraw`). |
| Cor da pílula pulando de papel para vermelho num quadro | A cor seguia uma curva que mudava quase toda em poucos quadros no começo da dobra. | Cor por smoothstep ao longo de 80% da dobra (75% ao abrir). Teste limita o passo a 0,12 por quadro. |
| "here." sozinho numa linha | Quebra de linha gulosa no texto de tela vazia. | `LineBreak.Paragraph` no Compose (`EmptyScreen`) e `breakStrategy="balanced"` na versão em View (`common_view_empty.xml`). |
| Contadores das abas fora da margem | Abas roláveis sem recuo: o texto ficava a 12dp da borda (só o recuo da própria aba), não a 16dp. | `InkTabs`: 4dp de recuo no modo rolável, com `clipToPadding = false`. |
| Menu dos três pontinhos a 44px da borda (os outros a 36px) | `tachi_overflow_layout.xml` com margem de 14dp; os menus em `InkPopupMenu` usam 12dp. | Margem do `OverflowDialog` em 12dp. |
| Topo vazio na página do mangá | Sem capa (ou se ela falha), o fundo do topo ficava preto, 160dp sem nada. | Decisão de design: mostrar o papel com o corvo (`InkCoverPlaceholder`), como o card sem capa na biblioteca. Some quando a capa carrega (`MangaHeaderHolder.showInkHeroPlaceholder`). |
| Legenda da distribuição por status deslocada (x 143) | Recuo dobrado: o rótulo de dentro de um card somava o recuo do card (3dp) e o padding dele (12dp) aos 19dp. | `StatsController.applyInkNumbers` desconta os 15dp para rótulos dentro dos cards de status e nota. |

### Curvas da dobra (`InkFold.frame`)

`f` vai de 0 (pílula aberta) a 1 (gota na barra). `w0`, `h0`: tamanho da pílula aberta; `d`: gota.

| | Fechando | Abrindo (`t = 1 - f`) |
| --- | --- | --- |
| Espalhar (`spread`) | `1 - easeOutCubic(f / 0.6)` | `easeInOutCubic((t - 0.3) / 0.7)` |
| Subir (`up`) | `1 - easeInOutCubic((f - 0.35) / 0.65)` | `easeOutCubic(t / 0.55)` |
| Cor | `smooth((f - 0.1) / 0.8)` | `1 - smooth((t - 0.25) / 0.75)` |

Altura `h = d + (h0 - d) * up`; largura `w = h + (w0 - h) * spread` (nunca menor que a altura,
então nunca vira lâmina); setas e nome aparecem com `(spread - 0.6) / 0.4`, só quando a tinta já
passou de 60% da largura.

Testes novos em `InkGeometryTest`: a pílula dobrando nunca vira lâmina nem pula (largura >= altura,
passo de largura <= 60dp e de altura <= 8dp por quadro de 16ms, cor <= 0,12 por quadro); as setas
só aparecem com a tinta já larga; corpo afundando na barra derrete nela.

## Testes de tela com gráficos nativos

`app/src/test/java/eu/kanade/tachiyomi/util/view/frames/InkOpeningFramesTest.kt`

- Robolectric 4.18.1, `@GraphicsMode(NATIVE)` e `robolectric.pixelCopyRenderMode=hardware`
  (propriedades no `app/build.gradle.kts`). Com isso o recorte por outline e a sombra aparecem
  como no aparelho; o modo padrão ignorava os dois, por isso os prints antigos não viam o problema.
- Tela do aparelho do Clevs: `w421dp-h937dp-440dpi` (cerca de 1159x2576), SDK 34.
- Cada abertura (diálogo, menu, gaveta, gaveta aberta por botão) roda quadro a quadro, 16ms por
  quadro, e cada quadro é capturado da janela com `PixelCopy` e conferido:
  - nenhum pixel de tinta fora do card final (pega sombra ou caixa quadrada atrás);
  - os cantos da tinta são redondos em todo quadro (o canto do retângulo que envolve a tinta tem
    que ser fundo, não tinta); nas gavetas só os de cima, porque a borda de baixo é a da tela.
- Teste de sanidade: um card com outline redondo tem que sair com canto redondo. Se falhar, a
  captura voltou a ser software e os outros testes não valem.
- Teste do mecanismo da dobra: filho recortado pelo próprio outline dentro de um card escalado de
  forma desigual sai com pontas redondas.
- Os quadros vão para `app/build/ink-frames/<abertura>/fNN.png` e o CI publica como artefato
  `ink-frames-<commit>` no Build PR, para olhar a animação quadro a quadro.

Como rodar: `./gradlew testStandardReleaseUnitTest --tests '*InkOpeningFramesTest'`.

## Onde suspeitar (segunda parte)

| Se aparecer | Olhar primeiro |
| --- | --- |
| Ponta reta nas setas da pílula ao dobrar | `LibraryController.applyHopperFold`: `foldClip` e `foldOutline`; a escala do conteúdo tem que ser o inverso da do card. |
| Fatia fina da pílula na barra ao rolar | `InkGooView.onDraw` (`sinking`) e `InkBlend.sinkFade`. |
| Teste de quadros falhando só no de sanidade | Propriedades do Robolectric no `app/build.gradle.kts` (modo nativo e PixelCopy em hardware). |
| Topo do mangá preto com capa válida | `MangaHeaderHolder.updateCover`: `onSuccess` precisa tirar o placeholder. |

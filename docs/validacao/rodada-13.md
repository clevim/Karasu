# Rodada 13: falhas da validação 12 e pedidos do Clevs

Base: validação da rodada 12 (61beff8, 7104d7d, 5c03186). O aaf5b8c (teste do menu no f3) ficou
fora dela e já passou no CI.

## 1. Onboarding: as duas linhas mostram 3 prévias inteiras e nada da 4ª (R10, R12)

**Medido:** passo de 378 px. Com 110dp de prévia e 16dp de vão, isso é 3x de densidade (126dp),
então o item real tem os 110dp que o código supõe: a pista "item mais largo" não se confirmou.

**Causa real:** `themeRowSpacing` só mexia no vão (12 a 20dp) com a prévia fixa em 110dp e, quando
nenhum vão servia, caía em 16dp. Numa tela de 411dp a linha tem 379dp a partir do início: três
prévias com qualquer desses vãos deixam 13 a 25dp (pouco para ler como prévia), duas deixam mais de
100dp. Nenhum vão servia, o código caía em 16dp, que é justamente o caso que o comentário dizia
evitar. Por isso as rodadas 10 e 12 não resolveram: a busca não tinha como achar resposta nessa
largura.

**Mudança:** `themeRowSizing` calcula a largura da prévia e o vão juntos para a linha terminar em
40% de uma prévia: largura entre 96 e 124dp (a mais perto de 110), vão de 12 a 20dp. Em 411dp dá
cerca de 101dp e 12dp de vão. `ThemeItem` ganhou o parâmetro `width` (padrão 110dp, as
configurações não mudam).

## 2. Pill Extensões/Migração: curva para fora, como a da gotinha (pedido do Clevs), e o fio afinando

**Pedido:** a curva que liga a pill à barra deve abrir para fora, como a da gotinha de categorias.

**Causa da curva para dentro e do fio afinando:** a pill de Navegar ficava cerca de 20dp acima
da barra (10dp a mais de peek, `INK_NECK_ROOM`, e o card 8dp acima do fundo das abas), de
propósito, para ter um pescoço. Um pescoço desse tamanho fica drenado: os pés entram por baixo da
pill e os lados curvam para dentro (o S). A gotinha de categorias fica afundada na barra, sem
drenagem, e os filetes abrem para fora. O fio que afinava de 3 para 2 px no pé só aparecia em
Navegar, onde o pé é o do pescoço drenado. Na gotinha a validação já dava o pé como certo.

**Mudança:** a pill agora assenta 2dp dentro da barra, como a gotinha. O peek é calculado a partir de
onde as abas estão na folha (`inkPeek`), e não de um número fixo, então escala de fonte ou fileira
de abas mais alta não tira a pill do lugar. A geometria da junção é a mesma da gotinha (o mesmo
`InkBlend.outline` sem drenagem). O tamanho da pill e a centralização das palavras não mudam:
continuam 6dp abaixo do topo e 8dp acima do fundo das abas.

Teste novo em `InkGeometryTest`: a pill do tamanho da de Navegar, assentada 2dp, fica ligada e com
os pés fora dos próprios lados (curva para fora).

**Conferir:** pill de Navegar em repouso, junção com a barra igual à da gotinha, palavras
centradas na pill, fio sem afinar no pé. Abrir e fechar a folha: o pescoço rompe ao subir e volta
ligado ao fechar.

## 3. Botões de tinta enchem e não fazem nada (Clevs, no aparelho)

**Como apareceu:** na página de erro do Argos Scan ("Sessão expirada"), "Tentar novamente" e
"Abrir no WebView" ficavam vermelhos e nada acontecia.

**Causa:** em `InkPillButton` o toque rodava `level.animateTo(1f)` e depois a ação, numa
corrotina. O press rodava o próprio `level.animateTo(1f)`. Um `Animatable` roda uma animação de
cada vez e cancela a corrotina da que ele substitui. Numa tela que rola, o `clickable` atrasa o
press e, num toque rápido, entrega o press depois do clique. Aí a animação do press cancelava a
corrotina do clique antes da ação: a pill enchia, ficava cheia, e a ação nunca rodava. No
Robolectric o relógio do Compose pula a animação, por isso a validação não pegou.

**Mudança:** a lógica foi para `InkFill`. O clique só observa a tinta, quadro a quadro, até encher
ou até passar o tempo do enchimento (320 ms mais 120 ms de folga), e aí roda a ação. A animação
do enchimento fica em outra corrotina, então nada que a cancele impede a ação. Um segundo toque
enquanto o primeiro espera não roda a ação duas vezes.

**Teste:** `InkFillTest` (relógio de quadros virtual). Cobre: press chegando depois do clique,
press seguido de clique (a ação roda com a pill cheia), presses que reiniciam o enchimento sem
parar, dois toques seguidos e dedo que escorrega para fora (nada roda).

**Outras pills de tinta com ação:** `InkPillButton` é o único botão de Compose com esse padrão (a
página vazia e a de erro usam ele). As pills de tinta em Views (abas, menus) rodam a ação direto
no clique e animam por fora.

**Texto:** "Abra em webview" virou "Abrir no WebView" (pt e pt-BR).

## 4. Pontos de status das fontes funcionais (pedido do Clevs)

**Antes:** a sonda pedia a página de populares e só lia a linha de status. Argos Scan respondia e
ficava "no ar" mesmo listando só "Sessão expirada".

**Agora:** a sonda pede a primeira página de populares e o próprio parser da fonte lê a página
(`popularMangaParse`, só títulos e endereços das capas, nenhuma capa é baixada):
- **Fora:** sem resposta, erro de servidor, erro no endereço da lista (404 incluído), ou lista que
  não vira nada (vazia ou página que a fonte não consegue ler).
- **Lenta:** lista, mas pedido mais parse passam de **3 segundos** (`SLOW_MS`), ou o site
  respondeu "muitos pedidos".
- **No ar:** lista dentro dos 3 segundos.

O custo continua limitado: até 4 sondas em paralelo, timeout de 12 s por sonda, uma vez a cada
10 minutos por fonte. Página de desafio do Cloudflare continua contando como no ar (ou lenta),
porque passar dela exige um WebView escondido, que a sonda não abre. Abrir a fonte corrige o
ponto. Fonte que monta a lista de outro jeito (parser "não usado") volta a ser julgada só pela
resposta.

**Ao abrir a fonte:** o resultado real continua atualizando o ponto, agora com o tempo da página
(lenta acima de 3 s). Qualquer erro que impeça a lista é "fora" (antes só erros de rede contavam).
Busca sem resultado não mexe no ponto.

**Testes:** `SourceStatusRulesTest` com os três casos (lista no tempo, lista lenta, lista vazia ou
ilegível) e o resultado de abrir a fonte.

## 5. Pill de Navegar 11px mais larga depois de fechar a folha (sem dado)

Com o estado `STATE_COLLAPSED`, `setBottomSheetTabs` já chamava `updateInkSheet(0f)`. Ficou
garantido de qualquer jeito: com a folha recolhida, a tinta vai para zero mesmo que chegue um
evento de arrasto atrasado.

## 6. Item 9 (título ao subtítulo): fechado

A referência é o Calendário (76 px, cerca de 27dp). No KOReader os cerca de 8dp a mais são o
espaço de cima do item da lista, como em Fontes quebradas. A diferença é proposital e fica.

## Comparação com rodadas anteriores

- Onboarding (R10, R12): as duas correções anteriores só mudavam o vão, e o problema era a busca
  não ter solução em telas de 411dp. Agora a largura entra na conta.
- Pé da pill (R8, R10, R12): as correções anteriores trataram o desenho do fio na costura. A causa
  que sobrou era o pescoço drenado, que só existia porque a pill ficava longe da barra.
- Botões de tinta (R11): a pill de tinta da R11 nasceu com a ação presa à animação. Agora não é mais.

## Checklist para a validação

1. Onboarding: as duas linhas terminam numa prévia cortada (cerca de 40%).
2. Navegar: pill Extensões/Migração assentada na barra, curva para fora igual à da gotinha, sem
   afinar o fio no pé, palavras centradas.
3. Navegar: abrir e fechar a folha; a pill volta ligada e do tamanho de repouso.
4. Página de erro de uma fonte: "Tentar novamente" e "Abrir no WebView" agem depois de encher.
5. Pontos de status: fonte que não lista fica fora; fonte que demora mais de 3 s fica lenta.
6. InkFillTest e SourceStatusRulesTest passam.

## Ainda aberto

- Print do LeakCanary pedido ao Clevs.

## Correção: o 8b45eca não compilava

**Erro:** `ThemeItem.kt:330` e `:344`, "No value passed for parameter 'width'", nas duas `@Preview`.

**Causa:** dei a `ThemeItemNaive` o parâmetro `width` sem valor padrão e só revisei quem chama
`ThemeItem`. As previews chamam `ThemeItemNaive` direto. Daqui não dá para compilar o app: não
há SDK do Android e o servidor de pacotes do Google está bloqueado nesta máquina. Por isso a
revisão foi só de leitura, e deixou passar essas duas chamadas.

**Mudança:** `width` ganhou o mesmo padrão de 110dp (`THEME_ITEM_DEFAULT_WIDTH`).
Revisei de novo quem chama tudo o que mudou de assinatura nesta rodada: `ThemeItem`,
`themeRowSizing`, `InkFill`, `SourceStatusRules.classify`, `fromOutcome`,
`SourceStatusChecker.report` e `inkPeek`. Nenhuma outra chamada ficou sem argumento.

**Compilação:** de agora em diante, antes de passar uma rodada, espero o job "Build app" do CI
(que roda `compileDevDebugKotlin` e o resto do build) passar no commit. Este é o primeiro commit
que segue essa regra.

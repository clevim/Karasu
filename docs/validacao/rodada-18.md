# Rodada 18

Base: 9b6535c (rodada 17, validação não passou). Pontos da 17ª validação.

## 1. Leitor: reticências do título longo desenhadas em Mincho (só dois pontos)

Repetiu? Não. A rodada 17 resolveu a sobreposição; esta é um detalhe novo que a validação viu em repouso.

Causa: a pill do título usa `ellipsize END` do TextView. O TextView corta o texto e põe o "…" na fonte do trecho cortado, que é Mincho. Em Mincho o "…" fica no meio da altura da linha e, no tamanho da pill, aparece como dois pontos ("Corvo de ··").

Correção: `SansEllipsisText` (fim do `ReaderInkMenu.kt`). Ela mede o espaço real na própria `onMeasure`, procura por busca binária o maior começo do texto que cabe com o "…", e põe o "…" com um span de fonte sem serifa. Não deixa reticência logo depois de espaço ou do "·". Se o corte cai no capítulo, o "…" leva a cor apagada do capítulo. Mede 1dp a menos que o espaço, para que um arredondamento nunca deixe o corte próprio do TextView (em Mincho) voltar.

Para conferir: título longo, menu aberto. A linha termina em "…" de três pontos na linha de base, sem Mincho.

## 2. Migração: folha de dados

OK na 17ª. Nada mudou.

## 3. Mesclar fonte e voltar

Repetiu? Não reproduziu na 17ª (a página volta a x 0 em 60 ms). A hipótese da validação: depende do teclado, da animação real de saída ou do tempo do sistema.

O que encontrei lendo o código de novo: a rede de segurança da rodada 17 só agia se a página deslizada continuasse no topo. O print do Clevs também cabe num outro caminho: a página de cima sai por uma rota que não é o pop do gesto (o campo de busca fecha primeiro, depois um segundo voltar), e a página de baixo, que o gesto deixou deslizada para a esquerda e pela metade (`handleOnBackProgressed` mexe nela também), vira o topo sem que nada a devolva.

Correção: `MainActivity.settleTopLater`. Se a página deslizada saiu, 500 ms depois (a animação de saída já terminou) a página que ficou no topo volta a x 0 e opacidade 1 em 150 ms, e a sombra do voltar some. Se já está no lugar, não faz nada.

Para conferir: o mesmo roteiro da 17ª, e também com o teclado aberto e com o campo de busca aberto antes do gesto. Nenhuma página fica deslizada ou pela metade depois de 1 s.

## 4. Página do mangá, tema claro: autor e status ilegíveis sobre a capa

Repetiu? Sim. A correção da rodada 17 não segurou.

Por que não segurou: o degradê estava no `foreground` do `backdrop`. Esse lugar já tinha dono: `InkCoverPlaceholder.set(backdrop, show, band)` põe ali o corvo enquanto a capa não carrega e põe `null` quando ela carrega. O bind chama isso com `false` assim que a capa chega, então em toda página com capa o degradê era apagado. Eu não tinha procurado quem mais escrevia em `backdrop.foreground`; procurei agora e é só esse.

Correção: o degradê saiu do `foreground` e foi para o `overlay` do `backdrop` (`backdrop.overlay.add`), que ninguém mais usa. Os limites acompanham o tamanho do backdrop por um listener de layout. O overlay é desenhado antes do foreground, então o corvo, quando aparece, continua cobrindo tudo. `applyInkLayout` roda uma vez só, no `init` do holder, então o degradê não é adicionado duas vezes.

Junto: o `InkHeroScrim` recriava o `LinearGradient` a cada quadro (zerava `shaderFor` no fim do draw e usava um só Paint para as duas partes). Agora tem dois Paints, e o gradiente só é refeito quando a linha do autor muda de altura ou o backdrop muda de posição.

Para conferir: tema claro, mangá com capa clara (já carregada e vindo do cache). Autor e status com contraste de 4.5:1 ou mais. Com a capa ainda carregando, o corvo aparece normal.

## 5. Chave da aparência e temas: anel do interruptor desligado abaixo de 3:1

Repetiu? Não, é novo (a chave é da rodada 17).

Causa: o `MaterialSwitch` desligado desenha o anel e a bolinha com `colorOutline`. No visual novo, `colorOutline` é cor de linha fina: `ink_neutral_outline` (#61) nos temas de cor, `sumi_outline` em Washi/Sumi. Dá de 1.5:1 a 2.8:1.

Correção: subir `colorOutline` no tema todo mudaria também o texto dos capítulos lidos, a linha do tempo e as bordas da biblioteca, que são de propósito apagadas. Então só o interruptor ganhou um contorno próprio: `Widget.Karasu.MaterialSwitch`, com `materialThemeOverlay` que troca `colorOutline` por `ink_switch_outline` (preto a 55 % no claro, branco a 55 % no escuro). Contas: 4.4 a 4.7:1 no papel claro (Washi 4.58, superfície elevada do Washi 4.44), 4.0 a 6.1:1 no escuro. Fica no `ThemeOverlay.Karasu.Ink` (todos os temas com o visual novo) e no `Theme.Tachiyomi.Sumi` (Washi/Sumi também no visual antigo, onde a chave "Aparência nova" desligada dava 1.84).

Fica como está: Lima claro com a chave ligada (1.9), que é a cor de destaque do próprio tema, já anotado na rodada 17.

Para conferir: Configurações, Aparência, com a chave desligada, em Washi, Sumi escuro, Drácula e um tema claro neutro. O anel do interruptor desligado com 3:1 ou mais.

## Compilação

Não compilo aqui (sem SDK Android). O commit só vai para validação depois dos 4 checks do CI verdes.

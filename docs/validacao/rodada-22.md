# Rodada 22

Base: c1c0661 (rodada 21). A 21ª validação passou em A1, A2 no pop, A3, interruptor (198 medições) e regressão contra a R20. Reprovou num ponto: push durante o acomodar (tocar num item logo depois de soltar o voltar), visível na animação.

## B1. Push durante o acomodar deixava a página que sai invisível e um fantasma da página de baixo (alta, rara)

Repetiu? Não é o mesmo erro da rodada 21. A correção da rodada 21 (A2) estava certa no pop, mas apoiava o estado final em `handleOnBackCancelled`, que lê a pilha na hora em que roda. No push isso cai na página errada. É uma forma nova, que a R21 abriu ao ligar `finishBackSettleSlide` ao `onChangeStarted`.

Causa (confirmada pela validação com javap do Conductor 4.0.0-preview-4): o Router troca a pilha antes de chamar `onChangeStarted`. O fim do acomodar chamava `handleOnBackCancelled` da página deslizada, que mexe em `router.backstack[size - 2]`. Depois de um push, esse índice é a própria página deslizada (a que sai), que ia para alfa 0, e o fade de saída de 200 ms rodava sobre nada. A página de baixo de verdade nunca era tocada e ficava com o visual do gesto (x -150,9, alfa 0,52), escondida pelo fundo opaco e aparecendo em fades, também depois de voltar.

Correção (`MainActivity.putBackIfStayed`): o estado final usa as duas views capturadas no começo, nunca a pilha: página deslizada em x 0 e alfa 1, página de baixo em x 0 e alfa 0, sombra escondida com alfa 0,25. A chamada a `handleOnBackCancelled` saiu daqui. Ela não fazia nada além disso para uma página deslizada (Navegar e Recentes só fazem mais quando a folha está aberta, e aí a página não desliza nem chega neste ponto). Isso cobre também o diálogo aberto nessa janela (a página sob o diálogo fica visível) e o pop com FadeChangeHandler (pouca RAM, API 34+), em que a página que entra esmaecia deslocada e saltava no fim.

## B2. A mesma corrida 100 ms antes (média, rara)

Achado ao revisar B1, não visto pela validação. Entre soltar o dedo e o acomodar começar (os 100 ms de espera), um push não encontrava acomodar rodando. Quando a espera terminava, o topo era outra página e nada era feito: as duas páginas ficavam como o gesto deixou, com o mesmo fantasma de B1.

Correção: `putBackIfStayed` guarda o estado final pendente (`pendingPutBack`) com as views capturadas. `onChangeStarted` aplica esse estado antes de `to.alpha = 1`. Um pop da própria página deslizada fica de fora, porque é o mesmo caso do pop do próprio gesto: a troca leva as duas páginas de onde estão. Um gesto novo descarta o pendente sem aplicar, como antes (não muda A1).

## Interruptor: uma só fonte de cor

Risco apontado: o Compose lia o atributo `karasuSwitchOutline` do tema e o XML lia a cor direto. Se algum tema mudasse o atributo, os dois divergiriam. O atributo saiu (attrs.xml, Theme.Base, `LocalSwitchOutline`, `Context.switchOutline()`). `karasuSwitchColors()` e `ThemeOverlay.Karasu.SwitchOutline` leem agora o mesmo `@color/ink_switch_outline` (#FF666666 claro, #FFA6A6A6 escuro). Os valores não mudaram, então as medições da R21 continuam valendo.

## Para conferir

1. Push no acomodar: soltar o voltar sem sair da página e tocar num item entre 100 e 250 ms depois. A página que sai faz o fade inteiro, a nova entra opaca, e a página de baixo fica em x 0 e alfa 0. Voltar depois não mostra fantasma.
2. Push na espera: o mesmo tocando entre 0 e 100 ms depois de soltar.
3. Diálogo aberto nessas duas janelas: a página sob o diálogo fica visível e no lugar.
4. Pop com FadeChangeHandler durante o acomodar: a página que entra não esmaece deslocada.
5. Regressão: A1, A2 no pop, A3 e o interruptor como na R21.

Nota de compilação: sem SDK local. O CI do commit compila e roda os testes antes do pedido de validação.

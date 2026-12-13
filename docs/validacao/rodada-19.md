# Rodada 19

Base: 3df87d9 (rodada 18, validação não passou só no anel do interruptor). Pontos da 18ª validação.

## 1. Página do mangá: degradê desce com o parallax

Repetiu? Não. A correção da rodada 18 segurou (contraste 5,6 a 8,3 no claro). Isto é uma ressalva nova, visível ao rolar.

Causa (confirmada no código): o rolar move o `backdrop` para baixo (`MangaDetailsController`, `backdrop.translationY += dy * 0.25`). O overlay vai junto com o backdrop, mas a linha do autor não. A conta do degradê usava só `author.top - backdrop.top`, sem a translação, e nada redesenhava o degradê quando a translação mudava (mudar translação não invalida o conteúdo da vista).

Correção: o `InkHeroScrim` recebe também a translação do backdrop. Ele desenha com o canvas deslocado de volta para cima por essa translação (e o sólido estendido até o fim), então o degradê fica parado na altura do autor. O gradiente continua construído para a posição do texto e não é refeito ao rolar. Um `OnPreDrawListener` no backdrop invalida o degradê só quando a translação mudou desde o último quadro.

Para conferir: rolar a página do mangá devagar no tema claro com capa clara. O começo do degradê fica a 140dp acima do autor em todo quadro.

## 2. Leitor: duas pistas menores

Repetiu? Não, a correção passou. As duas pistas eram do código da rodada 18:
- A cor do "…" usava o ponto de corte antes de recuar espaços e o "·". Agora usa o ponto já recuado, então um corte que cai no " · " mantém a cor do título.
- O corte podia partir um caractere de dois chars (emoji). Agora recua um char quando o último seria a primeira metade de um par.

## 3. Interruptor desligado: anel abaixo de 3:1

Repetiu? Sim. A rodada 18 passou na bolinha e não no anel.

Por que não segurou: o anel do `MaterialSwitch` é a "decoração da trilha". O drawable dela (`mtrl_switch_track_decoration`) já tem `strokeColor = ?attr/colorOutline`, e o widget ainda aplica `trackDecorationTint` com a mesma cor em `SRC_IN`. Com uma cor translúcida (#8C, 55 %), as duas opacidades se multiplicam: 55 % x 55 % = 30 %. Por isso o anel ficou entre 1,75 e 2,3 nos temas claros, enquanto a bolinha, pintada uma vez só, passou.

Correção:
- `ink_switch_outline` virou opaco: cinza #737373 no claro e #9E9E9E no escuro. Opaco, o SRC_IN não muda nada. Contas: no claro de 3,66:1 (trilha desligada #E6E0E9) a 4,74:1 (branco), Washi 4,1 e elevado 3,68; no escuro de 3,42:1 (Drácula #44475A) a 7,8:1 (preto).
- A cor passou para um atributo do tema, `karasuSwitchOutline`, posto pela aparência nova e por Washi/Sumi. O `Widget.Karasu.MaterialSwitch` lê dele.
- Compose: os interruptores em Compose não usam o estilo XML. `KarasuTheme` agora lê o mesmo atributo e expõe `karasuSwitchColors()`, que troca a bolinha e o anel desligados por essa cor. Aplicado nos três lugares: `SwitchPreferenceWidget` (Avançado, Dados), `CategoryRuleScreen` e o passo de tema do onboarding. Sem o atributo (tema de cor antigo, aparência antiga), fica o interruptor Material normal.

Fica como está: a trilha desligada continua o cinza-violeta padrão do Material (#E6E0E9), como já era.

Para conferir: o anel do interruptor desligado com 3:1 ou mais em Washi, Padrão claro, Alucard, Drácula escuro e Sumi escuro, com a aparência nova ligada e desligada, nas telas XML (Aparência, migração) e Compose (Avançado, Dados, regras de categoria, onboarding).

## 4. Voltar: o ajuste da rodada 18 agia em todo pop

Repetiu? Não é o mesmo erro; é efeito colateral da correção da rodada 18 (ressalva conferida no código).

Causa: `putBackIfStayed` chamava `settleTopLater` sempre que a página de cima já não era a deslizada, o que inclui o pop normal do próprio gesto. Uns 600 ms depois de todo voltar, ele mexia na página do topo. Um segundo gesto nessa janela era puxado contra o dedo, e um push ou troca de aba deixava o esmaecer irregular.

Correção (`MainActivity`):
- Se logo depois do `backCallback()` a página deslizada já saiu, foi o pop do gesto. O change handler cuida das páginas e nada é agendado.
- Só quando ela continua no topo ao soltar é agendada a olhada de 100 ms. Se aí ela saiu por outro caminho e quem ficou no topo é exatamente a página que estava embaixo, a acomodação é agendada para 500 ms, e só age se essa mesma página ainda estiver no topo. Depois de um push ou troca de aba o topo é outra página e nada acontece.
- `handleOnBackStarted` cancela qualquer olhada pendente, então um novo gesto nunca é puxado.

Para conferir: dois voltar com gesto seguidos (o segundo dentro de 600 ms) sem tremida. Voltar e logo abrir outra página ou trocar de aba, com esmaecer normal. E o roteiro de mesclar da rodada 17/18 ainda volta ao lugar.

## Compilação

Não compilo aqui (sem SDK Android). O commit só vai para validação depois dos 4 checks do CI verdes.

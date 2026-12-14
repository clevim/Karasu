# Rodada 20

Base: 0aa6368 (rodada 19; a validação reprovou por pouco). Pontos da 19ª validação.

## 1. Anel do interruptor desligado: 3 de 96 medições abaixo de 3:1

Repetiu? Sim, em parte (terceira rodada neste ponto). A causa da rodada 19, a cor translúcida aplicada duas vezes, está resolvida: 93 de 96 medições passaram. Sobraram duas causas que a rodada 19 não cobriu:
- **Tom claro demais para um cartão escuro do Alucard:** #737373 dá 2,75:1 sobre o cartão #C4C4D2. Eu tinha medido sobre papel e trilha, não sobre os cartões mais escuros dos temas claros.
- **A correção só valia em parte dos temas:** o atributo `karasuSwitchOutline` estava só na aparência nova e em Washi/Sumi. Com a aparência antiga em outros temas, `karasuSwitchColors()` devolvia o interruptor Material padrão (onboarding no Alucard 2,96 e no Drácula 2,89).

Correção:
- Cores: #666666 no claro (3,33:1 no cartão #C4C4D2 do Alucard, 4,4:1 ou mais no papel e na trilha) e #A6A6A6 no escuro (3,76:1 ou mais nas superfícies do Drácula, 5,85 no fundo).
- O estilo `Widget.Karasu.MaterialSwitch` e o atributo `karasuSwitchOutline` passaram para o `Theme.Base`, então valem em todos os temas, nas duas aparências. Saíram do `Theme.Tachiyomi.Sumi` e do `ThemeOverlay.Karasu.Ink`, onde ficaram redundantes.
- `karasuSwitchColors()` usa o recurso de cor direto se algum contexto não tiver o atributo, em vez de cair no Material padrão.

Nota: "Dados" não tem interruptor (o único está comentado em `SettingsDataScreen`).

Para conferir: as mesmas 96 medições da rodada 19, mais os cartões elevados dos temas claros.

## 2. Degradê ao rolar

Passou na 19ª. Só o vazamento do item 5 mexeu nesse código.

## 3. Voltar: animações já começadas não eram canceladas

Repetiu? Não; passou na 19ª. Pista confirmada no código e não reproduzida.

Causa: `cancelBackSettle` tirava só o agendamento pendente. Os `animate()` de 150 ms que já tinham começado continuavam e podiam puxar a página durante um gesto novo.

Correção: as animações do acomodar passam por `settleAnimate`, que guarda as views animadas. `cancelBackSettle` chama `animate().cancel()` em cada uma (páginas e sombra), e daí o progresso do gesto novo posiciona a página.

Fica como está: o cancelamento roda no início de todo gesto, antes de saber se ele vai deslizar. É de propósito, porque qualquer gesto novo deve parar o acomodar.

## 4. Leitor: corte partia emoji de vários caracteres

Repetiu? Sim, em parte. A rodada 19 protegeu só os pares surrogate. Emoji com ZWJ (família) e keycap ("1⃣") são vários code points que se leem como um caractere só.

Correção: o corte agora recua para a fronteira de grafema anterior, usando `android.icu.text.BreakIterator.getCharacterInstance()` (minSdk 26), preparado em cada `setFull`.

Para conferir: títulos com 👨‍👩‍👧‍👦 e 1⃣ no ponto de corte. Ou o emoji inteiro fica, ou ele sai inteiro antes do "…".

## 5. Vazamento do OnPreDrawListener do degradê (novo, introduzido na rodada 19)

Causa: o listener era adicionado uma vez ao observer da janela e nunca removido. A cada página aberta ficava mais um, segurando o backdrop, o degradê e a capa, e rodando em todo quadro.

Correção: o listener é registrado quando o backdrop entra na janela e removido quando sai (`OnAttachStateChangeListener`), no mesmo padrão do `InkGooView`.

Para conferir: abrir e fechar várias páginas de mangá. O número de pre-draw listeners não cresce e nenhum holder antigo fica preso.

## Compilação

Não compilo aqui (sem SDK Android). O commit só vai para validação depois do build do app, do APK de teste e dos testes verdes no CI.

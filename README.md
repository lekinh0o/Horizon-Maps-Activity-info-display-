# Horizon Nav — fork com painel do motorista personalizável

> Fork de [Horizon Maps](https://github.com/benbishop028-arch/Horizon-Maps), de
> benbishop028-arch, sob a licença GPL-3.0. Este fork adiciona uma tela do
> motorista (o painel atrás do volante, ex.: Active Info Display) totalmente
> personalizável, com menus em português no celular e na multimídia.

Navegação gratuita para Android Auto e central multimídia Android. Sem anúncios,
sem conta e sem rastreamento. Você usa as suas próprias chaves gratuitas de mapa
e rota — nada passa por servidor do autor do fork.

⬇️ **[Baixar a versão mais recente](https://github.com/lekinh0o/Horizon-Maps-Activity-info-display-/releases/tag/app)**
— instale o APK e o app se atualiza a partir daí. Builds de teste também ficam
na aba **Actions** deste repositório, no artefato `HorizonNav-public-apk` de
cada execução verde (é preciso estar logado no GitHub para baixar).

⚙️ **[Todas as configurações explicadas](SETTINGS.md)** ·
🔌 **[Usar o Horizon a partir de outros apps](INTEGRATION.md)** ·
📝 **[O que mudou em cada versão](CHANGELOG.md)**

---

## As três telas

O app desenha em até três superfícies ao mesmo tempo, cada uma com o seu papel:

| Tela | Para quê |
|---|---|
| **Celular** | Buscar destino, traçar rota e fazer todos os ajustes finos, com preview ao vivo do painel. |
| **Multimídia do carro** | Mapa grande no Android Auto, busca e ajustes essenciais com alvos grandes. |
| **Painel do motorista** | Mapa ou HUD atrás do volante, **se o seu carro oferecer essa superfície** ao Android Auto. Quem decide se ela existe é o carro, não o app. |

Os ajustes do painel existem **nos dois menus** — celular e multimídia — e
mexem no mesmo valor: mudou num, vale no outro.

## Instalação

1. Baixe o APK (link acima ou artefato do Actions) e abra o arquivo.
2. Permita instalar de fontes desconhecidas, se o Android pedir.
3. Abra o Horizon Nav e siga a configuração inicial: permissão de localização,
   unidades e as suas chaves (abaixo).
4. Para dirigir sem sinal, baixe sua região nos mapas offline das configurações.
   "Perto de você" sugere a sua região, um download bem menor que o país inteiro.

Atualizações instalam **por cima** da versão anterior, preservando
configurações, chaves e registros. Não desinstale para atualizar.

### Fazer aparecer no Android Auto

O Android Auto só lista apps de fora da Play Store depois que você permite:

1. Abra as configurações do Android Auto no celular (Configurações › Aparelhos
   conectados › Android Auto, ou o app Android Auto).
2. Role até o fim e toque em **Versão** umas 10 vezes, até ligar o modo
   desenvolvedor.
3. No menu ⋮ › **Configurações do desenvolvedor**, marque **Fontes
   desconhecidas** (Unknown sources).
4. De volta às configurações do Android Auto, abra **Personalizar inicializador**
   (Customise launcher) e confirme que o **Horizon Nav** está marcado.

**Ainda não aparece?** Em alguns celulares o Android Auto ignora app instalado
direto do APK. Instale com o
[KingInstaller](https://github.com/fcaronte/KingInstaller/releases) (abra o APK
do Horizon com ele) — resolveu para a maioria. Com o AAEnabler também funciona,
mas aí atualize sempre por ele: atualizar de dentro do app tira o Horizon do
Android Auto, então o app salva as versões novas na pasta Downloads para o
AAEnabler instalar.

Celulares com GrapheneOS, LineageOS ou Android sem os apps do Google podem não
mostrar o app no Android Auto. No celular ele continua funcionando.

### Painel do motorista

Se o carro oferece a superfície de cluster ao Android Auto, o mapa aparece no
painel sozinho ao conectar. Se aparecer só o ícone do app, o carro provavelmente
não oferece essa tela a apps de navegação. Em alguns VW, a multimídia precisa
estar desbloqueada para o mapa chegar ao painel — isso é do carro, não do app.

## Suas chaves gratuitas: Mapbox e TomTom

O app não traz chave embutida: você cadastra as suas uma vez, nas configurações
de chaves e contas.

**Mapbox** (necessária para o mapa)

1. Crie conta em [account.mapbox.com](https://account.mapbox.com).
2. Em **Tokens**, copie o **Default public token** (começa com `pk.`) pelo botão
   de copiar.
3. Cole no campo Mapbox do app. Não digite à mão: um caractere errado e o
   Mapbox recusa (erro 401).

**TomTom** (recomendada: melhor busca de endereço, trânsito e segunda opinião
de rota)

1. Crie conta em [developer.tomtom.com](https://developer.tomtom.com).
2. No painel, copie sua API key (a padrão serve, com Routing e Search marcados).
3. Cole no campo TomTom do app.

As duas têm cota gratuita que o uso de uma pessoa não estoura. A mesma chave
pode ficar no celular e na multimídia. **Nunca compartilhe suas chaves** — nem
em print, nem em issue, nem em backup enviado para outra pessoa.

## Usando no dia a dia

- **Buscar e navegar:** busque o destino no celular ou na multimídia, confira a
  rota e toque em iniciar. Com as duas chaves, rotas novas são pedidas ao TomTom
  e ao Mapbox e a mais rápida vem primeiro.
- **Link do Google Maps:** compartilhe ou cole um link do Maps (inclusive o
  curto `maps.app.goo.gl`) no Horizon — ele abre como destino e **pede sua
  confirmação antes de navegar**. Colar o link na busca também funciona.
- **Sem rota:** o painel mostra a tela de espera que você escolher (frase,
  vídeo/GIF ou veículo 3D — ver abaixo).
- **Alertas:** radares, limite de velocidade, faixas de direção e chegada
  aparecem no mapa, na multimídia e no painel, cada um com seu liga/desliga.

## Personalizar o painel do motorista

No celular, o menu **Painel** mostra um preview ao vivo no topo e os ajustes em
abas (Mapa, Seta, Cartão e trajeto, Alertas), com o ajuste fino atrás de
**Avançado**. Na multimídia, a página **Painel** traz o essencial. A busca das
configurações acha qualquer controle pelo nome. Valores numéricos são ajustados
com botões **−/+**, sem sliders.

### Os três estilos

São perfis **independentes**: ativar um nunca desconfigura o outro. Cada um
guarda janela, tamanho de texto e ajustes próprios.

- **Clássico** — mapa completo no painel, com o modelo 3D do carro (inclusive
  um GLB importado por você), detalhe 3D, prédios, árvores e postes com
  liga/desliga próprios.
- **Immersive HUD** — fundo quase preto, rota e seta translúcidas de bordas
  brilhantes na cor que você escolher (Cor do HUD), cartão na mesma cor.
- **Arrow HUD** — tela preta sem mapa: seta neon grande da próxima manobra,
  distância e rua, e pill com tempo/distância restante. Com faixas ativas, as
  setas de faixa ocupam o lugar da seta grande.

Dá para ligar **Estilo por dia e noite** e deixar um estilo de dia e outro à
noite, com troca automática pelo tema do carro. A linha **"Editando: X · No
painel agora: Y"** mostra qual perfil você está editando e qual está valendo no
painel neste momento — são coisas diferentes.

### Card dividido e nome da rua na seta

Com o **Card dividido** ligado (menu Painel, nos dois menus), o cartão do painel
vira dois blocos estilo Waze, cada um com liga/desliga, posição e tamanho
próprios:

- bloco de manobra (seta e distância) em cima;
- bloco de chegada (hora e tempo restante) embaixo.

O **nome da rua atual** sai de dentro do card e vira um pill ancorado logo
abaixo da seta do carro no mapa, igual ao da multimídia, seguindo a seta o
tempo todo. Ele tem liga/desliga (**Nome da rua na seta**) e tamanho próprios,
por estilo. A cor do pill acompanha o estilo ativo: no Immersive segue a Cor do
HUD, no Clássico segue a cor do card; na multimídia ele continua azul. No Arrow
HUD, a rua continua embaixo da seta grande.

### Posição, tamanho e cor de cada peça

Cartão, mini mapa, linha do trajeto, placa de limite, alertas e elementos do
Arrow têm **posição por setas de 4 px** e **largura × altura em pixels**,
escalando a peça inteira (fundo e texto juntos). O **contêiner da tela
(overlay)** é um retângulo ajustável que define a área útil do painel — tudo
fica dentro dele — para alinhar com o display físico do seu carro.

O **deslocamento X/Y do carro/seta no mapa** (em px, passos de 4) existe em
três lugares, sempre o mesmo valor: celular **Veículo › Avançado › No mapa**,
celular **Painel › Avançado › Mapa › No mapa** e página **Painel** da
multimídia.

### Tela de espera: frase, vídeo/GIF ou veículo

Sem rota, escolha a face de espera no menu **Veículo**:

- **Frase** — "Inicie sua viagem" em neon.
- **Vídeo ou GIF** — importe um MP4, WebM ou GIF seu (até 50 MB) no celular,
  **separado para dia e noite** se quiser; um só importado vale para os dois
  turnos. Toca em loop mudo, proporcional, sem deformar.
- **Veículo** — o modelo 3D importado, respirando.

### Seu carro em 3D (GLB) e iluminação

Em **Veículo** no celular, importe um modelo `.glb` (até 20 MB): o app analisa
o arquivo e mostra o modelo em tela cheia para você confirmar antes de salvar —
modelo que não renderiza não pode ser confirmado. Sem modelo importado, vale a
frase de espera; nunca aparece um carro padrão no lugar do seu.

A **iluminação** detecta os conjuntos ópticos do modelo (farol, DRL, setas,
lanterna, freio etc. — 15 identificadores fixos) e cada um tem controle próprio
nos dois menus, com grupos conjugados (pisca-alerta, faróis, freios), template
para baixar e perfil salvo por modelo. A cor da carroceria é escolhida no app e
pinta só a lataria.

### Desempenho, FPS e Diagnóstico

- **Perfil de desempenho** (Qualidade / Equilibrado / Desempenho, padrão
  Qualidade) existe no celular e na multimídia, com perfil separado para o
  painel se quiser. O perfil só impõe tetos — nunca apaga seus ajustes
  manuais; voltar para Qualidade restaura o comportamento anterior.
- **Mostrar FPS** (menu Painel, nos dois menus, padrão desligado) mostra um
  selo com os desenhos da interface por segundo em cada tela. É uma medida
  honesta para comparar ajustes, mas **não** conta os quadros internos do mapa;
  parado, ele lê perto de zero — isso é o comportamento certo.
- **Diagnóstico** (celular, grupo Desempenho; liga/desliga também na página
  Painel da multimídia): captura de logs **desligada por padrão**. Ligada,
  grava um arquivo local com segredos, coordenadas e endereços removidos antes
  de gravar, que você pode compartilhar, salvar ou apagar. É o arquivo certo
  para anexar num relato de problema.

### Backup

Nas configurações (Sobre e backup) dá para exportar e importar suas
configurações. Atenção: **o backup contém suas chaves** — guarde como senha e
não envie para ninguém.

## Limites honestos desta versão

- Esta main usa **Mapbox**. O upstream já migrou para MapLibre, mas a migração
  deste fork foi **adiada de propósito** — não prometa nem espere MapLibre aqui
  por enquanto.
- Defeitos conhecidos herdados da base estável: com estilo por dia/noite
  ligado, o seletor do app pode mostrar só os estilos do par dia/noite; o ✓ da
  multimídia pode marcar o perfil editado, não o ativo (use a linha "Editando /
  No painel agora"); o preview pode seguir o relógio em vez do chip Dia/Noite.
- GIF de espera pode ficar gigante/esticado **sem** o contêiner (overlay)
  ligado. Com o contêiner, fica dentro da área útil.
- Assistente Gemini, registro de abastecimento/manutenção e menu Monitoramento
  **não estão nesta main** — foram experimentos fora dela e só voltam um por
  vez, se voltarem.
- Build verde não é garantia no seu carro: cada unidade declara resolução e
  superfícies próprias ao Android Auto. Se algo ficar torto, ajuste pelo
  contêiner e pelos deslocamentos em px antes de concluir que quebrou.

## Problemas comuns

- **Mapa em branco ou preto:** confira as duas chaves nas configurações.
- **Mapbox "401":** token recusado — copie de novo pelo botão de copiar.
- **"Sem sinal" mesmo com sinal:** confira data e hora da multimídia; erradas,
  toda conexão segura falha e parece falta de sinal.
- **Celular esquentando no Android Auto:** use o perfil Equilibrado ou
  Desempenho e confira o FPS com o selo ligado. Parado, o app já evita
  redesenhar quando nada mudou.
- **Painel só com o ícone:** o carro pode não oferecer a superfície de cluster;
  veja "Painel do motorista" acima.
- **Voz faltando:** confira a voz de texto para fala do aparelho; a voz neural
  Piper é opcional, desligada por padrão, e baixa a voz escolhida sob demanda.

## Relatar problema

Abra uma [issue neste repositório](https://github.com/lekinh0o/Horizon-Maps-Activity-info-display-/issues)
contando o carro, a multimídia, o estilo em uso e o que você viu — foto do
painel ajuda muito. Se puder, ligue o **Diagnóstico**, reproduza o problema e
anexe o arquivo gerado (ele já sai sem chaves, coordenadas e endereços).

## Créditos e licença

Base: [Horizon Maps](https://github.com/benbishop028-arch/Horizon-Maps), de
benbishop028-arch, e seus contribuidores. Dados de mapa © OpenStreetMap
contributors (ODbL) e serviços Mapbox/TomTom com as chaves do próprio usuário.

Este fork é software livre sob a **[GNU General Public License v3.0](LICENSE)**:
você pode usar, estudar, mudar e compartilhar; o que você construir a partir
dele e compartilhar também precisa sair sob a GPL, com o código-fonte.

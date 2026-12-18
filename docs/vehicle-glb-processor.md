# Processador universal de GLB automotivo — guia de importação

Este documento explica, passo a passo, como preparar o modelo 3D de um carro
para a iluminação dinâmica do app (Filament 1.75.1 + gltfio, módulo
`UniversalVehicleLighting`) e traz o prompt completo para passar o GLB numa
IA antes de importar.

> **Estado atual:** o importador existe no celular — Veículo →
> **Importar GLB do veículo**. O app valida o arquivo,
> analisa, detecta os conjuntos ópticos e mostra o preview respirando com o
> modelo importado; o Polo embutido continua a um toque (**Usar o Polo
> embutido**), com o perfil dele intacto. O painel do carro reflete o modelo
> escolhido e permite trocar entre embutido e importado; importar é só no
> celular.

## Passo a passo para o usuário

### 1. Pegar o GLB do carro

- Baixe o modelo em formato **GLB 2.0** (arquivo único, texturas
  incorporadas). Sites como o Sketchfab oferecem download em glTF/GLB em
  muitos modelos gratuitos.
- Confira a **licença** do modelo antes de usar ou redistribuir (autor,
  uso comercial ou não, share-alike). Guarde autor, fonte e licença — eles
  vão no perfil e no relatório.
- Prefira modelos com os conjuntos ópticos nomeados ou separados
  (farol, DRL, lanterna, neblina, setas). Quanto mais separado, melhor a
  detecção automática.
- Tamanho importa: o modelo embutido atual tem ~6 MB. O importador aceita
  até **20 MB**; acima de ~8 MB ele importa com aviso de modelo pesado
  (pode travar em centrais mais lentas). Se passar disso, peça otimização
  no passo 2.

### 2. Passar o GLB numa IA com o prompt do processador

1. Abra uma IA que aceite anexar arquivo e gerar arquivo de volta.
2. Anexe o GLB original.
3. Cole o prompt completo da seção
   [Prompt para copiar](#prompt-para-copiar--universal-glb-automotive-processor)
   abaixo, sem resumir.
4. Exija os **3 entregáveis** com estes nomes exatos:
   - `vehicle_ready_filament.glb` — modelo processado;
   - `vehicle_lighting_profile.json` — mapeamento dos conjuntos ópticos;
   - `vehicle_processing_report.md` — relatório do que foi feito e do que
     ficou pendente.
5. Se a IA devolver só texto/recomendações, cobre os arquivos: o prompt
   pede processamento de verdade, não conselho.
6. Leia o relatório: o que foi identificado, o que ficou como
   "mapeamento manual" e as limitações. Desconfie de relatório que afirma
   teste no Filament sem ter executado — o correto é declarar
   "compatibilidade estrutural glTF 2.0, sem teste de runtime".

### 3. Importar no app

Formato esperado:

- `vehicle_ready_filament.glb` (GLB 2.0, texturas incorporadas, até 20 MB);
- opcionalmente o perfil JSON — o app aceita os formatos, o dele, o descritivo e a config de iluminação v2, o
  descritivo do processador, que ele converte na importação (ver
  [Dois formatos de perfil](#dois-formatos-de-perfil-o-app-lê-os-dois)).

Fluxo real, no celular:

1. **Configurações → Veículo**.
2. Toque em **Importar GLB do veículo → Importar** e escolha o `.glb` no
   seletor de arquivos do Android. O app confere se é um GLB 2.0 íntegro,
   analisa os materiais, roda a detecção universal e já mostra o modelo
   importado respirando no preview, com o status de confiança de cada
   conjunto no editor abaixo. Arquivo inválido ou acima de 20 MB é recusado
   com mensagem, sem trocar o modelo em uso; acima de 8 MB importa com
   aviso de modelo pesado.
3. Se tiver o perfil preparado, toque em **Importar perfil de iluminação**
   e escolha o `vehicle_lighting_profile.json` — tanto faz se é o
   descritivo que a IA do passo 2 gerou ou um já no formato do app. O
   descritivo é convertido na hora (o app avisa "Perfil do processador
   convertido e importado"), conferido contra os materiais do modelo
   importado e passa a valer de imediato; perfil que nomeia material que
   este modelo não tem é recusado, sem trocar o perfil em uso.
4. Para voltar, **Usar o Polo embutido** — o modelo importado e o perfil
   dele ficam salvos, e **Usar o modelo importado** traz ele de volta. No
   painel do carro, **Modelo 3D do veículo** reflete a escolha e troca
   entre os dois; importar arquivo é só no celular.
5. Se o modelo importado falhar ao renderizar, o preview volta sozinho ao
   Polo embutido (e, se nem ele renderizar, ao sprite, como sempre).

### 4. Conferir a detecção e corrigir no editor manual

1. Abra o preview em Veículo e veja o status da detecção de cada
   conjunto (farol, DRL, lanterna, freio, ré, neblina, setas).
2. Teste cada conjunto acendendo um por um. Confira se acende a peça certa
   — e só ela. Se acender peça errada ou duas funções juntas, o material
   está compartilhado no modelo; isso é limitação do GLB, não do app.
3. No editor manual, atribua a função certa a cada material candidato
   (o destaque no preview mostra qual peça é). O mapeamento manual sempre
   vence a detecção automática.
4. Ajuste modo (desligado/automático/ligado/respiração), intensidades,
   DRL independente e neblina. De dia o automático mantém só o DRL; à
   noite, tudo.

### 5. Salvar o perfil

- Cada atribuição no editor já salva o perfil do veículo em uso (importado
  ou Polo embutido, cada um o seu), sem alterar o GLB original. **Redefinir**
  volta à detecção automática daquele modelo.
- Guarde junto os 3 entregáveis do passo 2 (GLB processado, perfil,
  relatório) — são a fonte para reimportar ou auditar depois.
- Se trocar de modelo, repita do passo 1: cada veículo tem o seu perfil,
  nenhum código novo é necessário.

## Config de iluminação v2 (colorIsolation + lighting)

O processador também pode entregar a config `profileVersion: 2` ao lado do
GLB: `colorIsolation.bodyPaintMaterials` nomeia a pintura e
`wheelMaterials` tranca roda/pneu/freio fora da cor da carroceria;
`lighting.drl` e `lighting.fog` nomeiam as peças por nó
(`left_DRL_segment_1`, `left_fog_emitter`), que o app resolve para os
materiais que esses nós vestem — DRL nos ids `drl_l`/`drl_r` pelo lado do
nó, e o neblina nos ids de farol baixo (`low_beam_l`/`low_beam_r`), que é
onde o conjunto de neblina/milha mora na lista de ids fixos. O farol pode
vir como spots `KHR_lights_punctual`: o app apaga as luzes declaradas no
GLB (elas ficariam sempre acesas, sem responder a controle nenhum) e
desenha o feixe ele mesmo — cone transparente à frente de cada farol
alto, maior, e de cada farol baixo, menor, mais largo e mais baixo —
ligado aos mesmos controles, intensidade e respiração das lentes. Para o
feixe existir o modelo precisa de algum material transparente
(`alphaMode: BLEND`, o vidro serve); sem ele as lentes acendem, mas não
há cone.

## Os quinze ids fixos

A iluminação do veículo usa quinze ids fixos, um por conjunto óptico e
lado — sem função genérica, sem canal que junta os dois lados:

`drl_l`, `drl_r`, `high_beam_l`, `high_beam_r`, `low_beam_l`,
`low_beam_r`, `turn_front_l`, `turn_front_r`, `brake_l`, `brake_r`,
`tail_l`, `tail_r`, `turn_rear_l`, `turn_rear_r`, `brake_light_trunk`

Cada id tem opção individual no app (modo e intensidade, nos dois menus)
e os conjuntos conjugados (pisca-alerta, faróis alto, faróis baixo, DRL,
freios, lanternas, setas de cada lado) só escrevem nos ids membros — não
guardam estado próprio. Id sem material no modelo não aparece no menu; o
editor de iluminação é onde ele ganha material. No editor há também
**Baixar template**: o JSON com os quinze ids vazios, para preencher e
importar de volta como perfil.

## Dois formatos de perfil (o app lê os dois)

O perfil que a IA do processador gera é **descritivo** (componentes,
status, pendências). O perfil que o **app** guarda é enxuto: id fixo →
índices de material do GLB. Na importação o app aceita os dois: o dele
vale como está; o descritivo é convertido, assim:

- cada componente com material vira os ids da semântica dele, pelo lado
  que o nome declara (`drl_left` → `drl_l`, `turn_signals_left` →
  `turn_front_l` + `turn_rear_l`, `third_brake_light` →
  `brake_light_trunk`); sem lado no nome, o material entra nos dois ids
  do par, e farol genérico entra em alto e baixo;
- o material é achado **pelo nome** (`materialName`) nos materiais do
  modelo importado — o `materialIndex` só desempata nomes repetidos —,
  então um perfil preparado contra um GLB com os materiais em outra ordem
  continua ligando nas peças certas; nome que este modelo não tem recusa
  o arquivo inteiro;
- componente em "mapeamento manual" é pendência, não mapeamento: ele não
  entra convertido nem é chutado pelo conversor. Candidato entra com a
  confiança que o status merece, visível no editor;
- um material pode vestir vários ids (óptica fundida: a mesma peça
  vermelha é lanterna e freio, o mesmo guia branco é DRL e farol baixo);
  quando mais de um id dele está aceso, vale o nível mais forte. Só a
  pintura é exclusiva: material de pintura não veste luz, e vice-versa;
- a respiração sugerida (ciclo, mínimo, máximo) é aproveitada quando o
  perfil a declara ligada; desligada, vale o padrão do app. As
  intensidades sugeridas não entram — intensidade é ajuste do app, por
  id;
- o que o descritivo não nomeou, a detecção automática preenche nos
  materiais não nomeados (a pintura, principalmente), sem nunca
  sobrescrever peça que o processador nomeou — inclusive id que ele
  deixou como pendência, se a detecção achar material para ele; o que
  nem um nem outro mapeia continua para o editor manual (passo 4);
- descritivo sem nenhuma luz mapeada é recusado com mensagem própria
  ("ainda não tem luzes mapeadas"), e arquivo que não é nenhum dos dois
  formatos continua recusado como inválido.

Exemplo do formato do app, para quem preparar um à mão (o template
baixado no editor já vem com os quinze ids):

```json
{"model":"polo_mk6",
 "lights":{"drl_l":[21],"drl_r":[21],"high_beam_l":[8],"high_beam_r":[8],
           "low_beam_l":[8,21],"low_beam_r":[8,21],
           "tail_l":[23],"tail_r":[23],"brake_l":[23],"brake_r":[23]},
 "confidence":{"drl_l":"high","high_beam_l":"high","tail_l":"high"},
 "manual":[],
 "effects":{"breathing":{"duration":3.0,"min":0.25,"max":1.0,
                          "sets":["low_beam_l","low_beam_r","tail_l","tail_r"]}}}
```

Perfis antigos, com as funções genéricas (`headlight`, `drl`,
`taillight`, `brake`, `fog`, `indicator_left`, `indicator_right`,
`paint`), continuam lendo: cada função migra sozinha para os ids dela
(farol → alto e baixo dos dois lados, freio → os três de freio, neblina
→ farol baixo, seta → dianteira e traseira do lado), e as preferências
antigas de modo e intensidade migram do mesmo jeito. `reverse` não tem
id na lista e é descartado na migração.

Regra prática: um material compartilhado entre ids acende como um só —
o nível mais forte entre os ids dele manda. Para controle independente
de verdade, o GLB precisa de materiais emissivos separados por conjunto
e lado — é isso que o passo 2 deve tentar preparar, e o relatório deve
dizer quando não foi possível.

## Exemplo real

Em [`exemplo-veiculo/`](exemplo-veiculo/) estão o relatório e o perfil de
um processamento real (Volkswagen Virtus TSI 2024, Ddiaz Design,
CC-BY-NC-SA-4.0), com a nossa validação em
[`exemplo-veiculo/VALIDACAO.md`](exemplo-veiculo/VALIDACAO.md). Resumo do
que ele ensina: o GLB estava íntegro e o relatório coerente, mas com
15 MB, ~293 mil triângulos e só dois materiais emissivos ópticos
compartilhados (`Glow_W`/`Glow_R`), sem separação esquerda/direita nem de
funções — serve como exemplo de processo, não como asset do app sem
otimização e separação dos conjuntos.

## Prompt para copiar — UNIVERSAL GLB AUTOMOTIVE PROCESSOR

Copie tudo entre as linhas, anexe o GLB e envie.

---

UNIVERSAL GLB AUTOMOTIVE PROCESSOR

Preparação automática de veículos 3D para Android / Filament

PAPEL

Você é um especialista em modelagem 3D técnica, processamento de arquivos
glTF/GLB, materiais PBR, otimização de assets automotivos e integração com
Google Filament 1.75.1.

Sua missão é receber um arquivo GLB de qualquer automóvel e entregar um
novo GLB preparado para importação direta em um aplicativo Android que
utiliza Filament 1.75.1 e gltfio.

Não quero apenas recomendações ou um relatório. Quero que você processe o
arquivo original, aplique as melhorias possíveis, gere o arquivo final e
disponibilize o download.

1. ANÁLISE AUTOMÁTICA DO GLB

Ao receber o arquivo:

1. Inspecione a estrutura completa do GLB.
2. Identifique todas as geometrias e meshes.
3. Analise os materiais e suas propriedades PBR.
4. Identifique todas as texturas e resoluções.
5. Verifique normais, tangentes e coordenadas UV.
6. Identifique a orientação e escala do veículo.
7. Analise os conjuntos ópticos.
8. Detecte componentes duplicados, materiais compartilhados e problemas
   de geometria.
9. Verifique a existência de animações e hierarquias de nós.

Não descarte informações do modelo original.

2. IDENTIFICAÇÃO UNIVERSAL DOS COMPONENTES

Identifique automaticamente, quando possível:

Carroceria: capô, para-choques, portas, para-lamas, porta-malas, teto,
retrovisores, grade frontal.

Iluminação dianteira: farol esquerdo, farol direito, projetores, DRL,
setas, faróis de neblina.

Iluminação traseira: lanternas esquerdas e direitas, luz de posição, luz
de freio, luz de ré, setas, terceira luz de freio.

Outros componentes: rodas, pneus, discos de freio, pinças, vidros,
cromados, detalhes internos.

Utilize nomes, materiais, texturas, posição espacial, geometria e
simetria. Não invente componentes que não existam no modelo.

3. REFINAMENTO DOS MATERIAIS

Melhore a qualidade visual sem descaracterizar o veículo. Aplicar quando
tecnicamente possível: pintura automotiva com acabamento metálico; verniz
com reflexos realistas; vidros com transparência adequada; cromados com
reflexão metálica; pneus com acabamento de borracha; plásticos com
roughness apropriado; lentes ópticas com aparência cristalina; refletores
internos com acabamento cromado.

Preservar as texturas originais e evitar alterações destrutivas. Não
modificar a cor original do veículo sem autorização.

4. SISTEMA UNIVERSAL DE ILUMINAÇÃO

Preparar materiais independentes para: farol baixo, farol alto, DRL,
lanternas, freio, ré, setas, pisca-alerta, neblinas.

Quando houver geometria apropriada, separar os conjuntos em meshes ou
primitivas independentes. Criar materiais emissivos para cada conjunto,
mantendo a aparência original quando desligado.

Não adicionar círculos, lentes ou projetores externos arbitrários. Não
deslocar elementos ópticos para fora das carcaças. Quando a geometria
original não permitir separação confiável, preservar o modelo e indicar a
necessidade de mapeamento manual.

5. SISTEMA DE ANIMAÇÃO

Preparar os componentes para controle em tempo real pelo aplicativo.

Configuração padrão sugerida: respiração dos faróis com ciclo de
3 segundos, intensidade mínima de 25% e máxima de 100%; respiração das
lanternas suave; DRL com emissão branca; freio com emissão vermelha
intensificada; ré com emissão branca; setas com emissão âmbar
intermitente.

IMPORTANTE: não afirmar que uma animação está funcionando apenas porque o
material emissivo foi preparado. O GLB deve conter os materiais e a
organização necessários para que o aplicativo controle a iluminação por
MaterialInstance no Filament. Quando for possível criar animações nativas
compatíveis com glTF, documentar sua finalidade e compatibilidade.

6. PADRONIZAÇÃO PARA FILAMENT 1.75.1

Preparar o arquivo para Android nativo, Filament 1.75.1, gltfio, GLB 2.0.
Verificar: materiais compatíveis, texturas incorporadas, referências
corretas, hierarquia de nós, escala coerente, orientação do veículo,
normais, índices de primitivas, integridade do arquivo.

Não utilizar extensões sem verificar sua compatibilidade com a versão
especificada do Filament. Evitar dependência de shaders externos.

7. OTIMIZAÇÃO

Priorizar qualidade visual, mantendo bom desempenho no mapa 3D. Limite
padrão: 20 MB.

Se o modelo exceder esse limite: otimizar texturas; remover dados
realmente redundantes; otimizar geometria sem comprometer silhueta;
preservar detalhes ópticos; evitar redução excessiva de resolução.

Se a qualidade exigir ultrapassar 20 MB, informar o tamanho final e
justificar. Não sacrificar faróis, lanternas, rodas ou detalhes externos
importantes para atingir um tamanho arbitrário.

8. METADADOS E MAPEAMENTO UNIVERSAL

Adicionar metadados organizados para facilitar a integração com o módulo
UniversalVehicleLighting. Criar uma identificação semântica dos
componentes: headlights_left, headlights_right, drl_left, drl_right,
taillights_left, taillights_right, brake_lights, reverse_lights,
turn_signals_left, turn_signals_right, fog_lights_left, fog_lights_right.

Utilizar nomes reais e identificadores válidos do GLB. Não criar
referências para meshes inexistentes. Quando não houver identificação
confiável, registrar como pendente de mapeamento manual.

9. VALIDAÇÃO OBRIGATÓRIA

Antes de entregar: exportar o GLB; reabrir o arquivo exportado; verificar
integridade estrutural; verificar se todas as texturas estão
incorporadas; conferir quantidade de meshes e materiais; conferir
referências de primitivas; verificar materiais emissivos; verificar
dimensões e orientação; comparar o modelo final com o original; confirmar
compatibilidade estrutural com glTF 2.0.

Não declarar validação visual em Filament se não tiver executado um teste
real no Filament.

10. ENTREGÁVEIS OBRIGATÓRIOS

Entregar:

- `vehicle_ready_filament.glb` — pronto para importação pelo gltfio.
- `vehicle_lighting_profile.json` — identificação do veículo, componentes
  encontrados, meshes associados, materiais associados, funções de
  iluminação, componentes pendentes, intensidades sugeridas,
  configurações de respiração. Cada componente identificado deve trazer
  `semantic`, `status`, `materialName` e `materialIndex` do GLB entregue:
  é por esses campos que o aplicativo converte o perfil descritivo na
  importação, achando cada material pelo nome no modelo importado.
- `vehicle_processing_report.md` — características do arquivo original,
  alterações realizadas, melhorias de materiais, componentes
  identificados, componentes não identificados, otimizações, tamanho
  original e final, validações realizadas, limitações encontradas.

11. REGRAS FUNDAMENTAIS

- Não inventar geometrias.
- Não remover detalhes importantes.
- Não deformar a carroceria.
- Não alterar a identidade visual do veículo.
- Não deixar componentes ópticos para fora das carcaças.
- Não destruir materiais originais.
- Não substituir texturas por materiais genéricos.
- Não afirmar que funcionalidades foram testadas sem testá-las.
- Não entregar apenas instruções: processar o arquivo e gerar os
  entregáveis.

RESULTADO FINAL

Quero receber um pacote de veículo 3D preparado para meu aplicativo
Android. O GLB deve estar organizado, otimizado, com materiais PBR
preservados, conjuntos ópticos mapeados sempre que possível e pronto para
receber controles de iluminação do UniversalVehicleLighting no Filament
1.75.1. O processamento deve ser repetível para qualquer novo GLB
automotivo enviado, sem depender de uma marca ou modelo específico.

---

## Checklist de aceitação do pacote recebido

- [ ] Os 3 arquivos vieram, com os nomes exatos.
- [ ] O relatório declara o que **não** foi testado (runtime Filament).
- [ ] Conjuntos ópticos identificados têm material emissivo próprio, ou o
      relatório explica por que não deu para separar.
- [ ] Pendências de mapeamento manual estão listadas, sem invenção.
- [ ] Licença, autor e fonte do modelo estão no perfil e no relatório.
- [ ] Tamanho final justificado se passar de ~8 MB (custo no APK).

<!-- ci retrigger: build 111 failed at checkout (runner network) -->

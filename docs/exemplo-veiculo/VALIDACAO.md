# Validação do exemplo — Virtus TSI 2024 processado

Validação estática do pacote de exemplo (inspeção do GLB como dado; nada
compilado, nenhum código do app executado, nenhum teste de runtime no
Filament). Arquivos recebidos: `vehicle_ready_filament.glb`
(14.988.136 B, SHA256
`9ec85b5f59e77a551db87819fd738f4022ba3030a6f870029330b177aa7386d9`),
`vehicle_lighting_profile.json`, `vehicle_processing_report.md` — os dois
últimos estão nesta pasta; o GLB **não** foi incluído no repositório
(motivos abaixo).

## O que confere

- GLB íntegro: magic `glTF`, versão 2, comprimento total = tamanho do
  arquivo; chunks JSON (241.048 B) + BIN (14.747.060 B).
- Contagens do relatório/perfil batem com o arquivo: 352 nós, 156 meshes,
  38 materiais, 33 texturas, 33 imagens (todas incorporadas em
  bufferViews), 0 animações, 0 skins.
- Referências de material das primitivas válidas; POSITION e NORMAL nos
  156 meshes; TEXCOORD_0 em 148; TANGENT em 68 — como o relatório declara.
- Identificadores do perfil são reais: material 8 `Glow_W` (emissivo
  ~0,94 branco) na mesh 21 `Ext Headlight#Glow DRL_Glow_W_0`; material 11
  `Glow_R` (emissivo vermelho) nas meshes 31 e 72. Extras
  `universalVehicleLighting` presentes nos nós ópticos e nos dois
  materiais, e autor/licença/fonte nos extras do asset.
- Relatório honesto: declara que não houve teste no Filament/Android, que
  a respiração é sugestão para o app e que a escala não foi normalizada.

## Ressalvas encontradas

- **É outro carro**: Volkswagen Virtus TSI 2024 (Ddiaz Design,
  CC-BY-NC-SA-4.0), não o Polo do asset atual.
- **Peso**: 14.988.136 B e ~293 mil triângulos (soma dos índices). Em
  base64 seriam ~20 MB — umas 13 partes no limite de push (~2 MB/arquivo)
  — e o APK cresceria ~9 MB além do GLB atual do Polo (6,0 MB). Sem
  otimização (decimação, interior, texturas), não serve como asset
  embarcado.
- **Luzes compartilhadas**: só dois materiais emissivos ópticos,
  `Glow_W` (8) e `Glow_R` (11), sem separação esquerda/direita e sem
  distinguir farol/DRL nem lanterna/freio; ré, setas e neblina sem emissor
  identificável. Controle independente por conjunto não é possível neste
  arquivo sem separar a geometria — o perfil marca isso como mapeamento
  manual, corretamente.
- **Nós do perfil são os pais**: `nodeIndex` 55/76/167 são nós de grupo
  sem mesh própria; a mesh está no nó filho (56/77/168). Quem consumir o
  perfil precisa descer um nível.
- **Emissivos não citados**: materiais 32/33 (`Display_2`/`Display_1`,
  emissivo branco, telas do interior) não aparecem no relatório nem no
  perfil. Não são ópticos externos, mas a detecção automática do app pode
  olhar para eles — o editor manual resolve.
- **Extensões**: `KHR_materials_specular`, `KHR_materials_clearcoat`,
  `KHR_materials_transmission`, `KHR_texture_transform` em uso (nenhuma
  obrigatória). Compatibilidade com o gltfio 1.75.1 só se confirma no
  aparelho; o relatório não as menciona.
- **Formato do perfil ≠ formato do app**: o JSON do processador é
  descritivo (`components`, `status`); o app lê função → índices de
  material (`lights`). A conversão do que dá para mapear está em
  `vehicle_lighting_profile_app.json` nesta pasta — ilustrativa, com
  confiança baixa onde o material é compartilhado.

## Veredito

Pacote válido como **exemplo do processo** (relatório + perfil coerentes,
GLB íntegro, limitações declaradas). Não entra como asset do app: carro
diferente, 15 MB sem otimização e conjuntos ópticos sem separação. Para
virar asset, precisaria do mesmo pipeline do Polo: otimizar, separar os
conjuntos por posição com materiais emissivos próprios e só então dividir
o base64 em partes.

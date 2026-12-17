# Relatório técnico — Universal GLB Automotive Processor

## Identificação
- Veículo: 2024 Volkswagen Virtus TSI
- Origem declarada: https://sketchfab.com/3d-models/2024-volkswagen-virtus-tsi-2678bb3bfbe1482cb6faa084674e100b
- Autor declarado: Ddiaz Design (https://sketchfab.com/ddiaz-design)
- Licença declarada: CC-BY-NC-SA-4.0 (http://creativecommons.org/licenses/by-nc-sa/4.0/)

## Arquivo e estrutura
- Original: `2024_volkswagen_virtus_tsi.glb` — 14,986,552 bytes (14.29 MiB).
- Final: `vehicle_ready_filament.glb` — 14,988,136 bytes (14.29 MiB).
- GLB 2.0; 352 nós, 156 meshes, 38 materiais, 33 texturas, 33 imagens.
- Animações: 0; skins: 0.
- Imagens: 33 de 33 incorporadas em bufferViews.
- Resoluções detectadas: 16×32 (4), 32×32 (8), 64×8 (1), 64×64 (7), 128×64 (1), 128×128 (3), 256×32 (1), 256×256 (2), 512×512 (3), 1024×512 (3).

## Componentes ópticos identificados
- `Ext Headlight` contém geometria de vidro e um candidato DRL (`Glow DRL`, mesh 21, material `Glow_W`).
- `Ext Taillight` contém vidro e emissor vermelho (`Glow Red`, mesh 31, material `Glow_R`).
- `Ext Trunk Lid#Glow Red` (mesh 72, material `Glow_R`) foi marcado apenas como possível luz vermelha adicional/terceira luz de freio; requer confirmação visual.
- A nomenclatura não separa com confiança os conjuntos esquerdo/direito nem distingue todas as funções (freio/posição, ré, setas, neblina). Essas funções permanecem pendentes no perfil JSON.

## Materiais e alterações
- Os materiais emissivos existentes `Glow_W` e `Glow_R` foram preservados.
- Não foi alterada a cor da carroceria, nem os fatores PBR originais, texturas, transparências, geometria ou UVs.
- Foram adicionados metadados `extras.universalVehicleLighting` aos nós ópticos candidatos e aos materiais emissivos.
- Nenhum material emissivo novo foi inventado e nenhum componente foi deslocado.

## Otimização
- O original já está abaixo do limite padrão de 20 MB (14.29 MiB); não foi feita redução de texturas ou geometria.
- O arquivo final cresceu apenas pela inclusão de metadados JSON.
- Payload BIN preservado byte a byte.

## Validações executadas
- Cabeçalho GLB, versão 2 e comprimento total conferidos.
- JSON reaberto após exportação.
- Buffer BIN reaberto e tamanho conferido.
- Todas as 33 imagens possuem referência a bufferView; os dados permanecem incorporados.
- Todas as primitivas referenciam índices válidos de mesh/material/accessor.
- Os 156 meshes possuem atributo POSITION e NORMAL.
- UV0 disponível em 148 meshes; tangentes disponíveis em 68 meshes.
- Hierarquia, nós, materiais e dados binários originais preservados.
- Estrutura compatível com glTF 2.0 em inspeção estrutural.

## Limitações
- Não foi executado teste de renderização/importação no Filament 1.75.1 nem no Android.
- Não foi criada animação glTF. A respiração de 3 segundos é uma sugestão para implementação no aplicativo, controlando emissive intensity por `MaterialInstance`.
- A atribuição funcional dos emissores exige confirmação visual e associação dos nós/materiais no UniversalVehicleLighting.
- A escala física/unidade de origem não foi normalizada para evitar alterar o tamanho aparente do veículo sem uma referência confiável.

## Resultado
O GLB mantém o conteúdo original e recebe metadados semânticos iniciais. Está estruturalmente preparado como GLB 2.0 para teste de importação com gltfio; não se declara teste real em Filament.

# Exemplo de veículo processado

Saída real do prompt em [`../vehicle-glb-processor.md`](../vehicle-glb-processor.md)
para um Volkswagen Virtus TSI 2024 (Ddiaz Design, CC-BY-NC-SA-4.0):

- `vehicle_processing_report.md` — relatório técnico do processamento;
- `vehicle_lighting_profile.json` — perfil descritivo gerado pelo
  processador;
- `vehicle_lighting_profile_app.json` — conversão ilustrativa para o
  formato que o app lê (função → índices de material);
- `VALIDACAO.md` — nossa validação estática do pacote e por que o GLB de
  15 MB não entrou no repositório como asset.

O `vehicle_ready_filament.glb` do exemplo (14.988.136 B, SHA256
`9ec85b5f59e77a551db87819fd738f4022ba3030a6f870029330b177aa7386d9`) ficou
fora do repo de propósito: carro diferente do embarcado, sem otimização e
com os conjuntos ópticos em materiais compartilhados. Ver `VALIDACAO.md`.

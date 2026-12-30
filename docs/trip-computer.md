# Computador de bordo (V2)

Abra **Viagem** no cabeçalho do dashboard. O diálogo permanece na mesma Activity,
de modo que o GPS nativo ou o receptor autenticado do celular continuam ativos.
**Zerar viagem** limpa imediatamente ambos os acumuladores; **Voltar** fecha o painel.

## O que é medido

- Distância estimada pela integração trapezoidal da velocidade GPS em m/s.
- Duração monitorada: soma dos intervalos aceitos; não é o tempo de relógio da viagem.
- Média: distância estimada dividida pela duração monitorada, incluindo paradas.
- Intervalos com os dois extremos abaixo de 1 km/h contam como parados; os demais
  contam como movimento. Transições são estimativas, não medições instantâneas.

Uma leitura isolada não gera distância nem uma média. Velocidade inválida
não passa a ser zero. As leituras vêm das políticas de validação do velocímetro,
mas não da sua exibição arredondada ou do cache de tela.

Somente observações com menos de 2 s, separadas por 0,3 a 2,5 s, entram na estimativa.
Pausas, perda de dados, troca de fonte, reconexão e frames do celular pulados
interrompem a integração. O tempo do celular é aproximado pela recepção menos a
idade do fix; reenviar a observação normalmente não gera novo intervalo.
Não há extrapolação durante lacunas. O coletor funciona apenas com o dashboard
ativo. Abrir outro aplicativo pausa a coleta; retornar retoma a partir de uma
nova leitura. A sessão fica somente na memória da Activity e pode ser perdida
quando ela for recriada ou o processo for encerrado.

Dados explicitamente simulados pelo Companion, GPS mock e emuladores Android
ranchu/goldfish usam um acumulador separado com indicação TESTE. O painel mostra
o acumulador da última fonte observada. Isso não detecta todo sinal GPS falsificado.
Nenhuma coordenada, rota, consumo, RPM, autonomia ou informação de ECU é registrada
pelo computador de bordo. Não substitui o odômetro do veículo.

## Validação

Execute os testes de unidade e instrumentados. No emulador, ative GPS pelo
celular e use o simulador Java documentado em phone-gps-bridge.md. Abra Viagem
e confirme que o rótulo TESTE aparece, a distância aumenta somente com leituras
válidas, parar o simulador pausa a contagem, e zerar elimina os acumuladores.
Não use velocidades sintéticas como evidência de teste físico.

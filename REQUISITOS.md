# Calendário com previsão do tempo

## Objetivo

Permitir que cada pessoa crie uma conta, agende eventos de qualquer tipo e consulte a previsão do tempo no calendário.

## Conflitos de horário

- Cada conta começa no fuso de São Paulo (`America/Sao_Paulo`). A preferência pode ser alterada e persiste após novo login. Eventos com horário preservam o instante e o fuso em que foram cadastrados.
- Uma conta pode ter vários compromissos no mesmo dia, desde que os horários reservados não se sobreponham, nem parcialmente. A regra vale ao criar e editar eventos.
- Se um evento vai das 9h às 10h, outro pode começar às 10h, mas não às 9h30.

### Eventos de dia inteiro

- Ao criar ou editar cada evento de dia inteiro, o usuário escolhe se ele bloqueia a data.
- Sem bloqueio, o evento pode aparecer junto de qualquer outro, inclusive em um dia reservado.
- Com bloqueio, o evento impede outra reserva de dia inteiro na mesma data e qualquer compromisso com horário que ocupe parte desse dia.
- A data permanece a mesma quando a conta muda de fuso. Para verificar conflitos, considerar o início da data até o início do dia seguinte no fuso da conta. Compromissos que terminam ou começam exatamente nos limites externos são permitidos.

## Privacidade e compartilhamento

- Cada evento é privado por padrão. Apenas a conta que o criou pode vê-lo inicialmente.
- Outra conta só pode visualizar o evento se o proprietário conceder permissão.
- O backend deve verificar a permissão tanto ao listar eventos quanto ao consultar um evento diretamente pelo ID.
- Cada compartilhamento identifica uma conta destinatária. Por padrão, ela recebe apenas leitura. Edição, exclusão e compartilhamento são permissões independentes. A revogação afeta somente a conta selecionada.
- Um evento compartilhado aparece no calendário do destinatário sem reservar horário. Mesmo um evento que bloqueia o dia inteiro para o proprietário deixa o destinatário livre para marcar compromissos na mesma data.
- O acesso é verificado a cada consulta. Revogar a leitura retira o acesso já na próxima requisição, inclusive com o mesmo JWT.

## Previsão do tempo

- Usar a [Open-Meteo](https://open-meteo.com/en/docs) e priorizar a previsão de chuva. A escolha pressupõe uso não comercial, dentro dos [limites do plano gratuito](https://open-meteo.com/en/pricing). Exibir o crédito com link para a Open-Meteo junto da previsão.
- A localização é opcional. Ao criar ou editar um evento, a pessoa poderá buscar uma cidade pelo nome e escolher entre resultados com estado ou região e país. Usar a [busca de localidades da Open-Meteo](https://open-meteo.com/en/docs/geocoding-api), com crédito ao GeoNames. Guardar as coordenadas e o fuso da cidade selecionada na tabela `localizacao`. Não presumir a cidade pelo fuso da conta.
- Para eventos com horário, destacar a maior probabilidade horária de precipitação nas horas que se sobrepõem ao evento. Mostrar a faixa de maior risco no horário local da cidade e o volume previsto de chuva e pancadas em milímetros por hora consultada. Identificar intervalos completos quando o evento cobrir só parte de uma hora.
- Para eventos de dia inteiro, usar a data cadastrada no fuso da cidade. Mostrar a maior probabilidade horária de precipitação do dia e o total previsto de chuva e pancadas em milímetros, independentemente do bloqueio da agenda.
- Distinguir precipitação, que pode incluir neve, de chuva. O percentual máximo se refere a uma hora, não à probabilidade acumulada do evento. Não converter dados ausentes em zero.
- Sem localização, fora do alcance da previsão ou com falha do provedor, manter o evento utilizável e indicar o motivo da indisponibilidade. Enviar ao provedor somente os dados necessários à busca ou à previsão, sem identificar o evento ou os usuários.

## Autenticação

- Armazenar as senhas como hashes usando um algoritmo próprio para senhas, com custo computacional ajustável para tornar cada tentativa de verificação demorada.
- Usar e-mail e senha para entrar. No cadastro e no login, remover espaços nas extremidades do e-mail e ignorar diferenças entre maiúsculas e minúsculas, seguindo o índice de unicidade de `conta`.
- Verificar a senha contra o hash e exigir conta ativa. Retornar a mesma mensagem de credenciais inválidas para e-mail desconhecido, senha incorreta ou conta inativa.

### Sessões e tokens

1. Cada login bem-sucedido cria uma sessão independente com validade máxima de 30 dias a partir do login. Emitir um JWT de acesso e um token de renovação.
2. O JWT vale por 15 minutos ou até a expiração da sessão, o que ocorrer primeiro. Usar o UUID da conta em `sub` e o UUID da sessão em `sid`.
3. Em cada requisição protegida, validar assinatura, algoritmo permitido, emissor, público e expiração. Consultar o banco para confirmar que a sessão pertence à conta, continua válida e a conta está ativa. Verificar as permissões do evento separadamente.
4. Para renovar, exigir um token de renovação aleatório de uso único. Guardar apenas seu hash em `sessao.refresh_token_hash`. Em uma operação atômica, verificar a conta ativa, a sessão válida e o hash atual e substituí-lo pelo hash do novo token. Emitir um novo JWT e entregar o novo token de renovação somente após o sucesso da operação. A renovação mantém a data de expiração original da sessão.
5. Sair encerra apenas a sessão atual. Sair de todos os dispositivos, alterar a senha ou desativar a conta revoga todas as sessões da conta. Registrar a revogação em `revogado_em`. A partir da próxima requisição, rejeitar tanto o JWT quanto o token de renovação das sessões revogadas.

**Critérios de aceite** — Um JWT expirado não acessa rotas protegidas. Uma sessão válida permite renovar sem digitar a senha. Duas renovações simultâneas com o mesmo token devem produzir apenas um sucesso. Após sair em um dispositivo, o outro continua autenticado. Após 30 dias é necessário entrar novamente.

Referências técnicas para a implementação incluem a [validação de JWTs](https://www.rfc-editor.org/rfc/rfc8725.html#section-3) e a [rotação de tokens de renovação](https://www.rfc-editor.org/rfc/rfc9700.html#section-4.14.2). Os prazos são escolhas do projeto.

## Banco de dados

O calendário usa PostgreSQL. O banco local se chama `CalendarWeather`. O Flyway mantém o esquema `calendario` pelas [migrações SQL](src/main/resources/db/migration).

As reservas ocupam intervalos com início inclusivo e fim exclusivo. Uma mudança de fuso recalcula as reservas de dia inteiro. Se isso gerar conflito, o banco rejeita a mudança e mantém o fuso anterior.

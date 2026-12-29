# Plano de ação do calendário

**Meta da primeira versão** — Uma pessoa consegue entrar na conta, organizar eventos privados sem conflitos, compartilhar um evento, revogar o acesso e consultar a previsão do tempo pelo calendário.

As caixas deste plano indicam trabalho concluído. Os [requisitos do produto](REQUISITOS.md) e as [16 convenções aprovadas](ReqCodigo.md) orientam a implementação. A ordem abaixo é uma proposta.

## Ponto de partida

O projeto usa Spring Boot e PostgreSQL. O banco local é `CalendarWeather`.

As regras de horário podem ser testadas sem depender do banco.

## 1. Regras de horário

- [x] Configurar o Gradle e a IDE para executar com JDK 25.
- [x] Escrever testes parametrizados para intervalos inválidos, sobreposição parcial e total, horários consecutivos, virada do dia e fusos diferentes.
- [x] Implementar a validação de início e fim e a comparação dos intervalos por instante, sem iniciar o Spring. Substituir o modelo local dos testes pelo tipo de domínio.
- [x] Permitir que o usuário escolha o bloqueio por evento de dia inteiro. Representar a data com `LocalDate` e testar os dois modos.

**Como verificar** — Dado um evento das 9h às 10h, recusar outro das 9h30 às 10h30 e aceitar um das 10h às 11h. Repetir com horários equivalentes em fusos diferentes. Executar os testes de domínio separadamente enquanto o teste de contexto depender do banco.

**Etapa concluída** — Os testes de [intervalos](src/test/java/luiz/calendarweater/evento/IntervaloEventoTest.java) e [dias inteiros](src/test/java/luiz/calendarweater/evento/DiaInteiroTest.java) verificam as regras de domínio sem iniciar o Spring. Execute `.\gradlew.bat test --tests "luiz.calendarweater.evento.*"`.

## 2. Persistência e ambiente de testes

- [x] Escolher o banco de dados. Usaremos PostgreSQL.
- [x] Configurar a conexão local, manter credenciais fora do repositório e versionar o esquema com Flyway.
- [x] Configurar Testcontainers com PostgreSQL 19 e conectar o teste de inicialização a uma instância isolada.

A aplicação usa o PostgreSQL local em `localhost:5432/CalendarWeather`. A suíte completa usa Docker para criar um PostgreSQL descartável, separado do banco local.

**Como verificar** — Executar `.\gradlew.bat test` com JDK 25. O contexto deve iniciar sem depender de dados ou credenciais pessoais.

## 3. Contas e autenticação

- [x] Definir login por e-mail e as [regras de expiração, renovação e revogação](REQUISITOS.md#sessões-e-tokens).
- [x] Implementar cadastro, verificação de senha com `PasswordEncoder`, login com emissão de JWT, renovação e revogação de sessões. Proteger as rotas privadas. Ver [rotas e configuração](AUTENTICACAO.md).
- [x] Usar `America/Sao_Paulo` como fuso inicial e permitir alterar a preferência da conta.

**Como verificar** — Cadastrar uma conta, entrar e usar o token emitido para consultar a própria conta. Rejeitar senha incorreta e tokens ausentes, inválidos ou expirados. Confirmar que a mudança de fuso persiste após novo login.

## 4. Calendário privado

- [x] Criar, consultar, editar e excluir eventos. Obter o proprietário da sessão autenticada e filtrar as consultas pela conta. Ver [API de eventos](EVENTOS.md).
- [x] Listar eventos por período, incluindo os que começaram antes e continuam no período exibido.
- [x] Aplicar a regra de horários na criação e na edição, excluindo da comparação o evento em edição. Garantir a regra também em gravações concorrentes.
- [x] Validar os dados de entrada e padronizar os erros da API com `ProblemDetail`. Ver [validação e erros](EVENTOS.md#validação-e-erros).

**Como verificar** — Duas contas podem reservar o mesmo horário de forma independente. Para duas tentativas simultâneas na mesma conta e horário, apenas uma deve ser aceita e persistida. A troca de fuso deve preservar o instante do evento e a data de eventos de dia inteiro.

## 5. Compartilhamento

- [x] Eventos compartilhados não ocupam horário na agenda de quem recebe acesso, inclusive nos dias inteiros.
- [x] Implementar concessão e revogação de leitura pelo proprietário. Verificar separadamente os direitos de visualizar, editar, excluir e compartilhar. Ver [compartilhamento de leitura](EVENTOS.md#compartilhamento-de-leitura).
- [x] Automatizar o cenário com duas contas do item 15 do guia, cobrindo lista completa, filtro por período e consulta por ID antes, durante e após a permissão. Ver [EventoApiTest](src/test/java/luiz/calendarweater/evento/EventoApiTest.java).

**Como verificar** — B só vê o evento de A durante a vigência da permissão de leitura. Nesse período, B não pode editar, excluir nem repassar o acesso. A revogação deve valer na próxima consulta de B com o mesmo JWT.

## 6. Previsão do tempo

- [x] Escolher a Open-Meteo, com busca opcional por cidade e destaque para chuva. Para dia inteiro, exibir o pico de probabilidade horária de precipitação e o total de chuva previsto na data local. Ver [requisitos da previsão](REQUISITOS.md#previsão-do-tempo).
- [x] Consultar a previsão para o local e a data do evento. Enviar ao provedor apenas os dados necessários à consulta. Ver [localização e previsão de chuva](EVENTOS.md#localização-e-previsão-de-chuva).
- [x] Tratar ausência de localização, datas fora do alcance, demora e indisponibilidade do serviço. Ver [motivos de indisponibilidade](EVENTOS.md#quando-a-previsão-está-indisponível).

**Como verificar** — Simular o provedor em um servidor HTTP local, inspecionar os dados enviados e confirmar que o evento pode ser salvo e consultado mesmo sem previsão.

## 7. Interface e validação da primeira versão

- [x] Servir a interface em HTML, CSS e JavaScript pelo Spring Boot.
- [x] Integrar cadastro, login, preferência de fuso, calendário por período e formulário de eventos.
- [x] Exibir a opção de bloquear a data em eventos de dia inteiro, conflitos de horário, controles de compartilhamento e previsão disponível ou indisponível.
- [x] Documentar [como iniciar a aplicação e executar os testes](README.md) em um ambiente novo.

**Como verificar** — Pela interface, realizar o fluxo completo da primeira versão com duas contas, da criação do evento à revogação do acesso. Repetir a consulta com o provedor meteorológico indisponível.

## A cada entrega

Executar `.\gradlew.bat test` com JDK 25, registrar falhas ou limitações e incluir um teste de regressão para cada bug corrigido. Marcar as tarefas concluídas e registrar nos documentos correspondentes as decisões tomadas.

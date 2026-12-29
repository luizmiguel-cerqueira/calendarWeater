# Guia de código do calendário

Antes de programar, leia [REQUISITOS.md](REQUISITOS.md) para entender o comportamento esperado. Este guia reúne propostas técnicas para revisão. As caixas marcadas indicam convenções aprovadas pelo responsável pelo projeto. Deixe novas sugestões desmarcadas.

## Organização dos pacotes

- [x] **01.** Organizar primeiro por domínio funcional e depois por responsabilidade. Por exemplo, colocar a entidade de evento em `evento.entity`. Criar cada pacote quando houver código para ele.

Exemplo a partir de `src/main/java/luiz/calendarweater/`

```text
calendarweater/
├── CalendarWeaterApplication.java
├── conta/
│   ├── entity/Conta.java
│   ├── repository/ContaRepository.java
│   └── service/ContaService.java
├── evento/
│   ├── controller/EventoController.java
│   ├── dto/CriarEventoRequest.java
│   ├── dto/EventoResponse.java
│   ├── entity/Evento.java
│   ├── repository/EventoRepository.java
│   └── service/EventoService.java
├── previsao/
│   ├── client/PrevisaoClient.java
│   └── service/PrevisaoService.java
└── seguranca/
    └── SecurityConfig.java
```

- [x] **02.** Usar nomes de negócio em português sem acentos nos identificadores e sufixos técnicos como `Service` e `Repository`. Usar minúsculas nos pacotes, `PascalCase` nas classes e `camelCase` nos métodos e variáveis.
- [x] **03.** Deixar o HTTP no controller, as regras de negócio e transações no service, as consultas no repository e a comunicação com APIs externas no client.
- [x] **04.** Injetar dependências pelo construtor. Criar interfaces quando houver uma necessidade concreta, como permitir a troca do provedor meteorológico.

## API e dados

- [x] **05.** Separar os DTOs de entrada e saída das entidades. Preferir `record` para DTOs simples e aplicar Bean Validation na entrada. Validar no serviço regras como o término do evento ser posterior ao início.
- [x] **06.** Centralizar erros HTTP com `@RestControllerAdvice` e `ProblemDetail`. Retornar mensagens úteis sem expor detalhes internos.
- [x] **07.** Usar o fuso de São Paulo (`America/Sao_Paulo`) por padrão e permitir que o usuário altere essa preferência na conta. Para eventos com horário, preservar o instante e o fuso do evento. Para eventos de dia inteiro, usar `LocalDate` para evitar mudanças de dia ao converter fusos.
- [x] **08.** Ao criar ou editar um evento, rejeitar sobreposição total ou parcial de horários reservados pela mesma conta. Há conflito quando `novoInicio < fimExistente && novoFim > inicioExistente`. Na edição, excluir da comparação o próprio evento. Permitir eventos consecutivos.
  - Respeitar a escolha `bloqueiaDia` de cada evento de dia inteiro. Ignorar eventos sem bloqueio na verificação de conflitos. Para os que bloqueiam, usar o início da data e o início do dia seguinte no fuso da conta, mesmo quando o dia durar 23 ou 25 horas.

## Contas e privacidade

As propostas abaixo detalham como implementar os requisitos de segurança já definidos.

- [x] **09.** Obter a identidade da conta pelo contexto autenticado do Spring Security. Ao criar um evento, atribuir a propriedade no servidor. Ignorar qualquer tentativa de definir o proprietário pelo corpo da requisição.
- [x] **10.** Filtrar as listagens por conta e permissão na consulta. Aplicar a mesma regra ao buscar por ID. Tratar visualização, edição, exclusão e compartilhamento como permissões distintas.
- [x] **11.** Usar `PasswordEncoder` do Spring Security com custo ajustável. Validar assinatura e expiração do JWT. Manter chaves fora do repositório e excluir senhas, hashes e tokens dos logs e do `toString()`.

## Previsão do tempo

- [x] **12.** Definir limites de tempo para chamadas externas. Se o provedor falhar ou a data estiver fora do alcance da previsão, permitir criar e consultar o evento e indicar que a previsão está indisponível.
- [x] **13.** Enviar ao provedor apenas os dados necessários para a previsão. Excluir título, descrição, participantes e dados da conta.

## Verificação antes de concluir uma alteração

- [x] **14.** Organizar os testes por comportamento esperado. Escolher o teste mais simples que consiga detectar a falha em questão.
  - **Regras de negócio.** Usar JUnit Jupiter sem iniciar o Spring e Mockito quando for necessário simular dependências. Usar `@ParameterizedTest` para variar os dados de entrada.
  - **Controllers.** Usar `@WebMvcTest` com MockMvc e, quando necessário, `@MockitoBean` para simular dependências. Usar `@WithMockUser` do Spring Security Test para cenários de autorização compatíveis com um usuário simulado.
  - **Integração.** Reservar `@SpringBootTest` para fluxos que exigem o contexto completo, como autenticar uma conta e usar o JWT emitido em uma requisição protegida. Testar a validação do token sem simular a autenticação.
  - **Persistência.** Após a escolha do banco, usar Testcontainers para executar testes com o mesmo tipo de banco da aplicação e `@DataJpaTest` para verificar consultas e repositórios JPA.
  - **Regressão.** Para cada bug corrigido, incluir um teste que reproduza a falha e confirme a correção.
  - **Horários.** Usar testes parametrizados sem iniciar o Spring para cobrir sobreposição parcial, intervalos contidos, eventos consecutivos e virada do dia. Incluir horários em fusos diferentes que representem o mesmo instante.
  - **API e permissões.** Exercitar a cadeia de segurança com MockMvc. Verificar o resultado do login, a rejeição de tokens expirados e os cenários do item 15.
  - **Concorrência.** Quando o banco for definido, testar duas solicitações simultâneas para o mesmo horário na mesma conta, em transações independentes e com o mesmo tipo de banco usado pela aplicação. Confirmar que apenas uma solicitação tem sucesso e que apenas um evento fica salvo.
  - **Previsão.** Simular respostas e falhas do provedor em um servidor HTTP local. Verificar que o evento continua salvo e acessível quando a previsão demora demais.
- [x] **15.** Testar com duas contas. Um evento privado de A deve ficar oculto para B na lista e por ID. Após receber acesso de leitura, B pode consultar o evento sem poder alterá-lo. Após a revogação, B perde o acesso.
- [x] **16.** Executar `.\gradlew.bat test` com o JDK 25 no Windows. Registrar falhas e limitações de verificação ao entregar a alteração.

## Interface

- [ ] **17.** Manter a interface em HTML, CSS e JavaScript em `src/main/resources/static`, servida pelo Spring Boot na mesma origem da API. Manter os tokens na memória da aba e exigir novo login ao recarregar a página.

## Ambiente de desenvolvimento

- [ ] **18.** Usar PostgreSQL 19 no Docker Compose com volume persistente e porta local 5433, mantendo a opção de usar o PostgreSQL instalado no Windows.

## Referências

A previsão usará a [Open-Meteo](REQUISITOS.md#previsão-do-tempo). Para autenticação, seguir as [regras de sessão e tokens](REQUISITOS.md#sessões-e-tokens).

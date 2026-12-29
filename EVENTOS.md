# Eventos privados e compartilhados

Use o [login](AUTENTICACAO.md) e envie `Authorization: Bearer <tokenAcesso>` em todas as rotas. Envie os corpos em JSON. Há um [roteiro para o IntelliJ](testar-eventos.http) que usa o banco local.

| Método e rota | Operação | Sucesso |
|---|---|---|
| `POST /api/eventos` | Criar | 201 com o evento e o cabeçalho `Location` |
| `GET /api/eventos` | Listar eventos próprios e recebidos, do mais recente ao mais antigo por criação | 200 com uma lista |
| `GET /api/eventos?inicio=...&fim=...` | Listar os eventos do período em ordem cronológica | 200 com uma lista |
| `GET /api/eventos/{id}` | Consultar por ID | 200 com o evento |
| `PUT /api/eventos/{id}` | Substituir os dados editáveis | 200 com o evento atualizado |
| `DELETE /api/eventos/{id}` | Excluir | 204 sem corpo |
| `PUT /api/eventos/{id}/permissoes/{destinatarioId}` | Conceder leitura a uma conta | 204 sem corpo |
| `DELETE /api/eventos/{id}/permissoes/{destinatarioId}` | Revogar a leitura dessa conta | 204 sem corpo |
| `GET /api/localizacoes?cidade=Manaus` | Buscar até cinco localidades | 200 com `cidades` e créditos |
| `GET /api/eventos/{id}/previsao` | Consultar a previsão de um evento visível | 200 com a previsão |

O servidor define a conta pelo JWT. Enviar `contaId` no corpo não muda a propriedade. Uma operação sem permissão retorna o mesmo 404 de um evento inexistente.

## Localização e previsão de chuva

Use o [roteiro de previsão no IntelliJ](testar-previsao.http) com a aplicação local iniciada. A busca usa a [Open-Meteo](https://open-meteo.com/en/docs/geocoding-api) com dados do [GeoNames](https://www.geonames.org/). Escolha a cidade pelo nome, estado e país. Copie o objeto escolhido de `cidades` para `localizacao` no POST ou PUT do evento. Omitir esse campo no PUT remove a localização.

```json
{
  "titulo": "Passeio",
  "inicio": "2027-04-12T09:15:00-03:00",
  "fim": "2027-04-12T11:00:00-03:00",
  "localizacao": {
    "cidade": "São Paulo",
    "estado": "São Paulo",
    "pais": "Brasil",
    "latitude": -23.55,
    "longitude": -46.63,
    "fusoHorario": "America/Sao_Paulo"
  }
}
```

Troque as datas do exemplo por datas próximas. Use `GET /api/eventos/{id}/previsao` com o token do proprietário ou de um leitor autorizado. A consulta da previsão é separada da gravação e da listagem. O provedor recebe coordenadas, período, variáveis meteorológicas e parâmetros de formato ou fuso. A busca por cidade recebe apenas o termo de busca, o idioma e o limite de resultados.

- `probabilidadeMaximaPercentual` é o maior percentual horário de precipitação. Pode incluir neve. Não representa uma probabilidade acumulada.
- `horas` traz os intervalos completos no fuso da cidade que têm alguma sobreposição com o evento. Por exemplo, das 9h15 às 11h entram as faixas de 9h a 10h e de 10h a 11h. Cada `chuvaMm` soma chuva e pancadas daquela hora. `pico` indica a primeira faixa com o maior percentual.
- Para dia inteiro, `chuvaDiaMm` soma chuva e pancadas da data local. O campo `horas` fica vazio. Dados ausentes ficam sem valor.

Exiba o crédito [Previsão por Open-Meteo](https://open-meteo.com/) junto aos dados e identifique os volumes como soma de chuva e pancadas. Consulte a [documentação das variáveis](https://open-meteo.com/en/docs).

### Quando a previsão está indisponível

É possível criar, consultar e editar o evento mesmo quando a previsão falha. Em caso de erro na consulta meteorológica, use o campo `motivo` do `ProblemDetail` para decidir o que fazer e `detail` para mostrar a mensagem ao usuário.

| HTTP | `motivo` | O que aconteceu |
| --- | --- | --- |
| 422 | `SEM_LOCALIZACAO` | O evento ainda precisa de uma localização para consultar a previsão. |
| 422 | `FORA_DO_ALCANCE` | Parte ou todo o evento está fora do período de hoje até os próximos 15 dias, no fuso da cidade. |
| 504 | `TEMPO_ESGOTADO` | A consulta excedeu o limite de espera ou a Open-Meteo informou que o tempo se esgotou. |
| 503 | `PROVEDOR_INDISPONIVEL` | A conexão falhou ou o provedor recusou a consulta, inclusive por excesso de requisições. |
| 502 | `RESPOSTA_INVALIDA` | A API não conseguiu interpretar a resposta do provedor. |
| 503 | `SEM_DADOS` | Faltam faixas de horário ou não há medições disponíveis para o período. |

Nos dois casos de 422, a API verifica o evento antes de chamar a Open-Meteo. O horário de término é exclusivo. Um evento que termina à meia-noite do dia seguinte ao último dia coberto ainda está dentro do alcance se começar no período válido.

A busca de cidades e a consulta de previsão aguardam até 5 segundos por chamada, incluindo a leitura da resposta. Para alterar esse limite em milissegundos, configure `previsao.tempo-limite-ms`.

Quando há dados parciais, a API mantém os valores disponíveis. Se faltar a probabilidade de alguma hora, o pico e a probabilidade máxima do evento ficam sem valor. Mostre zero apenas quando a API retornar zero.

## Compartilhamento de leitura

Use o JWT do proprietário e envie o pedido de permissão sem corpo. Substitua `{id}` pelo UUID do evento e `{destinatarioId}` pelo UUID de uma conta ativa. O destinatário pode consultar seu próprio UUID em `GET /api/contas/me`. Repetir a concessão ou a revogação retorna 204. Conceder acesso ao próprio proprietário ou a uma conta inexistente ou inativa retorna 400.

O destinatário vê o evento na lista completa, no período correspondente e por ID. Só o proprietário pode editar, excluir, conceder ou revogar acesso. A revogação vale na próxima consulta, sem novo login, e preserva os outros destinatários.

O campo `contaId` continua identificando o proprietário. Para a conta que recebeu acesso, `compartilhadoComigo` é verdadeiro e `ocupaHorario` é falso. Mesmo quando `bloqueiaDia` é verdadeiro para o proprietário, o destinatário pode reservar a mesma data. Use `ocupaHorario` para indicar a disponibilidade da conta autenticada.

## Validação e erros

A API responde com `application/problem+json`. O campo `instance` identifica a rota. Para entradas inválidas, consulte `erros` para exibir a mensagem junto do campo correspondente. A chave `corpo` indica que o JSON inteiro precisa de correção.

Exemplo de resposta quando o fim é igual ou anterior ao início

```json
{
  "type": "urn:calendarweather:http:400",
  "title": "Bad Request",
  "status": 400,
  "detail": "Verifique os campos indicados.",
  "instance": "/api/eventos",
  "erros": {
    "fim": "O fim deve ser posterior ao início."
  }
}
```

| Código | Como proceder |
|---|---|
| 400 | Corrija os campos, o período, o UUID ou o corpo da requisição. Use anos entre 0001 e 9999. |
| 401 | Renove o acesso ou faça login. |
| 404 | Confira o ID e se a conta tem permissão para a operação. |
| 409 | Escolha um horário disponível. |
| 415 | Envie o corpo com `Content-Type: application/json`. |

## Conflitos de horário

Uma reserva das 9h às 10h permite outra às 10h. Uma tentativa de reservar das 9h30 às 10h30 na mesma conta retorna 409. Ao editar, o próprio evento fica fora da comparação. Se a edição for recusada, o evento mantém seus dados anteriores.

Se duas criações ou edições de eventos distintos disputarem o mesmo horário livre, apenas uma reserva é confirmada. Contas diferentes podem reservar o mesmo horário. Eventos de dia inteiro sem bloqueio continuam permitidos em datas ocupadas.

## Consulta por período

Informe as duas datas no formato `AAAA-MM-DD`. A consulta inclui o primeiro e o último dia no fuso atual da conta.

| Período | Exemplo |
|---|---|
| Dia | `GET /api/eventos?inicio=2027-04-12&fim=2027-04-12` |
| Semana | `GET /api/eventos?inicio=2027-04-12&fim=2027-04-18` |
| Mês | `GET /api/eventos?inicio=2027-04-01&fim=2027-04-30` |

Um plantão iniciado na noite anterior aparece se continuar no período. Se terminar exatamente à meia-noite do primeiro dia, fica de fora. Eventos de dia inteiro aparecem pela data cadastrada, mesmo sem bloqueio de horário.

Enviar apenas uma data, uma data inválida ou um fim anterior ao início retorna 400. Sem os dois parâmetros, a listagem completa mantém a ordem de criação.

## Evento com horário

```json
{
  "titulo": "Reunião",
  "descricao": "Revisar a agenda",
  "inicio": "2027-04-12T09:00:00-03:00",
  "fim": "2027-04-12T10:00:00-03:00",
  "fusoHorario": "America/Sao_Paulo",
  "cor": "#2876D2"
}
```

Envie horários com deslocamento ou em UTC (`Z`). A resposta traz os instantes em UTC e o fuso em campo separado. O início do exemplo volta como `2027-04-12T12:00:00Z`. Se omitir o fuso, o cadastro usa a preferência da conta e a edição conserva o fuso do evento quando já houver um.

## Evento de dia inteiro

```json
{
  "titulo": "Aniversário",
  "dataDiaInteiro": "2027-04-12",
  "bloqueiaDia": false
}
```

Informe a data e a escolha de bloqueio, sem início, fim ou fuso. Com `bloqueiaDia` igual a `true`, a reserva ocupa a data inteira no fuso da conta.

Nos dois formatos, o título é obrigatório e aceita até 200 caracteres. Descrição e cor são opcionais. O `PUT` aceita os mesmos formatos do cadastro e permite trocar o tipo de evento. Omitir descrição ou cor na edição limpa o respectivo campo.

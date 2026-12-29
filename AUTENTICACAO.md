# Contas e sessões

Na raiz do projeto, execute `.\gradlew.bat bootRun` com o JDK 25 e o PostgreSQL local disponível. A URL padrão é `http://localhost:8080`. Use HTTPS fora do ambiente local.

## Configuração

O Spring lê os dados de conexão e a chave JWT de `conexao-local.properties`, ignorado pelo Git. Em outro ambiente, forneça `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` e `CALENDARIO_JWT_CHAVE` como variáveis de ambiente.

A propriedade `calendario.jwt.chave` deve conter pelo menos 32 bytes aleatórios codificados em Base64. Use uma chave estável e exclusiva por ambiente. Trocá-la invalida os JWTs atuais, mas as sessões ainda podem ser renovadas. Os testes geram uma chave independente.

## Fluxo de uso

Envie os corpos em JSON com `Content-Type: application/json`. Nas rotas privadas, inclua `Authorization: Bearer <tokenAcesso>`. Nas três rotas públicas, omita esse cabeçalho, inclusive ao renovar um acesso expirado.

| Método e rota | Acesso | Campos do corpo | Sucesso |
|---|---|---|---|
| `POST /api/contas` | Público | `nome`, `email`, `senha` | 201 com a conta |
| `POST /api/auth/login` | Público | `email`, `senha` | 200 com os tokens |
| `GET /api/contas/me` | Privado | Nenhum | 200 com a própria conta |
| `PUT /api/contas/me/fuso-horario` | Privado | `fusoHorario` | 200 com a conta atualizada |
| `POST /api/auth/renovar` | Público | `tokenRenovacao` | 200 com novos tokens |
| `POST /api/auth/sair` | Privado | Nenhum | 204 encerra a sessão atual |
| `POST /api/auth/sair-todos` | Privado | Nenhum | 204 encerra todas as sessões |
| `PUT /api/contas/me/senha` | Privado | `senhaAtual`, `novaSenha` | 204 altera a senha e encerra todas as sessões |
| `POST /api/contas/me/desativar` | Privado | `senhaAtual` | 204 desativa a conta e encerra todas as sessões |

O cadastro aceita nome de até 150 caracteres, e-mail de até 255 e senha de 12 a 128. O e-mail é salvo em minúsculas sem espaços nas extremidades. Cadastro e troca de senha usam PBKDF2 com HMAC-SHA-256, salt aleatório de 16 bytes e 600 mil iterações. O prefixo do hash identifica a configuração usada.

O login e a renovação retornam `tokenAcesso`, `acessoExpiraEm`, `tokenRenovacao` e `sessaoExpiraEm`. O cliente deve substituir o par ao renovar e evitar renovações paralelas. O token de renovação é de uso único. O JWT anterior continua válido até expirar ou a sessão ser encerrada. Veja os [prazos e regras de revogação](REQUISITOS.md#sessões-e-tokens).

Os erros usam `ProblemDetail`. Dados inválidos retornam 400, falhas de autenticação retornam 401 e e-mail já cadastrado retorna 409.

## Alterar o fuso da conta

Contas novas começam em `America/Sao_Paulo`. Para mudar a preferência, envie este corpo no `PUT /api/contas/me/fuso-horario` com o token de acesso.

```json
{ "fusoHorario": "Europe/Lisbon" }
```

Use um identificador de fuso reconhecido pelo Java e pelo PostgreSQL, como `America/Manaus` ou `UTC`. Um identificador inválido retorna 400. Se o recálculo dos bloqueios de dia inteiro gerar sobreposição, a API retorna 409 e mantém o fuso anterior.

## Testes

Com Docker disponível, execute `.\gradlew.bat test --tests "*AutenticacaoTest"` para testar o fluxo HTTP em PostgreSQL descartável. Use `.\gradlew.bat test` para a suíte completa.

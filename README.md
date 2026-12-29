# Clareia

Calendário com previsão de chuva, eventos privados e compartilhamento por conta. O Spring Boot serve a interface em HTML, CSS e JavaScript e a API na mesma porta. Use um navegador atualizado.

## Iniciar no Windows

1. Instale o JDK 25 e aponte `JAVA_HOME` para a pasta do JDK. O projeto inclui o Gradle Wrapper.
2. Inicie o Docker Desktop com contêineres Linux. Na raiz do projeto, execute o comando abaixo pelo PowerShell.

```powershell
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\iniciar-banco.ps1
```

O script gera uma senha e uma chave JWT no arquivo privado `.env` na primeira execução. Nas próximas, reutiliza o arquivo. Guarde-o com segurança enquanto usar o volume. O Spring lê o `.env` com prioridade sobre `conexao-local.properties`. O Flyway cria o esquema `calendario` ao iniciar a aplicação.

Para acessar pelo pgAdmin no Windows, registre um servidor em `127.0.0.1`, porta `5433`, banco `CalendarWeather`, usuário `calendario`. Use a senha de `POSTGRES_PASSWORD` do `.env`. O banco começa vazio e é independente do servidor local da porta 5432.

Use `docker compose ps` para verificar a saúde, `docker compose stop` para parar e `docker compose up -d --wait` para iniciar novamente. Os dados ficam no volume do Compose. Evite `docker compose down -v`, que apaga o volume.

### Alternativa com PostgreSQL instalado no Windows

Sem o `.env` na raiz, o Spring usa `conexao-local.properties`. Para essa alternativa, crie o banco `CalendarWeather` e conceda ao usuário acesso para criar o esquema e instalar `btree_gist`. Se ainda não tiver o arquivo, use o modelo abaixo.

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/CalendarWeather
spring.datasource.username=SEU_USUARIO
spring.datasource.password=SUA_SENHA
calendario.jwt.chave=CHAVE_ALEATORIA_EM_BASE64
```

Para gerar a chave uma vez no PowerShell, execute o trecho abaixo. Guarde o resultado em segredo. Consulte também as [opções de configuração por ambiente](AUTENTICACAO.md).

```powershell
$bytes = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
[Convert]::ToBase64String($bytes)
```

## Iniciar a aplicação com qualquer uma das opções

Na raiz do projeto, inicie a aplicação com o comando abaixo. A primeira execução precisa de internet para baixar as dependências.

```powershell
.\gradlew.bat bootRun
```

Abra [localhost:8080](http://localhost:8080) e escolha **Criar uma conta**. A aba guarda os tokens na memória e renova o acesso quando necessário. Recarregar a página exige novo login. Use **Minha conta → Sair da conta** para encerrar a sessão no servidor.

## Verificar a interface

1. Crie duas contas em abas separadas. Na conta B, abra **Minha conta** e copie o ID.
2. Na conta A, selecione hoje, clique em **Novo evento**, busque uma cidade e escolha o resultado. Salve e abra o evento na lista do dia para consultar a previsão. Tente reservar o mesmo horário novamente para verificar o conflito.
3. Abra **Compartilhar evento**, cole o ID de B e conceda leitura. Na conta B, clique em **Atualizar agenda**. Confira se o evento aparece apenas para leitura e se B pode reservar o mesmo horário.
4. Na conta A, revogue a leitura com o mesmo ID. Na conta B, atualize a agenda e confira se o evento de A desapareceu.
5. Para simular indisponibilidade, pare a aplicação com Ctrl+C e reinicie com `.\gradlew.bat bootRun --args="--previsao.previsao-url=http://127.0.0.1:1/forecast"`. Abra um evento de hoje com cidade. Confira a mensagem de indisponibilidade e edite o evento. Ao terminar, reinicie sem esse argumento.

Consulte [Eventos e previsão](EVENTOS.md) para detalhes sobre permissões e dados de chuva.

## Executar os testes

Com o JDK 25 e o Docker em execução com contêineres Linux, rode o comando abaixo na raiz. A suíte usa PostgreSQL descartável pelo Testcontainers e simula a Open-Meteo em um servidor local.

```powershell
.\gradlew.bat test
```

Abra `build/reports/tests/test/index.html` para consultar o relatório. O roteiro de navegador acima complementa os testes automatizados.

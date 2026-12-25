# Contas Java

Aplicação de controle financeiro em Java 25 e Spring Boot 3. Inclui interface web, API REST, persistência H2 ou PostgreSQL e migrações Flyway. A versão segue as decisões registradas em [decisoes_contas.json](decisoes_contas.json), detalhadas em [docs/decisoes.md](docs/decisoes.md).

## Executar

Instale JDK 25 e Maven 3.6.3 ou superior.

```bash
mvn test
mvn spring-boot:run
```

Abra http://127.0.0.1:8080. Por padrão, o usuário web é `admin` e a senha é `123456`; esses valores correspondem a `contas.username=${CONTAS_USERNAME:admin}` e `contas.password=${CONTAS_PASSWORD:123456}`. O token de desenvolvimento para o app mobile é `dev-local-change-me`. Configure suas próprias credenciais antes de usar dados reais. O backend precisa ser reiniciado após alterações nessas configurações.

```bash
export CONTAS_API_TOKEN='substitua-por-um-token-longo-e-aleatorio'
export CONTAS_USERNAME='seu-usuario'
export CONTAS_PASSWORD='uma-senha-forte'
mvn clean package
java -jar target/contas-java-0.1.0.jar
```

No PowerShell, configure `CONTAS_API_TOKEN`, `CONTAS_USERNAME` e `CONTAS_PASSWORD` como variáveis de ambiente. O token mantém a autenticação do app mobile; o navegador usa usuário e senha numa sessão Spring. O banco H2 local fica em `./data/contas.mv.db`. Faça backup com a aplicação parada.

A API lê o arquivo `.env` do diretório de execução. As variáveis de ambiente do processo têm prioridade. Para PostgreSQL, inclua uma única variável de banco no mesmo `.env` das credenciais da aplicação. Informe usuário e senha nos parâmetros da URL JDBC, com caracteres especiais codificados para URL.

```dotenv
DATABASE_URL=jdbc:postgresql://localhost:5432/contas?user=contas&password=sua_senha
```

Para usar PostgreSQL fora do Docker, ative o perfil com `java -jar target/contas-java-0.1.0.jar --spring.profiles.active=postgres`. Sem esse perfil, a aplicação local continua usando H2.

## Produção no Neon

A imagem Docker ativa o perfil `postgres`. O Flyway cria o esquema no banco de destino. Os dados do H2 permanecem no banco local.

1. No painel Neon, abra **Connect**, selecione o banco e o branch desejados e copie a URL JDBC de conexão direta.
2. Em `/opt/snfin-novo/.env`, mantenha as credenciais de acesso ao SNFin e adicione `DATABASE_URL` em uma única linha, sem aspas. O exemplo abaixo usa a JVM para validar o certificado e o host.

   ```dotenv
   DATABASE_URL=jdbc:postgresql://ep-exemplo.us-east-2.aws.neon.tech:5432/neondb?user=seu_usuario&password=sua_senha&sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
   ```

3. Restrinja o acesso com `chmod 600 /opt/snfin-novo/.env`. Use esse arquivo somente na API. Para o contêiner do front, passe apenas `--env API_UPSTREAM=snfin-api:8080`.
4. Copie [scripts/atualizar-api.sh](scripts/atualizar-api.sh) para `/opt/snfin-novo/atualizar-api.sh` e execute `bash /opt/snfin-novo/atualizar-api.sh`. O script usa o contêiner existente `snfin-api`, a rede `snfin-network` e a porta local `12000`. Ele verifica a configuração antes de parar a API e depois confere `/health` e o endereço do banco registrado pelo Flyway.

Durante a troca a API fica indisponível por alguns instantes. Em caso de falha, o script tenta reativar o contêiner anterior. Isso não desfaz migrações de esquema já executadas no PostgreSQL. Após o sucesso, o contêiner anterior permanece parado. Confira o nome impresso pelo script antes de fazer qualquer limpeza no Docker.

Para testar também o proxy, execute `curl -fsS http://127.0.0.1:13000/health`. Se a porta `12000` responder e a `13000` falhar, confira se o front usa `API_UPSTREAM=snfin-api:8080`.

## Recursos

Em **Lançamentos**, o resumo geral acompanha as movimentações da primeira conta corrente ativa e uma linha por cartão com o total da fatura. O seletor permite trocar de conta ou consultar todas. Sem conta corrente ativa, a página mostra todas por padrão. Use **Fatura** para ver as compras, os créditos e os pagamentos do cartão na competência escolhida.

- Contas com saldo inicial, inclusão no saldo geral, ajuste por lançamento e arquivamento com saldo zero.
- Receitas e despesas, categorias e subcategorias, observações e comprovantes de até 5 MB.
- Lançamentos únicos, parcelados e recorrentes com periodicidade diária, semanal, mensal ou anual.
- Parcelamento pelo valor total, com os centavos restantes na primeira parcela.
- Transferências vinculadas entre contas, inclusive recorrentes e parceladas.
- Cartões, ciclos de fatura, créditos, pagamentos parciais por conta, estorno e transferência de saldo com juros informados.
- Consulta e filtros por período, operações em massa, relatórios por categoria, saldos por período e limites mensais.
- Histórico de alterações e espaços financeiros com sessão Spring para a web e token Bearer para o app mobile.

## Regras de cálculo

Valores são positivos e têm duas casas decimais. A natureza determina entrada ou saída. Uma compra no cartão usa a data da compra na competência e a data do pagamento da fatura no caixa. A data de fechamento inclui a compra feita no próprio dia. Dias inexistentes são ajustados ao último dia do mês.

Séries fixas são expandidas conforme os períodos consultados. A data original ancora cada ocorrência. No cartão, uma série fixa mensal avança uma fatura por mês, mesmo quando fevereiro encurta o ciclo. A edição de uma ocorrência preserva as datas das demais. Lançamentos liquidados exigem reversão da liquidação antes de edição ou exclusão. Faturas com pagamentos ou saldo transferido exigem reversão antes de alterar suas compras.

Juros do saldo transferido são informados em reais. A transferência é idempotente. Um pagamento não pode exceder o saldo em aberto. O saldo da conta inclui lançamentos liquidados, inclusive futuros. Para limites por categoria, compras de cartão são consideradas pagas quando a fatura está integralmente paga.

## API

O front-end web entra com usuário e senha em `/api/auth/login` e mantém a autenticação numa sessão Spring. A rota `/api/auth/csrf` fornece o token CSRF necessário às operações do navegador. Clientes mobile continuam usando `Authorization: Bearer <token>`; essas requisições não criam sessão e ficam isentas de CSRF. A interface usa valores em reais. A API `/api/v2` usa campos monetários inteiros com sufixo `Cents`.

| Rotas | Operações |
| --- | --- |
| `/api/accounts`, `/api/categories`, `/api/cards` | Cadastro, consulta e edição |
| `/api/accounts/{id}/adjust` | Ajuste de saldo |
| `/api/entries` | Consulta paginada e criação. Na consulta, `excludeCards=true` exclui as compras de cartão antes da paginação. |
| `/api/entries/{id}` | Edição e exclusão com escopo ATUAL, FUTUROS ou TODOS |
| `/api/entries/bulk`, `/api/entries/{id}/duplicate` | Operações em massa e duplicação |
| `/api/transfers` | Criar transferência |
| `/api/invoices` | Listar faturas por mês ou ano |
| `/api/invoices/{id}/payments`, `/api/invoices/{id}/carry` | Pagar ou transferir saldo |
| `/api/reports/categories`, `/api/reports/period`, `/api/balances` | Relatórios e saldos |
| `/api/budgets/{month}`, `/api/budgets/copy` | Limites mensais e cópia |
| `/api/entries/{id}/attachments` | Comprovantes |
| `/api/audit`, `/api/me` | Histórico e identidade |
| `/api/auth/csrf`, `/api/auth/login`, `/api/auth/logout` | CSRF e sessão do navegador |
| `/health` | Saúde básica sem autenticação |

Exemplo de lançamento em centavos

```bash
curl -X POST http://127.0.0.1:8080/api/v2/entries \
  -H "Authorization: Bearer $CONTAS_API_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"description":"Compra","date":"2026-12-05","amountCents":10000,"kind":"DESPESA","repetition":"PARCELADO","count":3}'
```

A API de ocorrências está em `/api/v2/series/{group}/occurrences`, com `from`, `to`, `page` e `size`. A API de saldos aceita agrupamento DIA, SEMANA, MES ou ANO. O cadastro de conta aceita CHECKING, SAVINGS, OTHER e CREDIT_CARD.

## Espaços financeiros

O espaço padrão é `local`. Para outros espaços, configure `CONTAS_SPACES` com uma lista JSON. Cada espaço usa um banco próprio do mesmo tipo do banco local. Os membros são definidos na configuração do servidor e podem receber uma senha para o navegador e/ou um token para o app mobile.

```json
[
  {
    "id": "familia",
    "url": "jdbc:h2:file:./data/familia;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
    "username": "sa",
    "password": "substitua",
    "members": [
      {"user":"ana","password":"senha-da-ana","token":"token-mobile-da-ana"}
    ]
  }
]
```

O cliente pode selecionar um espaço autorizado pelo cabeçalho `X-Contas-Space`. Quando o mesmo usuário tem senha em mais de um espaço, use a mesma senha nesses membros; a conta terá acesso a todos eles. Guarde tokens e senhas em um gerenciador de segredos. Para acesso pela rede, configure HTTPS em um proxy confiável e substitua as credenciais padrão. O servidor escuta apenas em `127.0.0.1` por padrão.

## Recursos fora do escopo

As decisões excluem tags, importação OFX, Open Finance, alertas e integração como cliente da API Organizze. A rota `/api/external-entries` aceita lançamentos de cartão com referência externa para mover ou ocultar dados fornecidos por outro sistema. Ela não estabelece conexão bancária.

A aplicação não importa automaticamente o banco Django. Antes de migrar dados reais, faça backup e reconcilie saldos, faturas e parcelas. A API própria segue as regras selecionadas e não promete compatibilidade integral de protocolo com o Organizze.

## Atualização Android

Para disponibilizar um APK privado, configure `CONTAS_APK_PATH`, `CONTAS_VERSION_CODE` e `CONTAS_VERSION_NAME`. Os endpoints autenticados são `/api/app-update` e `/api/app-update/apk`.

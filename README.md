# NexWallet Backend

![Java](https://img.shields.io/badge/Java-21-blue?style=flat&logo=java)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.5.3-success?style=flat&logo=springboot)
![License](https://img.shields.io/github/license/FelipeRodrigues05/febank-backend)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-17-informational?style=flat&logo=postgresql)
![OAuth2](https://img.shields.io/badge/Auth-OAuth2.0-yellow?style=flat&logo=jsonwebtokens)
![RabbitMQ](https://img.shields.io/badge/RabbitMQ-3-orange?style=flat&logo=rabbitmq)
![Flyway](https://img.shields.io/badge/Migrations-Flyway-red?style=flat)

Backend do **NexWallet**, um sistema bancário digital completo desenvolvido com **Java 21**, **Spring Boot 3.5**, arquitetura modular por domínio, e integrações simuladas com BACEN/Receita Federal.

---

## Tecnologias

| Camada | Tecnologia |
|---|---|
| Runtime | Java 21 + Spring Boot 3.5.3 |
| Segurança | Spring Security + JWT HMAC256 + OAuth 2.0 Client Credentials |
| Banco de Dados | PostgreSQL 17 + Spring Data JPA + Flyway |
| Mensageria | RabbitMQ (transações e transferências assíncronas) |
| Observabilidade | Spring Actuator + Micrometer + Prometheus + Grafana |
| E-mail | Spring Mail + Mailpit (dev) |
| Documentação | Springdoc OpenAPI (Swagger UI) |
| Build | Maven 3 + Docker Compose |

---

## Módulos e Funcionalidades

### Autenticação e Segurança
- OAuth 2.0 Client Credentials com JWT próprio (sem Keycloak)
- Autenticação de usuários via e-mail/senha
- 2FA via OTP de 6 dígitos enviado por e-mail (validade 5 min)
- Dispositivos confiáveis com validade de 30 dias
- Limites operacionais por usuário (PIX diário, TED, compra, saque)

### Contas Bancárias
- Abertura de conta corrente e poupança
- Depósito e saque
- Extrato com filtros avançados (tipo, categoria, período, status) com paginação
- Categorização automática de transações (alimentação, transporte, investimento, etc.)

### Transferências
- Transferências internas entre contas (processamento assíncrono via RabbitMQ)
- Transferências agendadas (TRANSFER, PIX, BOLETO) com cron configurável

### PIX
- Registro e gestão de chaves PIX (CPF, CNPJ, e-mail, telefone, aleatória)
- Transferência PIX com consulta ao DICT simulado
- QR Code estático e dinâmico (payload EMV simulado)
- PIX agendado com processamento automático
- Devolução/estorno de PIX
- PIX Saque e PIX Troco
- Limites diários, por transação e noturnos (20h–6h)
- Contatos favoritos com contagem de frequência

### Cartões
- Cartão de débito e crédito
- Número e CVV armazenados criptografados (AES-256-ECB)
- Fatura mensal com fechamento automático
- Pagamento de fatura
- Compra parcelada com Tabela Price
- Cartão virtual com validade de 1 ano
- Bloqueio e desbloqueio de cartão
- Chargeback (contestação) com aprovação/rejeição
- Cashback de 0,5% em compras no crédito
- Solicitação de aumento de limite (auto-aprovação até 3× o limite atual)

### Boleto
- Emissão com código de barras simulado (padrão FEBRABAN)
- Pagamento com validação de vencimento
- Expiração automática de boletos vencidos via cron

### Split de pagamentos (boleto e QR code PIX)
- Na emissão do boleto (`POST /boletos`) ou na geração do QR code, o campo opcional `splits` divide o valor entre até 10 contas: `[{"accountId": 7, "percentage": 10}, {"accountId": 9, "amount": 25.00}]`
- O emissor é o recebedor principal e fica com o que sobra. Valores fixos são descontados primeiro, depois os percentuais (sobre o total, arredondados para baixo no centavo); os centavos do arredondamento ficam com o emissor
- Validação: recebedores distintos, diferentes do emissor, contas correntes ativas, percentuais até 100% e soma que caiba no valor. Em QR code de valor aberto, os valores fixos são conferidos no pagamento
- No pagamento, o pagador é debitado uma vez e todos os recebedores creditados numa única transação (`AccountFundsService.distributeFunds`), com uma única consulta ao compliance para o pagamento inteiro. Se ficar em revisão, o pagamento inteiro é retido e liberado depois da aprovação com a mesma `Idempotency-Key`
- Cada parte vira um lançamento no extrato do recebedor e uma linha em `split_settlements`. `GET /splits/boleto/{id}` e `GET /splits/pix-qrcode/{id}` mostram as regras e o que cada pagamento distribuiu
- **Estorno** (`POST /splits/refunds`, com `Idempotency-Key`): o emissor devolve parte ou todo o pagamento ao pagador (`{"paymentReference", "requesterAccountId", "amount", "reason"}`). A referência é o código do boleto ou a do pagamento do QR code, listada em `GET /splits/...`
  - Cada recebedor devolve na proporção do que recebeu, arredondado para baixo; o emissor devolve o resto e absorve os centavos. Estornos parciais somam as mesmas proporções de um estorno total, e o total estornado nunca passa do pago
  - O emissor é o responsável: se um recebedor não tem saldo para a parte dele (ou a conta não está ativa), o emissor paga essa parte, e o estorno registra quanto aquele recebedor ficou devendo ao emissor (`covered_amount`). Se nem o emissor tem saldo, nada se move
  - O pagador recebe tudo numa única transação (`AccountFundsService.collectFunds`), com uma consulta ao compliance sobre o crédito dele; se ficar em revisão, o estorno é retido e liberado como os pagamentos
  - `GET /splits/payments/{paymentReference}/refunds` lista os estornos de um pagamento e cada parte

### Investimentos
- Transferência entre conta corrente e conta investimento
- Catálogo de produtos: CDB 120% CDI, CDB 100% CDI, LCI 95% CDI, LCA 90% CDI, Tesouro Selic 2027, Tesouro Prefixado 12,75% 2029
- Aplicação e resgate em produtos do catálogo
- Rendimento diário automático (taxa anual / 252 dias úteis)

### Cofrinhos (Savings Box)
- Criação com depósito inicial opcional
- Depósito e resgate vinculados à conta corrente

### Crédito Pessoal
- Simulação de empréstimo com Tabela Price
- Taxa de juros por score de crédito: 1,5% (≥800), 2,5% (≥600), 4,0% (≥400), 6,0% (<400)
- Aprovação com disbursamento automático
- Pagamento de parcelas

### Compliance (serviço separado: [`nex-compliance`](../../nex-compliance/README.md), em Go)
- **Toda movimentação de dinheiro passa pelo compliance antes de acontecer.** O
  `AccountFundsService` (único ponto que altera saldo) pede uma decisão ao
  compliance-engine via RabbitMQ (request/reply). O engine dá uma nota de risco de 0 a 100
  a partir do histórico do cliente: 0–50 recusa (HTTP 403), 51–80 segura para revisão
  manual, 81–100 aprova. Sem resposta em 2 s, recusa (HTTP 503): o banco falha fechado.
- **Pagamento retido não precisa ser refeito.** PIX (`/pix/transfer`), pagamento de QR code
  (`/pix/qrcode/{id}/pay`) e de boleto (`/boleto/pay`) aceitam o header `Idempotency-Key`.
  Em revisão manual o banco guarda o pedido e responde **202** com a URL de status
  (`GET /payments/requests/{key}`); quando o analista aprova, o próprio banco executa o
  pagamento, apresentando o caso ao engine como `preApprovalId`. Reenviar com a mesma chave
  devolve o mesmo resultado sem mover dinheiro de novo; a mesma chave com outro conteúdo dá 422.
  Sem o header, o banco gera uma chave e a devolve na resposta.
- Transferências pela fila (`/transfer`) retidas ficam `HELD_FOR_REVIEW` e voltam para a
  fila quando aprovadas. Os demais fluxos (cartão, saques, agendamentos) seguem respondendo
  409 em revisão.
- KYC com validação matemática de CPF e CNPJ, AML (limiar COAF de R$10.000) e score de
  crédito agora são servidos pelo engine, nas mesmas rotas `/kyc/...`.
- As decisões do compliance chegam ao banco como eventos e são gravadas no log de auditoria.

### Open Finance
- Modelo de consentimento (criar, autorizar, revogar)

### Auditoria e Observabilidade
- Log de auditoria persistido em banco para todas as ações críticas
- **Correlation id ponta a ponta**: toda request HTTP recebe um `X-Correlation-Id` (aceita o do
  cliente ou gera um, e devolve na resposta). Ele vai para o MDC, para os eventos do outbox,
  para os workers e para o compliance-engine, então um PIX pode ser seguido em todos os logs
- **Logs em JSON** (ECS) no Docker e no k8s (`LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`), com
  `correlationId`, `eventId`, `eventType` e `consumer` como campos; em texto, localmente
- **Métricas de negócio** (`common.observability`): total movimentado em R$ por tipo,
  screenings do compliance por decisão e latência, desfecho de transferências e transações,
  atraso de cada evento até ser processado, outbox publicado/falho, tempo mínimo por endpoint
- **Backlog lido do banco**: transações e transferências `PENDING` há mais de 5 min, eventos
  do outbox sem envio e a idade do mais antigo
- Prometheus coleta a API, os dois workers, o compliance-engine e o RabbitMQ (plugin
  `rabbitmq_prometheus`, métricas por fila), com regras de alerta em `observability/prometheus/alerts.yml`
- Grafana provisionado com o dashboard **NexWallet — visão operacional**: requests por
  endpoint (taxa, p95, mínimo, máximo), dinheiro movimentado, compliance, filas (a mais
  lenta, atraso, vazão, DLQs) e outbox
- Health probes de liveness e readiness habilitados

---

## Arquitetura

O projeto segue arquitetura modular por domínio. Cada módulo é independente e tem sua própria estrutura interna:

```
dev.labs.nexwallet
├── account/        (contas, abertura, movimentação)
├── auth/           (OAuth2, JWT, clientes)
├── audit/          (log de auditoria)
├── boleto/         (emissão, pagamento, expiração)
├── card/           (cartões, fatura, parcelamento, cashback, chargeback)
├── investment/     (aplicação, resgate, catálogo de produtos, rendimento)
├── limit/          (limites operacionais por usuário)
├── loan/           (simulação, aprovação, parcelas)
├── notification/   (e-mail, SMS, push)
├── openfinance/    (consentimentos Open Finance)
├── pix/            (chaves, transferência, QR Code, saque, devolução)
├── savings/        (cofrinhos)
├── scheduling/     (pagamentos agendados)
├── shared/         (utilitários compartilhados)
├── transaction/    (criação, consulta, categorização, filtros)
├── transfer/       (TED entre contas)
├── twofa/          (OTP, dispositivos confiáveis)
└── user/           (cadastro, recuperação de senha)
```

---

## Banco de Dados

As migrações são gerenciadas pelo **Flyway**:

| Versão | Arquivo | Conteúdo |
|---|---|---|
| V1 | `V1__initial_schema.sql` | Tabelas base: users, clients, accounts, cards, card_bills, transactions, transfers, pix_keys, pix_contacts, savings_boxes |
| V2 | `V2__new_features.sql` | Novos módulos: KYC, AML, auditoria, OTP, dispositivos confiáveis, limites, cartão virtual, parcelamento, cashback, chargeback, PIX limits/QR/devolution/saque/agendado, boletos, empréstimos, produtos de investimento, Open Finance, pagamentos agendados |

| V6 | `V6__compliance_engine_backfill.sql` | Publica `user.created`/`account.opened` de todos os usuários e contas existentes para o compliance-engine |
| V7 | `V7__backlog_metric_indexes.sql` | Índices parciais para as métricas de transações e transferências `PENDING` |
| V8 | `V8__idempotent_requests_and_held_transfers.sql` | Tabela `idempotent_requests` (Idempotency-Key e pagamentos retidos) e `transfers.screening_id` |
| V9 | `V9__split_payments.sql` | Regras de split por cobrança (`charge_split_rules`) e o que cada recebedor recebeu (`split_settlements`) |
| V10 | `V10__split_refunds.sql` | Estornos de split (`split_refunds`, `split_refund_legs`) e `split_settlements.refunded_amount` |

Em um banco já existente, `baseline-on-migrate=true` garante que o Flyway execute apenas as migrações novas.

---

## Configuração e Execução

### Com Docker Compose

```bash
docker compose up --build
```

Sobe: API (8000), workers de transação e transferência, PostgreSQL (5432), RabbitMQ
(5672 / UI 15672), Mailpit (1025 / UI 8025), Prometheus (9090) e Grafana (3001).
Os papéis de execução e o plano de separação dos demais módulos estão em
[`docs/microservices-migration.md`](docs/microservices-migration.md).

A API tem hot reload: o container verifica `src/` a cada 2 s (`DEV_POLL_SECONDS`),
recompila e reinicia o app via DevTools. Os workers rodam o jar empacotado; depois de
mudar código deles, rode `docker compose up -d --build transaction-worker transfer-worker`.

O `docker compose up` também sobe o **compliance-engine** (repositório `nex-compliance`, por
padrão em `../../nex-compliance`; outro caminho via `COMPLIANCE_ENGINE_DIR`), o banco dele e um gateway nginx na
porta 8000: `/kyc/*` e `/compliance/*` vão para o engine, o resto para a API. Os clientes
continuam com uma única URL base.

| Serviço | URL |
|---|---|
| Gateway (API + compliance) | http://localhost:8000 |
| API direto (sem gateway) | http://localhost:8001 |
| Compliance engine direto | http://localhost:8090 |
| Swagger UI | http://localhost:8000/swagger-ui |
| Actuator Health | http://localhost:8000/actuator/health |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3001 (admin/admin) |
| RabbitMQ | http://localhost:15672 (guest/guest) |
| Métricas do RabbitMQ | http://localhost:15692/metrics |
| Mailpit | http://localhost:8025 |

### Kubernetes

Manifests Kustomize em [`k8s/`](k8s/README.md): `k8s/kind-up.sh` sobe tudo num cluster
kind local (API em http://localhost:18080); `k8s/overlays/prod` é a base para produção.

### Local (sem Docker)

```bash
export DB_URL=jdbc:postgresql://localhost:5432/nexwallet
export DB_USERNAME=postgres
export DB_PASSWORD=senha
export RABBITMQ_HOST=localhost
export JWT_SECRET=seu-secret-de-32-chars-ou-mais
export DEFAULT_CLIENT_SECRET=seu-client-secret
./mvnw spring-boot:run
```

---

## Autenticação

Implementação própria de OAuth 2.0 Client Credentials. Na inicialização, um client padrão é criado pelo `ClientSeeder`.

**1. Obter token:**
```http
POST /oauth/token
Authorization: Basic base64(client_id:client_secret)
Content-Type: application/x-www-form-urlencoded

grant_type=client_credentials
```

**2. Usar token nas requisições:**
```http
Authorization: Bearer <token>
```

**3. Criar novos clients (rota pública):**
```http
POST /clients
Content-Type: application/json

{ "clientId": "meu-app", "name": "Meu App" }
```

O secret é gerado pelo servidor e retornado apenas na criação.

---

## Testes

```bash
./mvnw test
```

Cobertura atual: **~82 testes unitários** cobrindo controllers (`@WebMvcTest`) e services (`@ExtendWith(MockitoExtension.class)`) de todos os módulos principais.

---

## Variáveis de Ambiente

| Variável | Padrão | Descrição |
|---|---|---|
| `SERVER_PORT` | `8000` | Porta da API |
| `DB_URL` | `jdbc:postgresql://localhost:5432/nexwallet` | URL do PostgreSQL |
| `DB_USERNAME` | `docker` | Usuário do PostgreSQL |
| `DB_PASSWORD` | `password` | Senha do PostgreSQL |
| `DDL_AUTO` | `validate` | Hibernate DDL mode |
| `JWT_SECRET` | — | Secret HMAC256 (mínimo 32 chars) |
| `JWT_EXPIRATION_SECONDS` | `3600` | Validade do token JWT |
| `DEFAULT_CLIENT_ID` | `nexwallet-app` | ID do client padrão |
| `DEFAULT_CLIENT_SECRET` | — | Secret do client padrão |
| `ENCRYPTION_KEY` | — | Chave AES-256 para criptografia de cartões (32 chars) |
| `RABBITMQ_HOST` | `localhost` | Host do RabbitMQ |
| `RABBITMQ_RETRY_MAX_ATTEMPTS` | `3` | Tentativas por mensagem antes de ir para a DLQ |
| `RABBITMQ_PREFETCH` | `20` | Mensagens buscadas por consumidor de cada vez |
| `MAIL_HOST` | `localhost` | Host do servidor de e-mail |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000` | Origins permitidas (separadas por vírgula) |
| `INVESTMENT_CRON` | `0 0 0 * * *` | Cron do rendimento diário |
| `CARD_BILL_CLOSE_CRON` | `0 0 0 1 * *` | Cron de fechamento de fatura |
| `SCHEDULING_CRON` | `0 0 8 * * *` | Cron de pagamentos agendados |
| `BOLETO_EXPIRE_CRON` | `0 0 1 * * *` | Cron de expiração de boletos vencidos |
| `APP_ENVIRONMENT` | `local` | Tag de ambiente nas métricas |
| `NEXWALLET_RUNTIME_ROLE` | `api` | Processo: `api`, `transaction-worker` ou `transfer-worker` |

---

## Contribuindo

1. Fork o repositório
2. Crie uma branch: `git checkout -b feature/nova-feature`
3. Commit: `git commit -m 'feat: nova feature'`
4. Push: `git push origin feature/nova-feature`
5. Abra um Pull Request

---

## Licença

Distribuído sob a licença MIT.

> Feito com <3 por @FelipeRodrigues05

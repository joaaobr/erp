# ComercialHub

ERP comercial SaaS multiempresa para pequenas empresas. O projeto tem backend em Spring Boot 3 (Java 21) e frontend em Vue.js 3, com isolamento lógico por empresa, controle de estoque, vendas transacionais, dashboard e relatórios.

## Funcionalidades

- Autenticação JWT em duas etapas, com seleção e troca de empresa por sessão.
- Empresas, usuários e vínculos com perfis `OWNER`, `ADMIN` e `OPERATOR`.
- Cadastro de produtos com SKU único por empresa, preços, estoque mínimo e exclusão lógica.
- Cadastro de clientes com validação de CPF/CNPJ, endereço e histórico de compras.
- Estoque com entradas, saídas, ajustes, perdas, baixa automática em vendas, estorno no cancelamento e histórico imutável de movimentações.
- Vendas com múltiplos itens, preço unitário editável, desconto, cliente opcional, formas de pagamento e cancelamento.
- Dashboard com faturamento, vendas, ticket médio, produtos mais vendidos, estoque baixo e gráficos por período.
- Relatórios de vendas por produto, cliente, forma de pagamento e dia; posição e movimentações de estoque.

## Stack

| Camada | Tecnologias |
| --- | --- |
| Backend | Java 21, Spring Boot 3.5, Spring Security, JJWT, Spring Data JPA, PostgreSQL 16, Flyway, Bean Validation, springdoc OpenAPI |
| Frontend | Vue 3, Vite 7, Vue Router, Pinia, Axios, PrimeVue 4, Chart.js 4, Inter |
| Testes | JUnit 5, Mockito, Testcontainers, MockMvc, Vitest, Playwright (E2E) |
| Infra | Maven Wrapper, npm, Docker, Docker Compose, GitHub Actions |

## Estrutura

```text
backend/    API REST Spring Boot, migrations Flyway e testes
frontend/   SPA Vue 3, testes unitários (Vitest) e E2E (Playwright)
docs/       Arquitetura, banco de dados e API
docker/     Script de inicialização do PostgreSQL (banco de teste)
```

Os módulos do backend ficam em `backend/src/main/java/com/comercialhub`: `company`, `user`, `membership`, `security`, `product`, `customer`, `inventory`, `sale`, `dashboard`, `report`, `common` e `config`.

## Como rodar

Pré-requisitos: Java 21, Docker em execução e Node.js 20 ou superior.

```powershell
docker compose up -d postgres

# terminal 1
cd backend
.\mvnw.cmd spring-boot:run

# terminal 2
cd frontend
npm install
npm run dev
```

- Aplicação: `http://localhost:5173`
- API: `http://localhost:8080`
- Swagger: `http://localhost:8080/swagger-ui.html`
- Health check: `http://localhost:8080/actuator/health`

Use `localhost` no navegador; o CORS padrão do backend libera `http://localhost:5173`.

### Ambientes (`APP_ENV`)

O backend seleciona o profile pelo valor de `APP_ENV` (padrão `dev`):

| `APP_ENV` | Profile | Banco padrão | Observações |
| --- | --- | --- | --- |
| `dev` | `dev` | `comercialhub` | BCrypt 12, Swagger habilitado, segredo JWT local |
| `test` | `test` | `comercialhub_test` | BCrypt 4, Swagger habilitado, `/actuator/info` informa `environment: test` |
| `prod` | `prod` | definido por `DB_URL` | Exige `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` e `JWT_SECRET`; Swagger desligado por padrão |

No frontend, o ambiente vem do modo do Vite:

```powershell
npm run dev          # development
npm run dev:test     # test (exibe o selo "Ambiente de teste")
npm run build        # production
npm run build:test   # test
```

O `docker compose` cria o banco `comercialhub_test` em volumes novos. Se o volume já existir, crie-o manualmente:

```powershell
docker exec comercialhub-postgres psql -U comercialhub -d postgres -c "CREATE DATABASE comercialhub_test OWNER comercialhub;"
```

As variáveis disponíveis estão em `.env.example` (backend) e `frontend/.env.example`.

## Testes

```powershell
# Backend: 84 testes (integração com PostgreSQL via Testcontainers + unitários)
cd backend
.\mvnw.cmd test

# Frontend: 23 testes unitários, verificação de formatação e build
cd frontend
npm run test:unit
npm run format:check
npm run build

# E2E (requer backend em APP_ENV=test, frontend com npm run dev:test e Google Chrome)
npm run test:e2e
```

O E2E usa `E2E_BASE_URL`, `E2E_API_URL`, `CHROME_PATH` e `HEADED` como variáveis opcionais. As capturas de tela são gravadas em `frontend/e2e/screenshots/` (ignorado pelo Git).

## Documentação

- [Arquitetura](docs/ARCHITECTURE.md): módulos, fluxo de requisição, multi-tenancy, estoque, vendas, relatórios e frontend.
- [Banco de dados](docs/DATABASE.md): tabelas, relações, constraints, índices e migrations.
- [API](docs/API.md): autenticação, endpoints, paginação, filtros de período e erros.
- [Contribuição](CONTRIBUTING.md): padrões de código, testes e checklist para pull requests.

A referência interativa da API fica no Swagger (`/swagger-ui.html`) quando habilitado.

## Decisões e limitações atuais

- O tenant é resolvido pelo access token e reconfirmado no banco a cada requisição; nenhuma rota de negócio aceita `companyId` do cliente.
- Alterações de estoque usam bloqueio pessimista (`SELECT ... FOR UPDATE`) e são registradas em `inventory_movements`. Vendas bloqueiam produtos em ordem de ID para evitar deadlocks.
- Cada venda possui uma única forma de pagamento e um desconto no nível da venda. Pagamentos divididos e desconto por item ficam para evolução futura.
- O access token expira em 2 horas. Ainda não há refresh token nem rate limiting de login.
- Os agrupamentos diários de relatórios usam datas UTC.
- Convites de membros ainda não existem: para adicionar alguém, o usuário precisa já ter conta.
- Não há emissão de nota fiscal, integração bancária, cobrança recorrente, aplicativo mobile ou integração com WhatsApp.
- A licença do projeto ainda não foi definida.

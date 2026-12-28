# Arquitetura

## Visão geral

O ComercialHub é um monólito modular. O backend concentra regras de negócio, autorização e persistência; o frontend é uma SPA que consome a API REST em `/api/v1`.

```text
Navegador
   |
   v
frontend (Vue 3 + Pinia + PrimeVue)
   |  HTTP/JSON + Bearer token
   v
backend (Spring Boot)
   |  Spring Security -> JwtAuthenticationFilter
   |  Controller -> Service -> Repository -> PostgreSQL
   v
PostgreSQL 16 (schema único, coluna company_id)
```

## Módulos do backend

| Módulo | Responsabilidade |
| --- | --- |
| `company` | Empresa (tenant), dados cadastrais e criação de novas empresas pelo usuário autenticado |
| `user` | Usuário global, hash de senha e normalização de e-mail |
| `membership` | Vínculo usuário-empresa, perfis, revogação, regras de último `OWNER` e resolução do tenant |
| `security` | Login em duas etapas, JWT, filtro de autenticação, `TenantProvider` e respostas de erro do Spring Security |
| `product` | Catálogo de produtos da empresa, SKU único e exclusão lógica |
| `customer` | Clientes, validação de CPF/CNPJ e histórico de compras |
| `inventory` | Movimentações de estoque, alertas de estoque baixo e controle de saldo |
| `sale` | Vendas, itens, cálculo de totais, cancelamento e integração com estoque |
| `dashboard` | Indicadores agregados, séries para gráficos, top produtos e estoque baixo |
| `report` | Relatórios de vendas e estoque, além dos utilitários de período e série diária |
| `common` | Contrato de erro (`ApiError`), paginação, exceções, auditoria e classes base de persistência |
| `config` | Segurança, CORS, OpenAPI, JPA Auditing e log do ambiente de execução |

Dependências entre módulos seguem o sentido das regras: `sale` usa `inventory` e `customer`; `inventory` usa `product`; `dashboard` e `report` consultam repositórios de `sale`, `product`, `customer` e `inventory`; `security` e `membership` cuidam da sessão e do tenant para todos os demais. Não há dependência circular entre serviços.

## Autenticação e multi-tenancy

1. `POST /auth/login` valida e-mail e senha e devolve um token de seleção (`token_use=company_selection`, 10 minutos) com a lista de empresas ativas do usuário.
2. `POST /auth/select-company` recebe o token de seleção e o `companyId` escolhido, confirma o vínculo ativo no banco e emite o access token (`token_use=access`, 2 horas) com `sub` (usuário), `cid` (empresa) e `mid` (vínculo).
3. Em cada requisição, `JwtAuthenticationFilter` valida assinatura, emissor, expiração e claims e consulta o banco por um vínculo `ACTIVE` que corresponda a `sub`, `cid` e `mid`, com usuário e empresa também ativos. O perfil (`role`) vem do banco, não do token.
4. O `TenantProvider` expõe `userId`, `companyId`, `membershipId` e `role` para os serviços. Consultas de negócio sempre incluem `companyId`; um identificador de outra empresa resulta em `404` ou `403`.
5. Revogar um vínculo (`status = REVOKED`) invalida o acesso na requisição seguinte. Um novo vínculo recebe outro `mid`, então tokens antigos continuam inválidos mesmo que o usuário seja vinculado novamente.

O índice único parcial `uq_company_memberships_active` garante um único vínculo ativo por `(company_id, user_id)` e permite manter vínculos revogados como histórico. Alterações de perfil e remoções adquirem lock pessimista na empresa antes de contar os `OWNER` ativos, impedindo que duas operações simultâneas deixem a empresa sem proprietário.

### Permissões

| Recurso | OWNER | ADMIN | OPERATOR |
| --- | --- | --- | --- |
| Empresa (ler / editar) | sim / sim | sim / sim | sim / não |
| Membros | sim | sim, exceto OWNER | não |
| Produtos (ler / escrever) | sim / sim | sim / sim | sim / não |
| Clientes (ler, criar, editar) | sim | sim | sim |
| Clientes (desativar/reativar) | sim | sim | não |
| Estoque (ler / movimentar) | sim / sim | sim / sim | sim / não |
| Vendas (ler, criar) | sim | sim | sim |
| Vendas (cancelar) | sim | sim | não |
| Dashboard e relatórios | sim | sim | sim |

As regras ficam em `@PreAuthorize` nos controllers e em validações de serviço (hierarquia de perfis, proteção do último `OWNER`, status de cliente etc.). O frontend apenas reflete essas permissões na navegação e nos botões.

## Estoque

- `products.quantity` guarda o saldo atual. Toda alteração passa por `InventoryService.recordMovement`, que atualiza o produto e insere uma linha em `inventory_movements` com quantidade assinada, saldo anterior, saldo posterior, tipo, motivo, venda (quando houver) e usuário.
- Tipos: `ENTRY` (+), `EXIT` (-), `LOSS` (-), `ADJUSTMENT` (delta entre o saldo contado e o atual), `SALE` (-) e `SALE_CANCELLATION` (+).
- Operações manuais e vendas bloqueiam os produtos envolvidos com `findByIdAndCompanyIdForUpdate` (`PESSIMISTIC_WRITE`). Se o saldo resultante fosse negativo, a transação é abortada com `409 CONFLICT`.
- Vendas e cancelamentos processam itens em ordem crescente de `product_id`, garantindo a mesma ordem de aquisição de locks em transações concorrentes.
- O cancelamento de venda bloqueia primeiro a linha da venda. Assim, dois cancelamentos simultâneos são serializados: um conclui o estorno e o outro recebe `409`.

## Vendas

- `SaleService.create` valida os itens, bloqueia os produtos em ordem, confere se estão ativos e com saldo suficiente, calcula subtotal, desconto e total com `BigDecimal` (escala 2) e só então persiste venda, itens e movimentações.
- Preço unitário é opcional no request; quando omitido, usa o preço de venda atual do produto. Nome e SKU do produto são copiados para `sale_items` para preservar o histórico.
- O desconto deve estar entre zero e o subtotal. Quantidades devem ser inteiras e positivas; produtos repetidos na mesma venda são rejeitados.
- Vendas não são editáveis nem excluídas. O cancelamento marca `status = CANCELLED`, registra motivo/data/usuário e gera movimentos `SALE_CANCELLATION`.
- Totais de dashboard e relatórios consideram somente vendas `COMPLETED`.

## Dashboard e relatórios

- `AnalyticsSupport` resolve o período: `from`/`to` explícitos, últimos 30 dias quando omitidos, erro para período invertido ou acima de 366 dias.
- Totais financeiros, rankings e distribuição por forma de pagamento são calculados com consultas agregadas no PostgreSQL.
- A série diária é montada em UTC, preenchendo com zero os dias sem venda.
- Os endpoints são somente leitura e não persistem resultados.

## Frontend

- `src/stores/auth.js` guarda a sessão (access token, usuário, empresa ativa, perfil e empresas acessíveis) em `localStorage`, e o token de seleção em `sessionStorage`. No carregamento, `bootstrap()` valida a sessão em `GET /auth/me`.
- `src/services/http.js` configura o Axios, injeta o `Authorization` e trata `401` e `TENANT_ACCESS_DENIED`, limpando a sessão e voltando ao login.
- O `RouterView` do `AppShell` usa `activeCompany.id` como chave. Trocar de empresa remonta a view atual e dispara novas consultas com o token novo.
- Guards de rota verificam autenticação, presença de token de seleção e perfis permitidos. São uma camada de experiência; a autorização efetiva é do backend.
- Filtros de período usam datas locais (`PeriodFilter`) convertidas para `Instant` em UTC antes de chamar a API. A paginação é padronizada por `PaginationBar`.
- O dashboard e os relatórios usam `ChartCanvas`, um wrapper fino do Chart.js que recria o gráfico quando os dados mudam.

## Ambientes

| `APP_ENV` | Profile | Observações |
| --- | --- | --- |
| `dev` | `dev` | padrão quando `APP_ENV` não é definido |
| `test` | `test` | banco `comercialhub_test`, BCrypt 4, log de ambiente |
| `prod` | `prod` | credenciais obrigatórias via ambiente, Swagger desligado por padrão |

O `EnvironmentInfo` valida o valor de `app.environment` na inicialização e registra o ambiente e os profiles ativos. O frontend usa `VITE_APP_ENV` (derivado do modo do Vite) para exibir o selo de ambiente de teste e o sufixo no título.

## Estratégia de testes

- **Integração**: `AbstractIntegrationTest` sobe um PostgreSQL 16 via Testcontainers, aplica as migrations e valida o mapeamento JPA. Os testes cobrem autenticação, vínculos, isolamento entre empresas, ciclo de estoque e vendas, permissões e concorrência.
- **Unitários do backend**: regras de cliente, estoque, vendas, validação de documentos e utilitários de período/relatório com Mockito e JUnit 5.
- **Frontend**: Vitest cobre utilitários de formatação e a store de autenticação; Prettier padroniza o código.
- **E2E**: `frontend/e2e/smoke.mjs` percorre os fluxos principais em Chrome headless contra backend e banco reais.

## Limitações e evolução

- Access token sem refresh token e sem revogação por lista negra; a expiração é de 2 horas.
- Login sem rate limiting.
- Uma forma de pagamento por venda e desconto apenas no total.
- Séries diárias agrupadas por data UTC.
- Sem RLS no PostgreSQL; o isolamento é garantido na aplicação e coberto por testes.
- Sem convite de membros por e-mail.
- Próximos passos naturais: refresh token com rotação, rate limiting, RLS opcional, pagamentos divididos, Dockerfiles de produção e pipeline de deploy.

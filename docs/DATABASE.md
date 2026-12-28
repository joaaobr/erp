# Banco de dados

O schema é versionado por migrations Flyway em `backend/src/main/resources/db/migration`. O Hibernate roda com `ddl-auto=validate`, então qualquer divergência entre entidades e migrations impede a inicialização.

## Convenções

- Chaves primárias são `UUID` geradas pela aplicação.
- Datas e horas usam `TIMESTAMPTZ` e são mapeadas para `Instant` (UTC) em Java.
- Valores monetários usam `NUMERIC(15, 2)` e `BigDecimal`. O código nunca usa `double` ou `float` para dinheiro.
- Registros comerciais não são apagados fisicamente. Empresas, produtos e clientes usam status ou exclusão lógica para preservar histórico.
- Chaves estrangeiras usam `ON DELETE RESTRICT` para dados de negócio e `ON DELETE SET NULL` para referências opcionais de auditoria/usuário.
- Constraints e índices têm nomes explícitos (`fk_`, `uq_`, `chk_`, `idx_`).

## Migrations

| Versão | Arquivo | Resumo |
| --- | --- | --- |
| V1 | `V1__create_core_saas_tables.sql` | `companies`, `users`, `company_memberships` |
| V2 | `V2__create_products_table.sql` | `products` |
| V3 | `V3__create_audit_logs_table.sql` | `audit_logs` |
| V4 | `V4__create_customers_table.sql` | `customers` |
| V5 | `V5__create_sales_tables.sql` | `sales`, `sale_items` |
| V6 | `V6__create_inventory_movements_table.sql` | `inventory_movements` |

Migrations já aplicadas não devem ser editadas. O Flyway valida o checksum do arquivo contra o histórico (`flyway_schema_history`); alterações exigem uma nova migration (`V7`, `V8`...). Os comentários de cabeçalho de V1 a V3 foram mantidos porque essas migrations já tinham sido aplicadas em bancos existentes.

## Tabelas

### `companies`

| Coluna | Tipo | Observação |
| --- | --- | --- |
| `id` | UUID PK | |
| `name` | VARCHAR(150) | obrigatório |
| `legal_name`, `document`, `email`, `phone` | VARCHAR | opcionais |
| `status` | VARCHAR(20) | `ACTIVE`, `SUSPENDED`, `CANCELLED` |
| `created_at`, `updated_at` | TIMESTAMPTZ | preenchidos pelo auditing |

### `users`

Usuário global da plataforma; não pertence diretamente a uma empresa.

| Coluna | Tipo | Observação |
| --- | --- | --- |
| `id` | UUID PK | |
| `name` | VARCHAR(150) | obrigatório |
| `email` | VARCHAR(180) | obrigatório; único em `lower(email)` |
| `password_hash` | VARCHAR(255) | BCrypt |
| `status` | VARCHAR(20) | `ACTIVE`, `INACTIVE`, `LOCKED` |
| `last_login_at` | TIMESTAMPTZ | opcional |
| `created_at`, `updated_at` | TIMESTAMPTZ | |

Índice: `uq_users_email_lower (lower(email))`.

### `company_memberships`

| Coluna | Tipo | Observação |
| --- | --- | --- |
| `id` | UUID PK | |
| `company_id` | UUID FK → `companies` | |
| `user_id` | UUID FK → `users` | |
| `role` | VARCHAR(20) | `OWNER`, `ADMIN`, `OPERATOR` |
| `status` | VARCHAR(20) | `ACTIVE`, `REVOKED` |
| `created_at`, `updated_at` | TIMESTAMPTZ | |

Índice único parcial `uq_company_memberships_active (company_id, user_id) WHERE status = 'ACTIVE'` garante um vínculo ativo por usuário/empresa. Vínculos revogados permanecem na tabela. Índices de apoio por `(user_id, status)` e `(company_id, status)`.

### `products`

| Coluna | Tipo | Observação |
| --- | --- | --- |
| `id` | UUID PK | |
| `company_id` | UUID FK → `companies` | imutável |
| `name` | VARCHAR(150) | obrigatório |
| `sku` | VARCHAR(60) | normalizado em maiúsculas; único por empresa |
| `description` | VARCHAR(2000) | opcional |
| `purchase_price`, `sale_price` | NUMERIC(15, 2) | `>= 0` |
| `quantity` | INTEGER | saldo atual; `>= 0` |
| `minimum_stock` | INTEGER | `>= 0` |
| `active` | BOOLEAN | exclusão lógica |
| `created_at`, `updated_at` | TIMESTAMPTZ | |

Constraints: `uq_products_company_sku (company_id, sku)`, checks de preços, quantidade e estoque mínimo. Índices por `(company_id, name)` e `(company_id, active)`.

### `customers`

| Coluna | Tipo | Observação |
| --- | --- | --- |
| `id` | UUID PK | |
| `company_id` | UUID FK → `companies` | imutável |
| `name` | VARCHAR(150) | obrigatório |
| `document` | VARCHAR(14) | somente dígitos (CPF ou CNPJ) |
| `phone`, `email` | VARCHAR | opcionais |
| `address_line`, `city`, `state`, `zip_code` | VARCHAR | CEP com 8 dígitos, UF com 2 letras |
| `active` | BOOLEAN | exclusão lógica |
| `created_at`, `updated_at` | TIMESTAMPTZ | |

Índice único parcial `uq_customers_company_document (company_id, document) WHERE document IS NOT NULL` impede documentos duplicados dentro da empresa. Índice por `(company_id, name)`.

### `sales`

| Coluna | Tipo | Observação |
| --- | --- | --- |
| `id` | UUID PK | |
| `company_id` | UUID FK → `companies` | |
| `customer_id` | UUID FK → `customers` | opcional |
| `status` | VARCHAR(20) | `COMPLETED`, `CANCELLED` |
| `subtotal`, `discount`, `total` | NUMERIC(15, 2) | `>= 0`; `total = subtotal - discount` |
| `payment_method` | VARCHAR(20) | `CASH`, `PIX`, `CREDIT_CARD`, `DEBIT_CARD` |
| `sold_at` | TIMESTAMPTZ | data/hora da venda |
| `cancelled_at`, `cancellation_reason` | TIMESTAMPTZ / VARCHAR(255) | preenchidos no cancelamento |
| `created_by`, `cancelled_by` | UUID FK → `users` | opcionais (`SET NULL`) |
| `created_at`, `updated_at` | TIMESTAMPTZ | |

Índices por `(company_id, sold_at DESC)`, `(company_id, customer_id, sold_at DESC)` e `(company_id, status, sold_at DESC)`.

### `sale_items`

| Coluna | Tipo | Observação |
| --- | --- | --- |
| `id` | UUID PK | |
| `sale_id` | UUID FK → `sales` | `ON DELETE CASCADE` |
| `company_id` | UUID FK → `companies` | redundante para consultas por tenant |
| `product_id` | UUID FK → `products` | |
| `product_name`, `product_sku` | VARCHAR | snapshot no momento da venda |
| `quantity` | INTEGER | `> 0` |
| `unit_price`, `line_total` | NUMERIC(15, 2) | `>= 0` |
| `created_at`, `updated_at` | TIMESTAMPTZ | |

Constraint `uq_sale_items_sale_product (sale_id, product_id)` impede o mesmo produto duas vezes na mesma venda. Índices por `sale_id` e `(company_id, product_id)`.

### `inventory_movements`

| Coluna | Tipo | Observação |
| --- | --- | --- |
| `id` | UUID PK | |
| `company_id` | UUID FK → `companies` | |
| `product_id` | UUID FK → `products` | |
| `type` | VARCHAR(30) | `ENTRY`, `EXIT`, `ADJUSTMENT`, `LOSS`, `SALE`, `SALE_CANCELLATION` |
| `quantity` | INTEGER | assinada; diferente de zero |
| `balance_before`, `balance_after` | INTEGER | `>= 0` |
| `reason` | VARCHAR(255) | opcional |
| `sale_id` | UUID FK → `sales` | preenchido em vendas e estornos |
| `actor_user_id` | UUID FK → `users` | opcional (`SET NULL`) |
| `created_at` | TIMESTAMPTZ | registro imutável |

Checks: `quantity <> 0`, `balance_before >= 0`, `balance_after >= 0` e `balance_after = balance_before + quantity`. Índices por `(company_id, created_at DESC)`, `(company_id, product_id, created_at DESC)` e `sale_id`.

### `audit_logs`

| Coluna | Tipo | Observação |
| --- | --- | --- |
| `id` | UUID PK | |
| `company_id` | UUID FK → `companies` | opcional |
| `actor_user_id` | UUID FK → `users` | opcional |
| `action` | VARCHAR(80) | ex.: `sale.created`, `membership.role_updated` |
| `entity_type`, `entity_id` | VARCHAR(60) / UUID | entidade afetada |
| `details` | JSONB | dados complementares sem segredos |
| `created_at` | TIMESTAMPTZ | |

## Relações principais

```text
companies 1---N company_memberships N---1 users
companies 1---N products
companies 1---N customers
companies 1---N sales
customers 1---N sales (customer_id opcional)
sales     1---N sale_items N---1 products
companies 1---N inventory_movements N---1 products
sales     1---N inventory_movements (sale_id opcional)
companies 1---N audit_logs
users     1---N audit_logs / sales / inventory_movements (referências opcionais)
```

## Consistência de estoque

O saldo em `products.quantity` e o histórico em `inventory_movements` são alterados na mesma transação. O serviço bloqueia o produto com `SELECT ... FOR UPDATE` antes de calcular o novo saldo; os checks do banco reforçam a invariante de saldo não negativo e a coerência entre saldo anterior, quantidade e saldo posterior.

## Operação local

```powershell
docker compose up -d postgres
```

O container executa `docker/postgres/init/01-create-test-db.sql` na primeira inicialização do volume, criando `comercialhub_test` além de `comercialhub`. Para recriar tudo do zero:

```powershell
docker compose down -v
docker compose up -d postgres
```

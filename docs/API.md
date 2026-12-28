# API

Base URL local: `http://localhost:8080/api/v1`

A documentação interativa fica em `/swagger-ui.html` e o JSON OpenAPI em `/v3/api-docs` quando o Swagger está habilitado (`dev` e `test`; em `prod` o padrão é desligado).

## Autenticação

O login acontece em duas etapas porque um usuário pode participar de várias empresas.

1. `POST /auth/login` com `{ "email", "password" }` retorna `selectionToken` (10 minutos) e `companies`.
2. `POST /auth/select-company` com `Authorization: Bearer <selectionToken>` e `{ "companyId" }` retorna o `accessToken` (2 horas) já vinculado à empresa escolhida.
3. `POST /auth/switch-company` com access token e `{ "companyId" }` troca de empresa sem novo login.

O access token contém `sub` (usuário), `cid` (empresa), `mid` (vínculo) e `token_use=access`. O token de seleção tem `token_use=company_selection` e não acessa rotas protegidas.

Rotas públicas: `POST /auth/register-company`, `POST /auth/login`, `POST /auth/select-company`, Swagger, `/actuator/health` e `/actuator/info`.

## Erros

```json
{
  "timestamp": "2026-12-28T14:00:00Z",
  "status": 400,
  "code": "VALIDATION_ERROR",
  "message": "Dados de entrada inválidos",
  "path": "/api/v1/sales",
  "fieldErrors": {
    "items": "Informe ao menos um item na venda"
  }
}
```

| Código | Status | Quando ocorre |
| --- | --- | --- |
| `VALIDATION_ERROR` | 400 | Bean Validation em corpo ou parâmetros |
| `MALFORMED_REQUEST` | 400 | JSON inválido ou enum desconhecido |
| `INVALID_REQUEST` | 400 | Parâmetro obrigatório ausente ou tipo inválido |
| `BAD_REQUEST` | 400 | Regra de entrada (ex.: documento inválido, desconto acima do subtotal) |
| `UNAUTHORIZED` | 401 | Sem token, token inválido/expirado ou credenciais incorretas |
| `FORBIDDEN` | 403 | Perfil sem permissão ou regra de hierarquia |
| `ACCESS_DENIED` | 403 | `@PreAuthorize` negou a operação |
| `TENANT_ACCESS_DENIED` | 403 | Vínculo revogado/inativo ou token apontando para vínculo antigo |
| `RESOURCE_NOT_FOUND` | 404 | Registro inexistente na empresa ativa |
| `CONFLICT` | 409 | Duplicidade, estoque insuficiente, último `OWNER`, venda já cancelada |
| `DATA_INTEGRITY_VIOLATION` | 409 | Violação de constraint não capturada antes pelo serviço |
| `INTERNAL_ERROR` | 500 | Falha inesperada |

## Convenções

- Listagens usam `page` (base 0), `size` (1 a 100) e retornam `{ content, page, size, totalElements, totalPages, first, last }`.
- Filtros de período usam `from` e `to` como `Instant` ISO-8601 (ex.: `2026-12-28T03:00:00Z`). Quando omitidos, o padrão é os últimos 30 dias; o período máximo é de 366 dias.
- `companyId` nunca é aceito em rotas de negócio; a empresa vem do access token.

## Endpoints

### Autenticação e sessão

| Método | Rota | Acesso | Descrição |
| --- | --- | --- | --- |
| POST | `/auth/register-company` | Público | Cria empresa, usuário `OWNER` e vínculo; retorna sessão |
| POST | `/auth/login` | Público | Valida credenciais e retorna token de seleção + empresas |
| POST | `/auth/select-company` | Token de seleção | Emite access token para a empresa escolhida |
| POST | `/auth/switch-company` | Access token | Troca a empresa ativa |
| GET | `/auth/me` | Access token | Usuário, empresa ativa, perfil e empresas acessíveis |

### Empresas e membros

| Método | Rota | Acesso | Descrição |
| --- | --- | --- | --- |
| POST | `/companies` | Autenticado | Cria nova empresa para o usuário (torna-se `OWNER`); use `switch-company` para ativá-la |
| GET | `/companies/current` | Membro | Empresa ativa |
| PATCH | `/companies/current` | `OWNER`, `ADMIN` | Atualização parcial dos dados da empresa |
| GET | `/members` | `OWNER`, `ADMIN` | Membros ativos |
| POST | `/members` | `OWNER`, `ADMIN` | Vincula usuário existente por e-mail |
| PATCH | `/members/{id}` | `OWNER`, `ADMIN` | Altera perfil; protege o último `OWNER` |
| DELETE | `/members/{id}` | `OWNER`, `ADMIN` | Revoga vínculo; protege o último `OWNER` |

### Produtos

| Método | Rota | Acesso | Descrição |
| --- | --- | --- | --- |
| GET | `/products?search&active&page&size` | Membro | Lista com busca por nome/SKU e filtro por status |
| GET | `/products/{id}` | Membro | Detalhe |
| POST | `/products` | `OWNER`, `ADMIN` | Cadastra produto (SKU normalizado e único por empresa) |
| PUT | `/products/{id}` | `OWNER`, `ADMIN` | Atualiza dados cadastrais; não altera saldo |
| DELETE | `/products/{id}` | `OWNER`, `ADMIN` | Desativa produto (exclusão lógica) |

### Clientes

| Método | Rota | Acesso | Descrição |
| --- | --- | --- | --- |
| GET | `/customers?search&active&page&size` | Membro | Lista com busca por nome, documento, e-mail ou telefone |
| GET | `/customers/{id}` | Membro | Detalhe |
| POST | `/customers` | Todos os perfis | Cadastra cliente |
| PUT | `/customers/{id}` | Todos os perfis | Atualiza cliente; só `OWNER`/`ADMIN` alteram `active` |
| DELETE | `/customers/{id}` | `OWNER`, `ADMIN` | Desativa cliente |
| GET | `/customers/{id}/purchases` | Membro | Histórico de vendas e totais (somente `COMPLETED`) |

O campo `document` aceita CPF ou CNPJ com ou sem máscara. O backend valida os dígitos verificadores e armazena apenas os dígitos.

### Estoque

| Método | Rota | Acesso | Descrição |
| --- | --- | --- | --- |
| GET | `/inventory/movements?productId&type&from&to&page&size` | Membro | Histórico de movimentações |
| POST | `/inventory/entries` | `OWNER`, `ADMIN` | Entrada de estoque |
| POST | `/inventory/exits` | `OWNER`, `ADMIN` | Saída manual |
| POST | `/inventory/losses` | `OWNER`, `ADMIN` | Perda |
| POST | `/inventory/adjustments` | `OWNER`, `ADMIN` | Ajuste para o saldo contado |
| GET | `/inventory/alerts` | Membro | Produtos ativos com saldo menor ou igual ao mínimo |

Corpo de entrada/saída/perda:

```json
{ "productId": "uuid", "quantity": 5, "reason": "Compra do fornecedor" }
```

Corpo de ajuste: `{ "productId": "uuid", "countedQuantity": 12, "reason": "Contagem mensal" }`.

### Vendas

| Método | Rota | Acesso | Descrição |
| --- | --- | --- | --- |
| GET | `/sales?from&to&customerId&status&page&size` | Membro | Histórico paginado |
| POST | `/sales` | Todos os perfis | Registra venda e baixa estoque |
| GET | `/sales/{id}` | Membro | Detalhe com itens |
| POST | `/sales/{id}/cancel` | `OWNER`, `ADMIN` | Cancela a venda e estorna o estoque |

Exemplo de criação:

```json
{
  "customerId": "uuid-ou-null",
  "items": [
    { "productId": "uuid", "quantity": 2, "unitPrice": 32.90 },
    { "productId": "uuid", "quantity": 1, "unitPrice": null }
  ],
  "discount": 5.00,
  "paymentMethod": "PIX"
}
```

`unitPrice` nulo usa o preço de venda atual do produto. `paymentMethod` aceita `CASH`, `PIX`, `CREDIT_CARD` ou `DEBIT_CARD`. O total é calculado no servidor (`subtotal - discount`).

### Dashboard e relatórios

| Método | Rota | Acesso | Descrição |
| --- | --- | --- | --- |
| GET | `/dashboard?from&to` | Membro | KPIs, série diária, formas de pagamento, top produtos e estoque baixo |
| GET | `/reports/sales?from&to` | Membro | Indicadores financeiros, vendas por produto, cliente, pagamento e dia |
| GET | `/reports/inventory?from&to` | Membro | Posição de estoque e resumo das movimentações por tipo |

## Exemplo de fluxo

```bash
BASE=http://localhost:8080/api/v1

curl -s -X POST $BASE/auth/register-company -H "Content-Type: application/json" \
  -d '{"companyName":"Minha Loja","userName":"Maria Silva","email":"maria@minhaloja.com","password":"SenhaForte123"}'

curl -s -X POST $BASE/auth/login -H "Content-Type: application/json" \
  -d '{"email":"maria@minhaloja.com","password":"SenhaForte123"}'

curl -s -X POST $BASE/auth/select-company -H "Content-Type: application/json" \
  -H "Authorization: Bearer $SELECTION_TOKEN" \
  -d '{"companyId":"COMPANY_ID"}'

curl -s "$BASE/dashboard" -H "Authorization: Bearer $ACCESS_TOKEN"
```

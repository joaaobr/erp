# Contribuição

## Preparação do ambiente

```powershell
docker compose up -d postgres

cd backend
.\mvnw.cmd spring-boot:run

cd frontend
npm install
npm run dev
```

Para rodar em modo de teste, use `APP_ENV=test` no backend e `npm run dev:test` no frontend. O banco `comercialhub_test` é criado pelo script de inicialização do PostgreSQL em volumes novos.

## Antes de abrir um pull request

```powershell
cd backend
.\mvnw.cmd test

cd frontend
npm run format:check
npm run test:unit
npm run build
```

Se a mudança afetar fluxos de tela, rode também `npm run test:e2e` com backend em `APP_ENV=test` e frontend em `npm run dev:test`.

## Padrões do backend

- Controllers recebem e devolvem DTOs; entidades JPA não são expostas.
- Validação de entrada com Bean Validation. Regras de negócio e autorização ficam no service.
- Toda consulta de dados de uma empresa filtra por `company_id`; use `...AndCompanyId` nos repositórios e obtenha o tenant via `TenantProvider.currentTenant()`.
- Dinheiro usa `BigDecimal` com escala 2. Não use `double` ou `float`.
- Alterações de estoque devem passar por `InventoryService.recordMovement`, com o produto bloqueado por `findByIdAndCompanyIdForUpdate` na mesma transação.
- Operações relevantes registram auditoria via `AuditService` com constantes de `AuditActions`, sem incluir senhas ou tokens.
- Exceções de negócio usam as classes de `common.exception`, que o `GlobalExceptionHandler` converte para `ApiError`.
- Prefira nomes e testes claros a comentários. Comentários só são esperados quando explicam uma decisão não óbvia.
- Migrations já aplicadas não devem ser alteradas; crie uma nova versão.

## Padrões do frontend

- Código formatado com Prettier (`npm run format`).
- Chamadas HTTP ficam em `src/services`; componentes não montam URLs manualmente.
- A view é remontada ao trocar de empresa (`activeCompany.id` é a chave do `RouterView`); não guarde estado de empresa entre telas sem observar essa troca.
- Permissões na interface são apenas experiência do usuário; o backend continua sendo a fonte de verdade.
- Filtros de período usam `PeriodFilter` e paginação usa `PaginationBar`.
- Utilitários de formatação e store de autenticação têm testes em Vitest; novos comportamentos nessas camadas devem vir com testes.

## Commits e pull requests

- Commits pequenos, com mensagem no imperativo e escopo quando fizer sentido (ex.: `feat(sales): add cancellation reason`).
- Descreva no PR o problema, a solução e como testar.
- Inclua evidências de teste (saída de comandos ou capturas) quando houver mudança visual.
- Evite misturar refatorações grandes com correções de comportamento no mesmo PR.

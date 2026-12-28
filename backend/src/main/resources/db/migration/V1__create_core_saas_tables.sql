-- V1: fundação SaaS multiempresa (empresas, usuários e vínculos).

CREATE TABLE companies (
    id UUID PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    legal_name VARCHAR(180),
    document VARCHAR(20),
    email VARCHAR(180),
    phone VARCHAR(30),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_companies_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'CANCELLED'))
);

CREATE TABLE users (
    id UUID PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    email VARCHAR(180) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    last_login_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_users_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'LOCKED'))
);

-- E-mail é normalizado (trim + minúsculas) na aplicação; o índice garante unicidade case-insensitive.
CREATE UNIQUE INDEX uq_users_email_lower ON users (lower(email));

CREATE TABLE company_memberships (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL,
    user_id UUID NOT NULL,
    role VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_company_memberships_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_company_memberships_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_company_memberships_role CHECK (role IN ('OWNER', 'ADMIN', 'OPERATOR')),
    CONSTRAINT chk_company_memberships_status CHECK (status IN ('ACTIVE', 'REVOKED'))
);

-- Um único vínculo ATIVO por (empresa, usuário). Vínculos revogados permanecem como histórico.
CREATE UNIQUE INDEX uq_company_memberships_active
    ON company_memberships (company_id, user_id)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_company_memberships_user_status ON company_memberships (user_id, status);
CREATE INDEX idx_company_memberships_company_status ON company_memberships (company_id, status);

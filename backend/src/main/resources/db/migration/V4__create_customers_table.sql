CREATE TABLE customers (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL,
    name VARCHAR(150) NOT NULL,
    document VARCHAR(14),
    phone VARCHAR(30),
    email VARCHAR(180),
    address_line VARCHAR(200),
    city VARCHAR(100),
    state VARCHAR(2),
    zip_code VARCHAR(9),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_customers_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT
);

CREATE UNIQUE INDEX uq_customers_company_document
    ON customers (company_id, document)
    WHERE document IS NOT NULL;

CREATE INDEX idx_customers_company_name ON customers (company_id, name);

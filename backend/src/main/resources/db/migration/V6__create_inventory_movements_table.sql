CREATE TABLE inventory_movements (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL,
    product_id UUID NOT NULL,
    type VARCHAR(30) NOT NULL,
    quantity INTEGER NOT NULL,
    balance_before INTEGER NOT NULL,
    balance_after INTEGER NOT NULL,
    reason VARCHAR(255),
    sale_id UUID,
    actor_user_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_inventory_movements_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_inventory_movements_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE RESTRICT,
    CONSTRAINT fk_inventory_movements_sale FOREIGN KEY (sale_id) REFERENCES sales (id) ON DELETE RESTRICT,
    CONSTRAINT fk_inventory_movements_actor FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_inventory_movements_type CHECK (type IN ('ENTRY', 'EXIT', 'ADJUSTMENT', 'LOSS', 'SALE', 'SALE_CANCELLATION')),
    CONSTRAINT chk_inventory_movements_quantity CHECK (quantity <> 0),
    CONSTRAINT chk_inventory_movements_balance CHECK (
        balance_before >= 0 AND balance_after >= 0 AND balance_after = balance_before + quantity
    )
);

CREATE INDEX idx_inventory_movements_company_created ON inventory_movements (company_id, created_at DESC);
CREATE INDEX idx_inventory_movements_company_product ON inventory_movements (company_id, product_id, created_at DESC);
CREATE INDEX idx_inventory_movements_sale ON inventory_movements (sale_id);

package com.comercialhub.product;

import com.comercialhub.common.persistence.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "products")
public class Product extends TenantScopedEntity {

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 60)
    private String sku;

    @Column(length = 2000)
    private String description;

    @Column(name = "purchase_price", nullable = false, precision = 15, scale = 2)
    private BigDecimal purchasePrice;

    @Column(name = "sale_price", nullable = false, precision = 15, scale = 2)
    private BigDecimal salePrice;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "minimum_stock", nullable = false)
    private int minimumStock;

    @Column(nullable = false)
    private boolean active;

    protected Product() {
    }

    public Product(UUID companyId, String name, String sku, String description,
                   BigDecimal purchasePrice, BigDecimal salePrice,
                   int quantity, int minimumStock, boolean active) {
        super(companyId);
        this.name = name;
        this.sku = sku;
        this.description = description;
        this.purchasePrice = purchasePrice;
        this.salePrice = salePrice;
        this.quantity = quantity;
        this.minimumStock = minimumStock;
        this.active = active;
    }

    public void updateDetails(String name, String sku, String description,
                              BigDecimal purchasePrice, BigDecimal salePrice,
                              int minimumStock, boolean active) {
        this.name = name;
        this.sku = sku;
        this.description = description;
        this.purchasePrice = purchasePrice;
        this.salePrice = salePrice;
        this.minimumStock = minimumStock;
        this.active = active;
    }

    public void deactivate() {
        this.active = false;
    }

    public void changeQuantity(int quantity) {
        this.quantity = quantity;
    }

    public String getName() {
        return name;
    }

    public String getSku() {
        return sku;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getPurchasePrice() {
        return purchasePrice;
    }

    public BigDecimal getSalePrice() {
        return salePrice;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getMinimumStock() {
        return minimumStock;
    }

    public boolean isActive() {
        return active;
    }
}

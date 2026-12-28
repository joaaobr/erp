package com.comercialhub.customer;

import com.comercialhub.common.persistence.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "customers")
public class Customer extends TenantScopedEntity {

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 14)
    private String document;

    @Column(length = 30)
    private String phone;

    @Column(length = 180)
    private String email;

    @Column(name = "address_line", length = 200)
    private String addressLine;

    @Column(length = 100)
    private String city;

    @Column(length = 2)
    private String state;

    @Column(name = "zip_code", length = 9)
    private String zipCode;

    @Column(nullable = false)
    private boolean active;

    protected Customer() {
    }

    public Customer(UUID companyId, String name, String document, String phone, String email,
                    String addressLine, String city, String state, String zipCode, boolean active) {
        super(companyId);
        this.name = name;
        this.document = document;
        this.phone = phone;
        this.email = email;
        this.addressLine = addressLine;
        this.city = city;
        this.state = state;
        this.zipCode = zipCode;
        this.active = active;
    }

    public void updateDetails(String name, String document, String phone, String email,
                              String addressLine, String city, String state, String zipCode, boolean active) {
        this.name = name;
        this.document = document;
        this.phone = phone;
        this.email = email;
        this.addressLine = addressLine;
        this.city = city;
        this.state = state;
        this.zipCode = zipCode;
        this.active = active;
    }

    public void deactivate() {
        this.active = false;
    }

    public String getName() {
        return name;
    }

    public String getDocument() {
        return document;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public String getAddressLine() {
        return addressLine;
    }

    public String getCity() {
        return city;
    }

    public String getState() {
        return state;
    }

    public String getZipCode() {
        return zipCode;
    }

    public boolean isActive() {
        return active;
    }
}

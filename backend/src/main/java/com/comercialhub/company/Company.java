package com.comercialhub.company;

import com.comercialhub.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

@Entity
@Table(name = "companies")
public class Company extends BaseEntity {

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "legal_name", length = 180)
    private String legalName;

    @Column(length = 20)
    private String document;

    @Column(length = 180)
    private String email;

    @Column(length = 30)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CompanyStatus status;

    protected Company() {
    }

    public Company(String name) {
        this.name = name.trim();
        this.status = CompanyStatus.ACTIVE;
    }

    public void updateProfile(String name, String legalName, String document, String email, String phone) {
        this.name = name;
        this.legalName = legalName;
        this.document = document;
        this.email = email;
        this.phone = phone;
    }

    public String getName() {
        return name;
    }

    public String getLegalName() {
        return legalName;
    }

    public String getDocument() {
        return document;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public CompanyStatus getStatus() {
        return status;
    }
}

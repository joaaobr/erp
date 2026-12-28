package com.comercialhub.membership;

import com.comercialhub.common.persistence.BaseEntity;
import com.comercialhub.company.Company;
import com.comercialhub.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "company_memberships")
public class CompanyMembership extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false, updatable = false)
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MembershipRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MembershipStatus status;

    protected CompanyMembership() {
    }

    public CompanyMembership(Company company, User user, MembershipRole role) {
        this.company = company;
        this.user = user;
        this.role = role;
        this.status = MembershipStatus.ACTIVE;
    }

    public void changeRole(MembershipRole role) {
        this.role = role;
    }

    public void revoke() {
        this.status = MembershipStatus.REVOKED;
    }

    public Company getCompany() {
        return company;
    }

    public User getUser() {
        return user;
    }

    public MembershipRole getRole() {
        return role;
    }

    public MembershipStatus getStatus() {
        return status;
    }
}

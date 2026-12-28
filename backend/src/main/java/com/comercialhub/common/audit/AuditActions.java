package com.comercialhub.common.audit;

public final class AuditActions {

    public static final String COMPANY_REGISTERED = "company.registered";
    public static final String COMPANY_CREATED = "company.created";
    public static final String COMPANY_UPDATED = "company.updated";

    public static final String AUTH_LOGIN = "auth.login";
    public static final String AUTH_COMPANY_SELECTED = "auth.company_selected";
    public static final String AUTH_COMPANY_SWITCHED = "auth.company_switched";

    public static final String MEMBERSHIP_ADDED = "membership.added";
    public static final String MEMBERSHIP_ROLE_UPDATED = "membership.role_updated";
    public static final String MEMBERSHIP_REMOVED = "membership.removed";

    public static final String PRODUCT_CREATED = "product.created";
    public static final String PRODUCT_UPDATED = "product.updated";
    public static final String PRODUCT_DEACTIVATED = "product.deactivated";

    public static final String CUSTOMER_CREATED = "customer.created";
    public static final String CUSTOMER_UPDATED = "customer.updated";
    public static final String CUSTOMER_DEACTIVATED = "customer.deactivated";

    public static final String INVENTORY_MOVEMENT = "inventory.movement";

    public static final String SALE_CREATED = "sale.created";
    public static final String SALE_CANCELLED = "sale.cancelled";

    private AuditActions() {
    }
}

package com.comercialhub.security.context;

public interface TenantProvider {

    TenantContext currentTenant();
}

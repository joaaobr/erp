package com.comercialhub.security.jwt;

import io.jsonwebtoken.JwtException;

public enum TokenType {
    ACCESS("access"),
    COMPANY_SELECTION("company_selection");

    private final String claimValue;

    TokenType(String claimValue) {
        this.claimValue = claimValue;
    }

    public String claimValue() {
        return claimValue;
    }

    public static TokenType fromClaim(String claimValue) {
        for (TokenType type : values()) {
            if (type.claimValue.equals(claimValue)) {
                return type;
            }
        }
        throw new JwtException("Tipo de token inválido");
    }
}

package com.comercialhub.customer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = {"52998224725", "11144477735", "12345678909", "93541134780"})
    void acceptsValidCpf(String cpf) {
        assertThat(DocumentValidator.isValid(cpf)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"11222333000181", "11444777000161", "34028316000103", "45997418000153"})
    void acceptsValidCnpj(String cnpj) {
        assertThat(DocumentValidator.isValid(cnpj)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "52998224724",
            "11111111111",
            "00000000000",
            "5299822472",
            "529982247250",
            "11222333000182",
            "00000000000000",
            ""
    })
    void rejectsInvalidDocuments(String document) {
        assertThat(DocumentValidator.isValid(document)).isFalse();
    }

    @Test
    void rejectsNullDocument() {
        assertThat(DocumentValidator.isValid(null)).isFalse();
    }
}

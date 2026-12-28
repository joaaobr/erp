package com.comercialhub.product.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateProductRequest(
        @NotBlank(message = "O nome do produto é obrigatório")
        @Size(max = 150, message = "O nome do produto deve ter no máximo 150 caracteres")
        String name,

        @NotBlank(message = "O SKU é obrigatório")
        @Size(max = 60, message = "O SKU deve ter no máximo 60 caracteres")
        String sku,

        @Size(max = 2000, message = "A descrição deve ter no máximo 2000 caracteres")
        String description,

        @NotNull(message = "O preço de compra é obrigatório")
        @DecimalMin(value = "0.00", message = "O preço de compra não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "O preço de compra deve ter no máximo 13 dígitos inteiros e 2 decimais")
        BigDecimal purchasePrice,

        @NotNull(message = "O preço de venda é obrigatório")
        @DecimalMin(value = "0.00", message = "O preço de venda não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "O preço de venda deve ter no máximo 13 dígitos inteiros e 2 decimais")
        BigDecimal salePrice,

        @NotNull(message = "A quantidade inicial é obrigatória")
        @Min(value = 0, message = "A quantidade não pode ser negativa")
        Integer quantity,

        @NotNull(message = "O estoque mínimo é obrigatório")
        @Min(value = 0, message = "O estoque mínimo não pode ser negativo")
        Integer minimumStock,

        Boolean active
) {
}

package com.comercialhub.sale.dto;

import com.comercialhub.sale.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CreateSaleRequest(
        UUID customerId,

        @NotEmpty(message = "Informe ao menos um item na venda")
        @Size(max = 100, message = "Uma venda pode ter no máximo 100 itens")
        @Valid
        List<SaleItemRequest> items,

        @DecimalMin(value = "0.00", message = "O desconto não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "O desconto deve ter no máximo 13 dígitos inteiros e 2 decimais")
        BigDecimal discount,

        @NotNull(message = "A forma de pagamento é obrigatória")
        PaymentMethod paymentMethod
) {
}

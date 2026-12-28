package com.comercialhub.sale;

import com.comercialhub.common.api.PageResponse;
import com.comercialhub.sale.dto.CancelSaleRequest;
import com.comercialhub.sale.dto.CreateSaleRequest;
import com.comercialhub.sale.dto.SaleDetailResponse;
import com.comercialhub.sale.dto.SaleSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/sales")
@Validated
@Tag(name = "Vendas", description = "Vendas, itens, pagamentos, cancelamento e estorno de estoque")
@SecurityRequirement(name = "bearerAuth")
public class SaleController {

    private final SaleService saleService;

    public SaleController(SaleService saleService) {
        this.saleService = saleService;
    }

    @GetMapping
    @Operation(summary = "Lista vendas da empresa ativa com filtros por período, cliente e status")
    public PageResponse<SaleSummaryResponse> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) SaleStatus status,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page deve ser maior ou igual a 0") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size deve ser maior ou igual a 1")
            @Max(value = 100, message = "size deve ser menor ou igual a 100") int size) {
        return saleService.list(from, to, customerId, status, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN', 'OPERATOR')")
    @Operation(summary = "Registra uma venda, calcula valores e baixa o estoque automaticamente")
    public SaleDetailResponse create(@Valid @RequestBody CreateSaleRequest request) {
        return saleService.create(request);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalhe de uma venda com itens")
    public SaleDetailResponse get(@PathVariable UUID id) {
        return saleService.get(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Cancela uma venda e estorna o estoque dos itens")
    public SaleDetailResponse cancel(@PathVariable UUID id,
                                     @Valid @RequestBody(required = false) CancelSaleRequest request) {
        return saleService.cancel(id, request);
    }
}

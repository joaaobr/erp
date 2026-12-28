package com.comercialhub.inventory;

import com.comercialhub.common.api.PageResponse;
import com.comercialhub.inventory.dto.InventoryAdjustmentRequest;
import com.comercialhub.inventory.dto.InventoryMovementRequest;
import com.comercialhub.inventory.dto.InventoryMovementResponse;
import com.comercialhub.inventory.dto.LowStockProductResponse;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory")
@Validated
@Tag(name = "Estoque", description = "Movimentações, alertas e saldo dos produtos da empresa ativa")
@SecurityRequirement(name = "bearerAuth")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/movements")
    @Operation(summary = "Histórico de movimentações com filtros e paginação")
    public PageResponse<InventoryMovementResponse> listMovements(
            @RequestParam(required = false) UUID productId,
            @RequestParam(required = false) InventoryMovementType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page deve ser maior ou igual a 0") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size deve ser maior ou igual a 1")
            @Max(value = 100, message = "size deve ser menor ou igual a 100") int size) {
        return inventoryService.list(productId, type, from, to, page, size);
    }

    @PostMapping("/entries")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Registra entrada de estoque")
    public InventoryMovementResponse entry(@Valid @RequestBody InventoryMovementRequest request) {
        return inventoryService.entry(request);
    }

    @PostMapping("/exits")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Registra saída manual de estoque")
    public InventoryMovementResponse exit(@Valid @RequestBody InventoryMovementRequest request) {
        return inventoryService.exit(request);
    }

    @PostMapping("/losses")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Registra perda de estoque")
    public InventoryMovementResponse loss(@Valid @RequestBody InventoryMovementRequest request) {
        return inventoryService.loss(request);
    }

    @PostMapping("/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Ajusta o saldo para a quantidade contada")
    public InventoryMovementResponse adjust(@Valid @RequestBody InventoryAdjustmentRequest request) {
        return inventoryService.adjust(request);
    }

    @GetMapping("/alerts")
    @Operation(summary = "Lista produtos ativos com saldo igual ou abaixo do estoque mínimo")
    public List<LowStockProductResponse> alerts() {
        return inventoryService.lowStockAlerts();
    }
}

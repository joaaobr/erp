package com.comercialhub.customer;

import com.comercialhub.common.api.PageResponse;
import com.comercialhub.customer.dto.CustomerPurchaseHistoryResponse;
import com.comercialhub.customer.dto.CustomerRequest;
import com.comercialhub.customer.dto.CustomerResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers")
@Validated
@Tag(name = "Clientes", description = "Clientes da empresa ativa e histórico de compras")
@SecurityRequirement(name = "bearerAuth")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping
    @Operation(summary = "Lista clientes da empresa ativa com busca, filtro e paginação")
    public PageResponse<CustomerResponse> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page deve ser maior ou igual a 0") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size deve ser maior ou igual a 1")
            @Max(value = 100, message = "size deve ser menor ou igual a 100") int size) {
        return customerService.list(search, active, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtém um cliente da empresa ativa")
    public CustomerResponse get(@PathVariable UUID id) {
        return customerService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN', 'OPERATOR')")
    @Operation(summary = "Cadastra um cliente")
    public CustomerResponse create(@Valid @RequestBody CustomerRequest request) {
        return customerService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN', 'OPERATOR')")
    @Operation(summary = "Atualiza um cliente")
    public CustomerResponse update(@PathVariable UUID id, @Valid @RequestBody CustomerRequest request) {
        return customerService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Desativa um cliente (exclusão lógica)")
    public void deactivate(@PathVariable UUID id) {
        customerService.deactivate(id);
    }

    @GetMapping("/{id}/purchases")
    @Operation(summary = "Histórico de compras do cliente")
    public CustomerPurchaseHistoryResponse purchaseHistory(@PathVariable UUID id) {
        return customerService.purchaseHistory(id);
    }
}

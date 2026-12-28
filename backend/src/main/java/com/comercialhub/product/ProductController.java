package com.comercialhub.product;

import com.comercialhub.common.api.PageResponse;
import com.comercialhub.product.dto.CreateProductRequest;
import com.comercialhub.product.dto.ProductResponse;
import com.comercialhub.product.dto.UpdateProductRequest;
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
@RequestMapping("/api/v1/products")
@Validated
@Tag(name = "Produtos", description = "CRUD de produtos com escopo na empresa ativa do token")
@SecurityRequirement(name = "bearerAuth")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    @Operation(summary = "Lista produtos da empresa ativa",
            description = "Busca por nome ou SKU, filtro por ativo e paginação. Ordenação fixa: nome (asc), id (asc).")
    public PageResponse<ProductResponse> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page deve ser maior ou igual a 0") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size deve ser maior ou igual a 1")
            @Max(value = 100, message = "size deve ser menor ou igual a 100") int size) {
        return productService.list(search, active, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtém um produto da empresa ativa pelo id")
    public ProductResponse get(@PathVariable UUID id) {
        return productService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Cadastra um produto na empresa ativa",
            description = "SKU é normalizado em maiúsculas e único por empresa. A quantidade informada é o saldo inicial.")
    public ProductResponse create(@Valid @RequestBody CreateProductRequest request) {
        return productService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Atualiza os dados cadastrais de um produto da empresa ativa",
            description = "Não altera o saldo em estoque; movimentações serão feitas pelo módulo de estoque.")
    public ProductResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateProductRequest request) {
        return productService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Desativa (exclusão lógica) um produto da empresa ativa")
    public void deactivate(@PathVariable UUID id) {
        productService.deactivate(id);
    }
}

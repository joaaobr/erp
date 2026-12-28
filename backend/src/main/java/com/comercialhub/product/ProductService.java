package com.comercialhub.product;

import com.comercialhub.common.api.PageResponse;
import com.comercialhub.common.audit.AuditActions;
import com.comercialhub.common.audit.AuditService;
import com.comercialhub.common.exception.BadRequestException;
import com.comercialhub.common.exception.ConflictException;
import com.comercialhub.common.exception.ResourceNotFoundException;
import com.comercialhub.product.dto.CreateProductRequest;
import com.comercialhub.product.dto.ProductResponse;
import com.comercialhub.product.dto.UpdateProductRequest;
import com.comercialhub.security.context.TenantContext;
import com.comercialhub.security.context.TenantProvider;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final TenantProvider tenantProvider;
    private final AuditService auditService;

    public ProductService(ProductRepository productRepository,
                          TenantProvider tenantProvider,
                          AuditService auditService) {
        this.productRepository = productRepository;
        this.tenantProvider = tenantProvider;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> list(String search, Boolean active, int page, int size) {
        TenantContext tenant = tenantProvider.currentTenant();
        if (page < 0) {
            throw new BadRequestException("O parâmetro page deve ser maior ou igual a 0");
        }
        if (size < 1 || size > 100) {
            throw new BadRequestException("O parâmetro size deve estar entre 1 e 100");
        }

        String term = normalizeSearch(search);
        Specification<Product> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("companyId"), tenant.companyId()));
            if (term != null) {
                String pattern = "%" + escapeLike(term.toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern, '\\'),
                        cb.like(cb.lower(root.get("sku")), pattern, '\\')));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Pageable pageable = PageRequest.of(page, size,
                Sort.by(Sort.Order.asc("name").ignoreCase(), Sort.Order.asc("id")));
        Page<Product> result = productRepository.findAll(specification, pageable);
        return PageResponse.from(result, ProductResponse::from);
    }

    @Transactional(readOnly = true)
    public ProductResponse get(UUID id) {
        TenantContext tenant = tenantProvider.currentTenant();
        return ProductResponse.from(findTenantProduct(tenant.companyId(), id));
    }

    @Transactional
    public ProductResponse create(CreateProductRequest request) {
        TenantContext tenant = tenantProvider.currentTenant();
        String sku = normalizeSku(request.sku());
        if (productRepository.existsByCompanyIdAndSku(tenant.companyId(), sku)) {
            throw new ConflictException("Já existe um produto com o SKU informado nesta empresa");
        }

        boolean active = request.active() == null || request.active();
        Product product = new Product(
                tenant.companyId(),
                request.name().trim(),
                sku,
                normalizeDescription(request.description()),
                request.purchasePrice(),
                request.salePrice(),
                request.quantity(),
                request.minimumStock(),
                active);

        product = productRepository.saveAndFlush(product);
        auditService.record(tenant.companyId(), tenant.userId(), AuditActions.PRODUCT_CREATED,
                "PRODUCT", product.getId(),
                Map.of("sku", product.getSku(), "name", product.getName()));

        return ProductResponse.from(product);
    }

    @Transactional
    public ProductResponse update(UUID id, UpdateProductRequest request) {
        TenantContext tenant = tenantProvider.currentTenant();
        Product product = findTenantProduct(tenant.companyId(), id);

        String sku = normalizeSku(request.sku());
        if (productRepository.existsByCompanyIdAndSkuAndIdNot(tenant.companyId(), sku, product.getId())) {
            throw new ConflictException("Já existe um produto com o SKU informado nesta empresa");
        }

        boolean active = request.active() == null ? product.isActive() : request.active();
        product.updateDetails(
                request.name().trim(),
                sku,
                normalizeDescription(request.description()),
                request.purchasePrice(),
                request.salePrice(),
                request.minimumStock(),
                active);

        product = productRepository.saveAndFlush(product);
        auditService.record(tenant.companyId(), tenant.userId(), AuditActions.PRODUCT_UPDATED,
                "PRODUCT", product.getId(),
                Map.of("sku", product.getSku(), "name", product.getName()));

        return ProductResponse.from(product);
    }

    @Transactional
    public void deactivate(UUID id) {
        TenantContext tenant = tenantProvider.currentTenant();
        Product product = findTenantProduct(tenant.companyId(), id);
        if (!product.isActive()) {
            return;
        }
        product.deactivate();
        productRepository.saveAndFlush(product);
        auditService.record(tenant.companyId(), tenant.userId(), AuditActions.PRODUCT_DEACTIVATED,
                "PRODUCT", product.getId(), Map.of("sku", product.getSku()));
    }

    private Product findTenantProduct(UUID companyId, UUID id) {
        return productRepository.findByIdAndCompanyId(id, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Produto não encontrado"));
    }

    private static String normalizeSku(String rawSku) {
        String sku = rawSku.trim().toUpperCase(Locale.ROOT);
        if (sku.isEmpty()) {
            throw new BadRequestException("O SKU é obrigatório");
        }
        if (sku.length() > 60) {
            throw new BadRequestException("O SKU deve ter no máximo 60 caracteres");
        }
        return sku;
    }

    private static String normalizeDescription(String description) {
        if (description == null) {
            return null;
        }
        String trimmed = description.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String normalizeSearch(String search) {
        if (search == null) {
            return null;
        }
        String trimmed = search.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}

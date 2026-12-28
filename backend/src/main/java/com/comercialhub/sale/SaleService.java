package com.comercialhub.sale;

import com.comercialhub.common.api.PageResponse;
import com.comercialhub.common.audit.AuditActions;
import com.comercialhub.common.audit.AuditService;
import com.comercialhub.common.exception.BadRequestException;
import com.comercialhub.common.exception.ConflictException;
import com.comercialhub.common.exception.ResourceNotFoundException;
import com.comercialhub.customer.Customer;
import com.comercialhub.customer.CustomerRepository;
import com.comercialhub.inventory.InventoryMovementType;
import com.comercialhub.inventory.InventoryService;
import com.comercialhub.product.Product;
import com.comercialhub.product.ProductRepository;
import com.comercialhub.sale.dto.CancelSaleRequest;
import com.comercialhub.sale.dto.CreateSaleRequest;
import com.comercialhub.sale.dto.SaleDetailResponse;
import com.comercialhub.sale.dto.SaleItemRequest;
import com.comercialhub.sale.dto.SaleItemResponse;
import com.comercialhub.sale.dto.SaleSummaryResponse;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class SaleService {

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999999.99");

    private final SaleRepository saleRepository;
    private final SaleItemRepository saleItemRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final InventoryService inventoryService;
    private final TenantProvider tenantProvider;
    private final AuditService auditService;

    public SaleService(SaleRepository saleRepository,
                       SaleItemRepository saleItemRepository,
                       ProductRepository productRepository,
                       CustomerRepository customerRepository,
                       InventoryService inventoryService,
                       TenantProvider tenantProvider,
                       AuditService auditService) {
        this.saleRepository = saleRepository;
        this.saleItemRepository = saleItemRepository;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
        this.inventoryService = inventoryService;
        this.tenantProvider = tenantProvider;
        this.auditService = auditService;
    }

    @Transactional
    public SaleDetailResponse create(CreateSaleRequest request) {
        TenantContext tenant = tenantProvider.currentTenant();
        UUID companyId = tenant.companyId();

        List<SaleItemRequest> sortedItems = new ArrayList<>(request.items());
        sortedItems.sort(Comparator.comparing(SaleItemRequest::productId));

        Set<UUID> seenProducts = new HashSet<>();
        for (SaleItemRequest item : sortedItems) {
            if (!seenProducts.add(item.productId())) {
                throw new BadRequestException("Produto informado mais de uma vez na venda");
            }
        }

        String customerName = null;
        UUID customerId = null;
        if (request.customerId() != null) {
            Customer customer = customerRepository.findByIdAndCompanyId(request.customerId(), companyId)
                    .orElseThrow(() -> new ResourceNotFoundException("Cliente não encontrado"));
            if (!customer.isActive()) {
                throw new BadRequestException("Cliente inativo não pode ser usado em uma nova venda");
            }
            customerId = customer.getId();
            customerName = customer.getName();
        }

        List<DraftItem> drafts = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);

        for (SaleItemRequest item : sortedItems) {
            Product product = productRepository
                    .findByIdAndCompanyIdForUpdate(item.productId(), companyId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Produto não encontrado na venda: " + item.productId()));

            if (!product.isActive()) {
                throw new BadRequestException("Produto inativo não pode ser vendido: " + product.getName());
            }
            if (product.getQuantity() < item.quantity()) {
                throw new ConflictException("Estoque insuficiente para " + product.getName()
                        + " (disponível: " + product.getQuantity() + ", solicitado: " + item.quantity() + ")");
            }

            BigDecimal unitPrice = (item.unitPrice() == null ? product.getSalePrice() : item.unitPrice())
                    .setScale(2, RoundingMode.HALF_UP);
            if (unitPrice.compareTo(MAX_AMOUNT) > 0) {
                throw new BadRequestException("O preço unitário excede o limite permitido");
            }

            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(item.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            if (lineTotal.compareTo(MAX_AMOUNT) > 0) {
                throw new BadRequestException("O total do item excede o limite permitido: " + product.getName());
            }

            subtotal = subtotal.add(lineTotal);
            if (subtotal.compareTo(MAX_AMOUNT) > 0) {
                throw new BadRequestException("O valor total da venda excede o limite permitido");
            }
            drafts.add(new DraftItem(product, item.quantity(), unitPrice, lineTotal));
        }

        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal discount = (request.discount() == null ? BigDecimal.ZERO : request.discount())
                .setScale(2, RoundingMode.HALF_UP);
        if (discount.compareTo(subtotal) > 0) {
            throw new BadRequestException("O desconto não pode ser maior que o subtotal da venda");
        }
        BigDecimal total = subtotal.subtract(discount).setScale(2, RoundingMode.HALF_UP);

        Sale sale = saleRepository.saveAndFlush(new Sale(
                companyId, customerId, subtotal, discount, total,
                request.paymentMethod(), Instant.now(), tenant.userId()));

        List<SaleItem> saleItems = new ArrayList<>();
        for (DraftItem draft : drafts) {
            Product product = draft.product();
            saleItems.add(new SaleItem(
                    companyId, sale.getId(), product.getId(), product.getName(), product.getSku(),
                    draft.quantity(), draft.unitPrice(), draft.lineTotal()));
        }
        saleItemRepository.saveAll(saleItems);
        saleItemRepository.flush();

        String reason = "Venda " + shortId(sale.getId());
        for (DraftItem draft : drafts) {
            inventoryService.recordMovement(
                    draft.product(), -draft.quantity(), InventoryMovementType.SALE,
                    reason, sale.getId(), tenant.userId());
        }

        auditService.record(companyId, tenant.userId(), AuditActions.SALE_CREATED, "SALE", sale.getId(),
                Map.of("total", sale.getTotal().toPlainString(),
                        "itemCount", drafts.size(),
                        "paymentMethod", sale.getPaymentMethod().name()));

        return toDetail(sale, saleItems, customerName);
    }

    @Transactional
    public SaleDetailResponse cancel(UUID id, CancelSaleRequest request) {
        TenantContext tenant = tenantProvider.currentTenant();
        UUID companyId = tenant.companyId();

        Sale sale = saleRepository.findByIdAndCompanyIdForUpdate(id, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Venda não encontrada"));
        if (sale.getStatus() == SaleStatus.CANCELLED) {
            throw new ConflictException("Esta venda já foi cancelada");
        }

        List<SaleItem> items = saleItemRepository.findAllBySaleIdOrderByProductIdAsc(sale.getId());
        String reason = request == null ? null : trimToNull(request.reason());

        for (SaleItem item : items) {
            Product product = productRepository.findByIdAndCompanyIdForUpdate(item.getProductId(), companyId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Produto da venda não encontrado: " + item.getProductId()));
            inventoryService.recordMovement(
                    product, item.getQuantity(), InventoryMovementType.SALE_CANCELLATION,
                    "Estorno da venda " + shortId(sale.getId()), sale.getId(), tenant.userId());
        }

        sale.cancel(tenant.userId(), Instant.now(), reason);
        saleRepository.saveAndFlush(sale);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("total", sale.getTotal().toPlainString());
        if (reason != null) {
            details.put("reason", reason);
        }
        auditService.record(companyId, tenant.userId(), AuditActions.SALE_CANCELLED, "SALE", sale.getId(), details);

        return toDetail(sale, items, resolveCustomerName(companyId, sale.getCustomerId()));
    }

    @Transactional(readOnly = true)
    public SaleDetailResponse get(UUID id) {
        TenantContext tenant = tenantProvider.currentTenant();
        Sale sale = saleRepository.findByIdAndCompanyId(id, tenant.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Venda não encontrada"));
        List<SaleItem> items = saleItemRepository.findAllBySaleIdOrderByProductIdAsc(sale.getId());
        return toDetail(sale, items, resolveCustomerName(tenant.companyId(), sale.getCustomerId()));
    }

    @Transactional(readOnly = true)
    public PageResponse<SaleSummaryResponse> list(Instant from, Instant to, UUID customerId, SaleStatus status,
                                                  int page, int size) {
        TenantContext tenant = tenantProvider.currentTenant();
        if (page < 0) {
            throw new BadRequestException("O parâmetro page deve ser maior ou igual a 0");
        }
        if (size < 1 || size > 100) {
            throw new BadRequestException("O parâmetro size deve estar entre 1 e 100");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("Período inválido: a data inicial deve ser anterior ou igual à final");
        }

        UUID companyId = tenant.companyId();
        Specification<Sale> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("companyId"), companyId));
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("soldAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("soldAt"), to));
            }
            if (customerId != null) {
                predicates.add(cb.equal(root.get("customerId"), customerId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Order.desc("soldAt"), Sort.Order.desc("id")));
        Page<Sale> result = saleRepository.findAll(specification, pageable);
        List<Sale> sales = result.getContent();

        if (sales.isEmpty()) {
            return new PageResponse<>(List.of(), result.getNumber(), result.getSize(), result.getTotalElements(),
                    result.getTotalPages(), result.isFirst(), result.isLast());
        }

        Set<UUID> saleIds = sales.stream().map(Sale::getId).collect(Collectors.toSet());
        Map<UUID, Long> itemCounts = new HashMap<>();
        for (Object[] row : saleItemRepository.countBySaleIds(saleIds)) {
            itemCounts.put((UUID) row[0], (Long) row[1]);
        }

        Set<UUID> customerIds = sales.stream()
                .map(Sale::getCustomerId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> customerNames = customerIds.isEmpty()
                ? Map.of()
                : customerRepository.findAllByCompanyIdAndIdIn(companyId, customerIds).stream()
                .collect(Collectors.toMap(Customer::getId, Customer::getName));

        List<SaleSummaryResponse> content = sales.stream()
                .map(sale -> new SaleSummaryResponse(
                        sale.getId(),
                        sale.getSoldAt(),
                        sale.getCustomerId(),
                        sale.getCustomerId() == null ? null : customerNames.get(sale.getCustomerId()),
                        sale.getStatus(),
                        sale.getSubtotal(),
                        sale.getDiscount(),
                        sale.getTotal(),
                        sale.getPaymentMethod(),
                        itemCounts.getOrDefault(sale.getId(), 0L),
                        sale.getCancelledAt(),
                        sale.getCancellationReason()))
                .toList();

        return new PageResponse<>(content, result.getNumber(), result.getSize(), result.getTotalElements(),
                result.getTotalPages(), result.isFirst(), result.isLast());
    }

    private SaleDetailResponse toDetail(Sale sale, List<SaleItem> items, String customerName) {
        List<SaleItemResponse> itemResponses = items.stream().map(SaleItemResponse::from).toList();
        return new SaleDetailResponse(
                sale.getId(),
                sale.getSoldAt(),
                sale.getCustomerId(),
                customerName,
                sale.getStatus(),
                sale.getSubtotal(),
                sale.getDiscount(),
                sale.getTotal(),
                sale.getPaymentMethod(),
                itemResponses.size(),
                sale.getCancelledAt(),
                sale.getCancellationReason(),
                itemResponses
        );
    }

    private String resolveCustomerName(UUID companyId, UUID customerId) {
        if (customerId == null) {
            return null;
        }
        return customerRepository.findByIdAndCompanyId(customerId, companyId)
                .map(Customer::getName)
                .orElse("Cliente removido");
    }

    private static String shortId(UUID id) {
        return id.toString().substring(0, 8).toUpperCase();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record DraftItem(Product product, int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {
    }
}

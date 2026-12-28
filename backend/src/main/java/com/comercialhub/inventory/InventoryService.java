package com.comercialhub.inventory;

import com.comercialhub.common.api.PageResponse;
import com.comercialhub.common.audit.AuditActions;
import com.comercialhub.common.audit.AuditService;
import com.comercialhub.common.exception.BadRequestException;
import com.comercialhub.common.exception.ConflictException;
import com.comercialhub.common.exception.ResourceNotFoundException;
import com.comercialhub.inventory.dto.InventoryAdjustmentRequest;
import com.comercialhub.inventory.dto.InventoryMovementRequest;
import com.comercialhub.inventory.dto.InventoryMovementResponse;
import com.comercialhub.inventory.dto.LowStockProductResponse;
import com.comercialhub.product.Product;
import com.comercialhub.product.ProductRepository;
import com.comercialhub.security.context.TenantContext;
import com.comercialhub.security.context.TenantProvider;
import com.comercialhub.user.User;
import com.comercialhub.user.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class InventoryService {

    private static final int MAX_BALANCE = 1_000_000_000;

    private final InventoryMovementRepository movementRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final TenantProvider tenantProvider;
    private final AuditService auditService;

    public InventoryService(InventoryMovementRepository movementRepository,
                            ProductRepository productRepository,
                            UserRepository userRepository,
                            TenantProvider tenantProvider,
                            AuditService auditService) {
        this.movementRepository = movementRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.tenantProvider = tenantProvider;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<InventoryMovementResponse> list(UUID productId, InventoryMovementType type,
                                                        Instant from, Instant to, int page, int size) {
        TenantContext tenant = tenantProvider.currentTenant();
        if (page < 0) {
            throw new BadRequestException("O parâmetro page deve ser maior ou igual a 0");
        }
        if (size < 1 || size > 100) {
            throw new BadRequestException("O parâmetro size deve estar entre 1 e 100");
        }
        validatePeriod(from, to);

        Specification<InventoryMovement> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("companyId"), tenant.companyId()));
            if (productId != null) {
                predicates.add(cb.equal(root.get("productId"), productId));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        Page<InventoryMovement> result = movementRepository.findAll(specification, pageable);
        List<InventoryMovement> content = result.getContent();

        if (content.isEmpty()) {
            return PageResponse.from(result, movement -> InventoryMovementResponse.from(movement, null, null, null));
        }

        Set<UUID> productIds = content.stream().map(InventoryMovement::getProductId).collect(Collectors.toSet());
        Map<UUID, Product> products = productRepository.findAllByCompanyIdAndIdIn(tenant.companyId(), productIds)
                .stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        Set<UUID> actorIds = content.stream()
                .map(InventoryMovement::getActorUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<UUID, String> actorNames = actorIds.isEmpty()
                ? Map.of()
                : userRepository.findAllById(actorIds).stream()
                .collect(Collectors.toMap(User::getId, User::getName));

        return PageResponse.from(result, movement -> {
            Product product = products.get(movement.getProductId());
            return InventoryMovementResponse.from(
                    movement,
                    product == null ? null : product.getName(),
                    product == null ? null : product.getSku(),
                    movement.getActorUserId() == null ? null : actorNames.get(movement.getActorUserId()));
        });
    }

    @Transactional
    public InventoryMovementResponse entry(InventoryMovementRequest request) {
        return manualMovement(request, InventoryMovementType.ENTRY, request.quantity());
    }

    @Transactional
    public InventoryMovementResponse exit(InventoryMovementRequest request) {
        return manualMovement(request, InventoryMovementType.EXIT, -request.quantity());
    }

    @Transactional
    public InventoryMovementResponse loss(InventoryMovementRequest request) {
        return manualMovement(request, InventoryMovementType.LOSS, -request.quantity());
    }

    @Transactional
    public InventoryMovementResponse adjust(InventoryAdjustmentRequest request) {
        TenantContext tenant = tenantProvider.currentTenant();
        Product product = productRepository.findByIdAndCompanyIdForUpdate(request.productId(), tenant.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Produto não encontrado"));
        int delta = request.countedQuantity() - product.getQuantity();
        if (delta == 0) {
            throw new ConflictException("O saldo contado é igual ao saldo atual do produto");
        }
        InventoryMovement movement = recordMovement(
                product, delta, InventoryMovementType.ADJUSTMENT, trimToNull(request.reason()), null, tenant.userId());
        auditManualMovement(tenant, movement);
        return toResponse(movement, product, tenant.userId());
    }

    @Transactional(readOnly = true)
    public List<LowStockProductResponse> lowStockAlerts() {
        TenantContext tenant = tenantProvider.currentTenant();
        return productRepository.findLowStock(tenant.companyId()).stream()
                .map(LowStockProductResponse::from)
                .toList();
    }

    public InventoryMovement recordMovement(Product product, int delta, InventoryMovementType type,
                                            String reason, UUID saleId, UUID actorUserId) {
        if (delta == 0) {
            throw new BadRequestException("A movimentação deve alterar o saldo do produto");
        }
        int before = product.getQuantity();
        long afterValue = (long) before + delta;
        if (afterValue < 0) {
            throw new ConflictException(
                    "Estoque insuficiente para " + product.getName() + " (saldo atual: " + before + ")");
        }
        if (afterValue > MAX_BALANCE) {
            throw new BadRequestException("O saldo resultante excede o limite permitido");
        }

        int after = (int) afterValue;
        product.changeQuantity(after);
        productRepository.save(product);

        InventoryMovement movement = new InventoryMovement(
                product.getCompanyId(), product.getId(), type, delta, before, after, reason, saleId, actorUserId);
        return movementRepository.save(movement);
    }

    private InventoryMovementResponse manualMovement(InventoryMovementRequest request,
                                                     InventoryMovementType type, int delta) {
        TenantContext tenant = tenantProvider.currentTenant();
        Product product = productRepository.findByIdAndCompanyIdForUpdate(request.productId(), tenant.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Produto não encontrado"));
        InventoryMovement movement = recordMovement(
                product, delta, type, trimToNull(request.reason()), null, tenant.userId());
        auditManualMovement(tenant, movement);
        return toResponse(movement, product, tenant.userId());
    }

    private void auditManualMovement(TenantContext tenant, InventoryMovement movement) {
        auditService.record(tenant.companyId(), tenant.userId(), AuditActions.INVENTORY_MOVEMENT,
                "INVENTORY_MOVEMENT", movement.getId(),
                Map.of("productId", movement.getProductId().toString(),
                        "type", movement.getType().name(),
                        "quantity", movement.getQuantity(),
                        "balanceAfter", movement.getBalanceAfter()));
    }

    private InventoryMovementResponse toResponse(InventoryMovement movement, Product product, UUID actorUserId) {
        String actorName = actorUserId == null
                ? null
                : userRepository.findById(actorUserId).map(User::getName).orElse(null);
        return InventoryMovementResponse.from(movement, product.getName(), product.getSku(), actorName);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static void validatePeriod(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("Período inválido: a data inicial deve ser anterior ou igual à final");
        }
    }
}

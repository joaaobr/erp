package com.comercialhub.inventory;

import com.comercialhub.common.audit.AuditActions;
import com.comercialhub.common.audit.AuditService;
import com.comercialhub.common.exception.BadRequestException;
import com.comercialhub.common.exception.ConflictException;
import com.comercialhub.inventory.dto.InventoryAdjustmentRequest;
import com.comercialhub.inventory.dto.InventoryMovementRequest;
import com.comercialhub.inventory.dto.InventoryMovementResponse;
import com.comercialhub.inventory.dto.LowStockProductResponse;
import com.comercialhub.membership.MembershipRole;
import com.comercialhub.product.Product;
import com.comercialhub.product.ProductRepository;
import com.comercialhub.security.context.TenantContext;
import com.comercialhub.security.context.TenantProvider;
import com.comercialhub.user.User;
import com.comercialhub.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private InventoryMovementRepository movementRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private TenantProvider tenantProvider;

    @Mock
    private AuditService auditService;

    private final UUID userId = UUID.randomUUID();
    private final UUID companyId = UUID.randomUUID();
    private final UUID membershipId = UUID.randomUUID();

    private InventoryService inventoryService;

    @BeforeEach
    void setUp() {
        inventoryService = new InventoryService(
                movementRepository, productRepository, userRepository, tenantProvider, auditService);
    }

    private void authenticateAsOwner() {
        when(tenantProvider.currentTenant())
                .thenReturn(new TenantContext(userId, companyId, membershipId, MembershipRole.OWNER));
    }

    private Product product(UUID id, String name, String sku, int quantity) {
        Product product = new Product(
                companyId, name, sku, null, new BigDecimal("10.00"), new BigDecimal("20.00"), quantity, 3, true);
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }

    private void stubMovementSaveAndActor() {
        when(movementRepository.save(any(InventoryMovement.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findById(userId)).thenReturn(Optional.of(new User("Ana", "ana@exemplo.com", "hash")));
    }

    @Test
    void recordMovementUpdatesProductAndStoresSignedBalance() {
        UUID productId = UUID.randomUUID();
        UUID saleId = UUID.randomUUID();
        Product product = product(productId, "Café", "CAF-001", 10);
        when(movementRepository.save(any(InventoryMovement.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InventoryMovement movement = inventoryService.recordMovement(
                product, -4, InventoryMovementType.SALE, "Venda", saleId, userId);

        assertThat(product.getQuantity()).isEqualTo(6);
        ArgumentCaptor<InventoryMovement> captor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movementRepository).save(captor.capture());
        InventoryMovement saved = captor.getValue();

        assertThat(saved).isSameAs(movement);
        assertThat(saved.getCompanyId()).isEqualTo(companyId);
        assertThat(saved.getProductId()).isEqualTo(productId);
        assertThat(saved.getType()).isEqualTo(InventoryMovementType.SALE);
        assertThat(saved.getQuantity()).isEqualTo(-4);
        assertThat(saved.getBalanceBefore()).isEqualTo(10);
        assertThat(saved.getBalanceAfter()).isEqualTo(6);
        assertThat(saved.getReason()).isEqualTo("Venda");
        assertThat(saved.getSaleId()).isEqualTo(saleId);
        assertThat(saved.getActorUserId()).isEqualTo(userId);
        verify(productRepository).save(product);
    }

    @Test
    void recordMovementRejectsBalanceBelowZeroWithoutChangingProduct() {
        Product product = product(UUID.randomUUID(), "Café", "CAF-001", 2);

        assertThatThrownBy(() -> inventoryService.recordMovement(
                product, -3, InventoryMovementType.SALE, "Venda", UUID.randomUUID(), userId))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Estoque insuficiente para Café (saldo atual: 2)");

        assertThat(product.getQuantity()).isEqualTo(2);
        verifyNoInteractions(movementRepository, productRepository, userRepository, tenantProvider, auditService);
    }

    @Test
    void recordMovementRejectsZeroDelta() {
        Product product = product(UUID.randomUUID(), "Café", "CAF-001", 5);

        assertThatThrownBy(() -> inventoryService.recordMovement(
                product, 0, InventoryMovementType.ADJUSTMENT, null, null, userId))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("A movimentação deve alterar o saldo do produto");

        assertThat(product.getQuantity()).isEqualTo(5);
        verifyNoInteractions(movementRepository, productRepository);
    }

    @Test
    void entryAddsQuantityAuditsAndReturnsMovement() {
        authenticateAsOwner();
        UUID productId = UUID.randomUUID();
        Product product = product(productId, "Café", "CAF-001", 10);
        when(productRepository.findByIdAndCompanyIdForUpdate(productId, companyId)).thenReturn(Optional.of(product));
        stubMovementSaveAndActor();

        InventoryMovementResponse response = inventoryService.entry(
                new InventoryMovementRequest(productId, 5, "  Compra fornecedor  "));

        assertThat(product.getQuantity()).isEqualTo(15);
        assertThat(response.type()).isEqualTo(InventoryMovementType.ENTRY);
        assertThat(response.quantity()).isEqualTo(5);
        assertThat(response.balanceBefore()).isEqualTo(10);
        assertThat(response.balanceAfter()).isEqualTo(15);
        assertThat(response.reason()).isEqualTo("Compra fornecedor");
        assertThat(response.actorName()).isEqualTo("Ana");
        assertThat(response.productName()).isEqualTo("Café");
        verify(auditService).record(eq(companyId), eq(userId), eq(AuditActions.INVENTORY_MOVEMENT),
                eq("INVENTORY_MOVEMENT"), isNull(), anyMap());
    }

    @Test
    void exitRejectsQuantityAboveCurrentBalanceWithoutPersisting() {
        authenticateAsOwner();
        UUID productId = UUID.randomUUID();
        Product product = product(productId, "Café", "CAF-001", 4);
        when(productRepository.findByIdAndCompanyIdForUpdate(productId, companyId)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> inventoryService.exit(new InventoryMovementRequest(productId, 5, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Estoque insuficiente para Café (saldo atual: 4)");

        assertThat(product.getQuantity()).isEqualTo(4);
        verify(movementRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void lossDecreasesStockAndReturnsNegativeQuantity() {
        authenticateAsOwner();
        UUID productId = UUID.randomUUID();
        Product product = product(productId, "Café", "CAF-001", 6);
        when(productRepository.findByIdAndCompanyIdForUpdate(productId, companyId)).thenReturn(Optional.of(product));
        stubMovementSaveAndActor();

        InventoryMovementResponse response = inventoryService.loss(
                new InventoryMovementRequest(productId, 2, "Avaria no transporte"));

        assertThat(product.getQuantity()).isEqualTo(4);
        assertThat(response.type()).isEqualTo(InventoryMovementType.LOSS);
        assertThat(response.quantity()).isEqualTo(-2);
        assertThat(response.balanceBefore()).isEqualTo(6);
        assertThat(response.balanceAfter()).isEqualTo(4);
        assertThat(response.reason()).isEqualTo("Avaria no transporte");
    }

    @Test
    void adjustmentUsesCountedQuantityAsNewBalance() {
        authenticateAsOwner();
        UUID productId = UUID.randomUUID();
        Product product = product(productId, "Café", "CAF-001", 10);
        when(productRepository.findByIdAndCompanyIdForUpdate(productId, companyId)).thenReturn(Optional.of(product));
        stubMovementSaveAndActor();

        InventoryMovementResponse response = inventoryService.adjust(
                new InventoryAdjustmentRequest(productId, 7, "Contagem física"));

        assertThat(product.getQuantity()).isEqualTo(7);
        assertThat(response.type()).isEqualTo(InventoryMovementType.ADJUSTMENT);
        assertThat(response.quantity()).isEqualTo(-3);
        assertThat(response.balanceBefore()).isEqualTo(10);
        assertThat(response.balanceAfter()).isEqualTo(7);
        assertThat(response.reason()).isEqualTo("Contagem física");
        verify(auditService).record(eq(companyId), eq(userId), eq(AuditActions.INVENTORY_MOVEMENT),
                eq("INVENTORY_MOVEMENT"), isNull(), anyMap());
    }

    @Test
    void adjustmentRejectsCountEqualToCurrentBalance() {
        authenticateAsOwner();
        UUID productId = UUID.randomUUID();
        Product product = product(productId, "Café", "CAF-001", 7);
        when(productRepository.findByIdAndCompanyIdForUpdate(productId, companyId)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> inventoryService.adjust(new InventoryAdjustmentRequest(productId, 7, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("O saldo contado é igual ao saldo atual do produto");

        verify(movementRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void lowStockAlertsOnlyUsesProductsFromCurrentCompany() {
        authenticateAsOwner();
        Product outOfStock = product(UUID.randomUUID(), "Feijão", "FEI-001", 0);
        Product lowStock = product(UUID.randomUUID(), "Arroz", "ARR-001", 2);
        when(productRepository.findLowStock(companyId)).thenReturn(List.of(outOfStock, lowStock));

        List<LowStockProductResponse> alerts = inventoryService.lowStockAlerts();

        assertThat(alerts).extracting(LowStockProductResponse::name).containsExactly("Feijão", "Arroz");
        assertThat(alerts).extracting(LowStockProductResponse::quantity).containsExactly(0, 2);
        verify(productRepository).findLowStock(companyId);
        verifyNoInteractions(movementRepository, userRepository, auditService);
    }
}

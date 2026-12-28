package com.comercialhub.sale;

import com.comercialhub.common.audit.AuditActions;
import com.comercialhub.common.audit.AuditService;
import com.comercialhub.common.exception.BadRequestException;
import com.comercialhub.common.exception.ConflictException;
import com.comercialhub.common.exception.ResourceNotFoundException;
import com.comercialhub.customer.Customer;
import com.comercialhub.customer.CustomerRepository;
import com.comercialhub.inventory.InventoryMovementType;
import com.comercialhub.inventory.InventoryService;
import com.comercialhub.membership.MembershipRole;
import com.comercialhub.product.Product;
import com.comercialhub.product.ProductRepository;
import com.comercialhub.sale.dto.CancelSaleRequest;
import com.comercialhub.sale.dto.CreateSaleRequest;
import com.comercialhub.sale.dto.SaleDetailResponse;
import com.comercialhub.sale.dto.SaleItemRequest;
import com.comercialhub.security.context.TenantContext;
import com.comercialhub.security.context.TenantProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleServiceTest {

    private static final UUID PRODUCT_CAFE = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID PRODUCT_ARROZ = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID SALE_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Mock
    private SaleRepository saleRepository;

    @Mock
    private SaleItemRepository saleItemRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private TenantProvider tenantProvider;

    @Mock
    private AuditService auditService;

    private final UUID userId = UUID.randomUUID();
    private final UUID companyId = UUID.randomUUID();
    private final UUID membershipId = UUID.randomUUID();

    private SaleService saleService;

    @BeforeEach
    void setUp() {
        saleService = new SaleService(
                saleRepository, saleItemRepository, productRepository, customerRepository,
                inventoryService, tenantProvider, auditService);
    }

    private void authenticateAsOwner() {
        when(tenantProvider.currentTenant())
                .thenReturn(new TenantContext(userId, companyId, membershipId, MembershipRole.OWNER));
    }

    private Product product(UUID id, String name, String sku, int quantity, String salePrice, boolean active) {
        Product product = new Product(
                companyId, name, sku, null, new BigDecimal("10.00"), new BigDecimal(salePrice), quantity, 1, active);
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }

    private void stubSaleSave() {
        when(saleRepository.saveAndFlush(any(Sale.class))).thenAnswer(invocation -> {
            Sale sale = invocation.getArgument(0);
            ReflectionTestUtils.setField(sale, "id", SALE_ID);
            return sale;
        });
    }

    private Sale existingSale(BigDecimal total, PaymentMethod paymentMethod) {
        Sale sale = new Sale(
                companyId, null, total, BigDecimal.ZERO.setScale(2), total, paymentMethod,
                Instant.parse("2026-01-10T12:00:00Z"), userId);
        ReflectionTestUtils.setField(sale, "id", SALE_ID);
        return sale;
    }

    private String saleReference() {
        return SALE_ID.toString().substring(0, 8).toUpperCase();
    }

    @Test
    @SuppressWarnings("unchecked")
    void createCalculatesTotalsLocksProductsInOrderAndDeductsStock() {
        authenticateAsOwner();
        Product cafe = product(PRODUCT_CAFE, "Café", "CAF-001", 10, "32.90", true);
        Product arroz = product(PRODUCT_ARROZ, "Arroz", "ARR-001", 5, "19.90", true);
        when(productRepository.findByIdAndCompanyIdForUpdate(PRODUCT_CAFE, companyId)).thenReturn(Optional.of(cafe));
        when(productRepository.findByIdAndCompanyIdForUpdate(PRODUCT_ARROZ, companyId)).thenReturn(Optional.of(arroz));
        stubSaleSave();

        CreateSaleRequest request = new CreateSaleRequest(
                null,
                List.of(
                        new SaleItemRequest(PRODUCT_ARROZ, 1, new BigDecimal("18.00")),
                        new SaleItemRequest(PRODUCT_CAFE, 2, null)),
                new BigDecimal("5.00"),
                PaymentMethod.PIX);

        SaleDetailResponse response = saleService.create(request);

        assertThat(response.id()).isEqualTo(SALE_ID);
        assertThat(response.status()).isEqualTo(SaleStatus.COMPLETED);
        assertThat(response.customerId()).isNull();
        assertThat(response.customerName()).isNull();
        assertThat(response.subtotal()).isEqualByComparingTo("83.80");
        assertThat(response.discount()).isEqualByComparingTo("5.00");
        assertThat(response.total()).isEqualByComparingTo("78.80");
        assertThat(response.paymentMethod()).isEqualTo(PaymentMethod.PIX);
        assertThat(response.itemCount()).isEqualTo(2);
        assertThat(response.soldAt()).isNotNull();
        assertThat(response.items()).extracting(item -> item.lineTotal().stripTrailingZeros())
                .containsExactly(new BigDecimal("65.80").stripTrailingZeros(),
                        new BigDecimal("18.00").stripTrailingZeros());

        InOrder lockOrder = inOrder(productRepository);
        lockOrder.verify(productRepository).findByIdAndCompanyIdForUpdate(PRODUCT_CAFE, companyId);
        lockOrder.verify(productRepository).findByIdAndCompanyIdForUpdate(PRODUCT_ARROZ, companyId);

        ArgumentCaptor<Sale> saleCaptor = ArgumentCaptor.forClass(Sale.class);
        verify(saleRepository).saveAndFlush(saleCaptor.capture());
        Sale savedSale = saleCaptor.getValue();
        assertThat(savedSale.getCompanyId()).isEqualTo(companyId);
        assertThat(savedSale.getCreatedBy()).isEqualTo(userId);
        assertThat(savedSale.getStatus()).isEqualTo(SaleStatus.COMPLETED);
        assertThat(savedSale.getTotal()).isEqualByComparingTo("78.80");

        ArgumentCaptor<List<SaleItem>> itemsCaptor = ArgumentCaptor.forClass(List.class);
        verify(saleItemRepository).saveAll(itemsCaptor.capture());
        List<SaleItem> items = itemsCaptor.getValue();
        assertThat(items).hasSize(2);
        assertThat(items.get(0).getSaleId()).isEqualTo(SALE_ID);
        assertThat(items.get(0).getCompanyId()).isEqualTo(companyId);
        assertThat(items.get(0).getProductId()).isEqualTo(PRODUCT_CAFE);
        assertThat(items.get(0).getProductName()).isEqualTo("Café");
        assertThat(items.get(0).getProductSku()).isEqualTo("CAF-001");
        assertThat(items.get(0).getQuantity()).isEqualTo(2);
        assertThat(items.get(0).getUnitPrice()).isEqualByComparingTo("32.90");
        assertThat(items.get(0).getLineTotal()).isEqualByComparingTo("65.80");
        assertThat(items.get(1).getProductId()).isEqualTo(PRODUCT_ARROZ);
        assertThat(items.get(1).getUnitPrice()).isEqualByComparingTo("18.00");
        verify(saleItemRepository).flush();

        String reason = "Venda " + saleReference();
        verify(inventoryService).recordMovement(cafe, -2, InventoryMovementType.SALE, reason, SALE_ID, userId);
        verify(inventoryService).recordMovement(arroz, -1, InventoryMovementType.SALE, reason, SALE_ID, userId);
        verify(auditService).record(eq(companyId), eq(userId), eq(AuditActions.SALE_CREATED),
                eq("SALE"), eq(SALE_ID), anyMap());
        verifyNoInteractions(customerRepository);
    }

    @Test
    void createWithActiveCustomerKeepsCustomerReferenceAndName() {
        authenticateAsOwner();
        UUID customerId = UUID.randomUUID();
        Customer customer = new Customer(companyId, "Maria Silva", "52998224725", null, null, null, null, null, null, true);
        ReflectionTestUtils.setField(customer, "id", customerId);
        Product cafe = product(PRODUCT_CAFE, "Café", "CAF-001", 5, "10.00", true);
        when(customerRepository.findByIdAndCompanyId(customerId, companyId)).thenReturn(Optional.of(customer));
        when(productRepository.findByIdAndCompanyIdForUpdate(PRODUCT_CAFE, companyId)).thenReturn(Optional.of(cafe));
        stubSaleSave();

        SaleDetailResponse response = saleService.create(new CreateSaleRequest(
                customerId, List.of(new SaleItemRequest(PRODUCT_CAFE, 1, null)), null, PaymentMethod.CASH));

        assertThat(response.customerId()).isEqualTo(customerId);
        assertThat(response.customerName()).isEqualTo("Maria Silva");
        assertThat(response.subtotal()).isEqualByComparingTo("10.00");
        assertThat(response.discount()).isEqualByComparingTo("0.00");
        assertThat(response.total()).isEqualByComparingTo("10.00");
        verify(inventoryService).recordMovement(cafe, -1, InventoryMovementType.SALE,
                "Venda " + saleReference(), SALE_ID, userId);
    }

    @Test
    void createRejectsInsufficientStockBeforePersistingAnything() {
        authenticateAsOwner();
        Product cafe = product(PRODUCT_CAFE, "Café", "CAF-001", 2, "10.00", true);
        when(productRepository.findByIdAndCompanyIdForUpdate(PRODUCT_CAFE, companyId)).thenReturn(Optional.of(cafe));

        assertThatThrownBy(() -> saleService.create(new CreateSaleRequest(
                null, List.of(new SaleItemRequest(PRODUCT_CAFE, 3, null)), null, PaymentMethod.CASH)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Estoque insuficiente para Café (disponível: 2, solicitado: 3)");

        verify(saleRepository, never()).saveAndFlush(any());
        verify(saleItemRepository, never()).saveAll(any());
        verifyNoInteractions(inventoryService, auditService);
    }

    @Test
    void createRejectsInactiveProduct() {
        authenticateAsOwner();
        Product cafe = product(PRODUCT_CAFE, "Café", "CAF-001", 5, "10.00", false);
        when(productRepository.findByIdAndCompanyIdForUpdate(PRODUCT_CAFE, companyId)).thenReturn(Optional.of(cafe));

        assertThatThrownBy(() -> saleService.create(new CreateSaleRequest(
                null, List.of(new SaleItemRequest(PRODUCT_CAFE, 1, null)), null, PaymentMethod.CASH)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Produto inativo não pode ser vendido: Café");

        verify(saleRepository, never()).saveAndFlush(any());
        verifyNoInteractions(inventoryService, auditService);
    }

    @Test
    void createRejectsDuplicatedProductBeforeTouchingRepositories() {
        authenticateAsOwner();

        assertThatThrownBy(() -> saleService.create(new CreateSaleRequest(
                null,
                List.of(new SaleItemRequest(PRODUCT_CAFE, 1, null), new SaleItemRequest(PRODUCT_CAFE, 1, null)),
                null, PaymentMethod.CASH)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Produto informado mais de uma vez na venda");

        verifyNoInteractions(productRepository, saleRepository, saleItemRepository,
                customerRepository, inventoryService, auditService);
    }

    @Test
    void createRejectsDiscountGreaterThanSubtotal() {
        authenticateAsOwner();
        Product cafe = product(PRODUCT_CAFE, "Café", "CAF-001", 5, "10.00", true);
        when(productRepository.findByIdAndCompanyIdForUpdate(PRODUCT_CAFE, companyId)).thenReturn(Optional.of(cafe));

        assertThatThrownBy(() -> saleService.create(new CreateSaleRequest(
                null, List.of(new SaleItemRequest(PRODUCT_CAFE, 1, null)), new BigDecimal("10.01"), PaymentMethod.CASH)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("O desconto não pode ser maior que o subtotal da venda");

        verify(saleRepository, never()).saveAndFlush(any());
        verify(saleItemRepository, never()).saveAll(any());
        verifyNoInteractions(inventoryService, auditService);
    }

    @Test
    void createRejectsInactiveCustomer() {
        authenticateAsOwner();
        UUID customerId = UUID.randomUUID();
        Customer customer = new Customer(companyId, "Maria", null, null, null, null, null, null, null, true);
        customer.deactivate();
        when(customerRepository.findByIdAndCompanyId(customerId, companyId)).thenReturn(Optional.of(customer));

        assertThatThrownBy(() -> saleService.create(new CreateSaleRequest(
                customerId, List.of(new SaleItemRequest(PRODUCT_CAFE, 1, null)), null, PaymentMethod.CASH)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Cliente inativo não pode ser usado em uma nova venda");

        verifyNoInteractions(productRepository, saleRepository, saleItemRepository, inventoryService, auditService);
    }

    @Test
    void cancelRestoresStockAndMarksSaleAsCancelled() {
        authenticateAsOwner();
        Sale sale = existingSale(new BigDecimal("30.00"), PaymentMethod.PIX);
        SaleItem cafeItem = new SaleItem(companyId, SALE_ID, PRODUCT_CAFE, "Café", "CAF-001",
                2, new BigDecimal("10.00"), new BigDecimal("20.00"));
        SaleItem arrozItem = new SaleItem(companyId, SALE_ID, PRODUCT_ARROZ, "Arroz", "ARR-001",
                1, new BigDecimal("10.00"), new BigDecimal("10.00"));
        Product cafe = product(PRODUCT_CAFE, "Café", "CAF-001", 3, "10.00", true);
        Product arroz = product(PRODUCT_ARROZ, "Arroz", "ARR-001", 4, "10.00", true);

        when(saleRepository.findByIdAndCompanyIdForUpdate(SALE_ID, companyId)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findAllBySaleIdOrderByProductIdAsc(SALE_ID)).thenReturn(List.of(cafeItem, arrozItem));
        when(productRepository.findByIdAndCompanyIdForUpdate(PRODUCT_CAFE, companyId)).thenReturn(Optional.of(cafe));
        when(productRepository.findByIdAndCompanyIdForUpdate(PRODUCT_ARROZ, companyId)).thenReturn(Optional.of(arroz));
        when(saleRepository.saveAndFlush(any(Sale.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SaleDetailResponse response = saleService.cancel(SALE_ID, new CancelSaleRequest("  Cliente desistiu  "));

        assertThat(response.status()).isEqualTo(SaleStatus.CANCELLED);
        assertThat(response.cancellationReason()).isEqualTo("Cliente desistiu");
        assertThat(response.cancelledAt()).isNotNull();
        assertThat(response.total()).isEqualByComparingTo("30.00");
        assertThat(response.items()).hasSize(2);
        assertThat(sale.getStatus()).isEqualTo(SaleStatus.CANCELLED);

        String reason = "Estorno da venda " + saleReference();
        verify(inventoryService).recordMovement(cafe, 2, InventoryMovementType.SALE_CANCELLATION, reason, SALE_ID, userId);
        verify(inventoryService).recordMovement(arroz, 1, InventoryMovementType.SALE_CANCELLATION, reason, SALE_ID, userId);
        verify(saleRepository).saveAndFlush(sale);
        verify(auditService).record(eq(companyId), eq(userId), eq(AuditActions.SALE_CANCELLED), eq("SALE"), eq(SALE_ID),
                argThat(details -> "30.00".equals(details.get("total")) && "Cliente desistiu".equals(details.get("reason"))));
    }

    @Test
    void cancelRejectsSaleThatWasAlreadyCancelled() {
        authenticateAsOwner();
        Sale sale = existingSale(new BigDecimal("30.00"), PaymentMethod.PIX);
        sale.cancel(userId, Instant.parse("2026-01-10T13:00:00Z"), "Cancelamento anterior");
        when(saleRepository.findByIdAndCompanyIdForUpdate(SALE_ID, companyId)).thenReturn(Optional.of(sale));

        assertThatThrownBy(() -> saleService.cancel(SALE_ID, null))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Esta venda já foi cancelada");

        verify(saleRepository, never()).saveAndFlush(any());
        verifyNoInteractions(saleItemRepository, productRepository, inventoryService, auditService);
    }

    @Test
    void cancelDoesNotTouchSalesFromAnotherCompany() {
        authenticateAsOwner();
        when(saleRepository.findByIdAndCompanyIdForUpdate(SALE_ID, companyId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> saleService.cancel(SALE_ID, null))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Venda não encontrada");

        verify(saleRepository, never()).saveAndFlush(any());
        verifyNoInteractions(saleItemRepository, productRepository, inventoryService, auditService);
    }

    @Test
    void getReturnsItemsAndResolvesOnlyTheActiveCompanySale() {
        authenticateAsOwner();
        Sale sale = existingSale(new BigDecimal("20.00"), PaymentMethod.DEBIT_CARD);
        SaleItem item = new SaleItem(companyId, SALE_ID, PRODUCT_CAFE, "Café", "CAF-001",
                2, new BigDecimal("10.00"), new BigDecimal("20.00"));
        when(saleRepository.findByIdAndCompanyId(SALE_ID, companyId)).thenReturn(Optional.of(sale));
        when(saleItemRepository.findAllBySaleIdOrderByProductIdAsc(SALE_ID)).thenReturn(List.of(item));

        SaleDetailResponse response = saleService.get(SALE_ID);

        assertThat(response.id()).isEqualTo(SALE_ID);
        assertThat(response.customerName()).isNull();
        assertThat(response.itemCount()).isEqualTo(1);
        assertThat(response.items().get(0).productName()).isEqualTo("Café");
        assertThat(response.items().get(0).lineTotal()).isEqualByComparingTo("20.00");
        verify(saleRepository).findByIdAndCompanyId(SALE_ID, companyId);
        verifyNoInteractions(customerRepository, inventoryService, auditService);
    }
}

package com.comercialhub.product;

import com.comercialhub.common.audit.AuditActions;
import com.comercialhub.common.audit.AuditService;
import com.comercialhub.common.exception.ConflictException;
import com.comercialhub.common.exception.ResourceNotFoundException;
import com.comercialhub.membership.MembershipRole;
import com.comercialhub.product.dto.CreateProductRequest;
import com.comercialhub.product.dto.ProductResponse;
import com.comercialhub.product.dto.UpdateProductRequest;
import com.comercialhub.security.context.TenantContext;
import com.comercialhub.security.context.TenantProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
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
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private TenantProvider tenantProvider;

    @Mock
    private AuditService auditService;

    private final UUID userId = UUID.randomUUID();
    private final UUID companyId = UUID.randomUUID();
    private final UUID otherCompanyId = UUID.randomUUID();
    private final UUID membershipId = UUID.randomUUID();

    private ProductService productService;

    @BeforeEach
    void setUp() {
        productService = new ProductService(productRepository, tenantProvider, auditService);
        when(tenantProvider.currentTenant())
                .thenReturn(new TenantContext(userId, companyId, membershipId, MembershipRole.OWNER));
    }

    @Test
    void createNormalizesFieldsScopesProductToTenantCompanyAndAudits() {
        when(productRepository.existsByCompanyIdAndSku(companyId, "SKU-001")).thenReturn(false);
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CreateProductRequest request = new CreateProductRequest(
                "  Café Especial  ", " sku-001 ", "  Torra média  ",
                new BigDecimal("18.50"), new BigDecimal("32.90"), 10, 3, null);

        ProductResponse response = productService.create(request);

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).saveAndFlush(captor.capture());
        Product saved = captor.getValue();

        assertThat(saved.getCompanyId()).isEqualTo(companyId).isNotEqualTo(otherCompanyId);
        assertThat(saved.getName()).isEqualTo("Café Especial");
        assertThat(saved.getSku()).isEqualTo("SKU-001");
        assertThat(saved.getDescription()).isEqualTo("Torra média");
        assertThat(saved.getPurchasePrice()).isEqualByComparingTo("18.50");
        assertThat(saved.getSalePrice()).isEqualByComparingTo("32.90");
        assertThat(saved.getQuantity()).isEqualTo(10);
        assertThat(saved.getMinimumStock()).isEqualTo(3);
        assertThat(saved.isActive()).isTrue();

        assertThat(response.companyId()).isEqualTo(companyId);
        assertThat(response.sku()).isEqualTo("SKU-001");
        verify(productRepository).existsByCompanyIdAndSku(companyId, "SKU-001");
        verify(auditService).record(eq(companyId), eq(userId), eq(AuditActions.PRODUCT_CREATED),
                eq("PRODUCT"), any(), anyMap());
    }

    @Test
    void createRejectsDuplicateSkuWithinSameCompanyWithoutSaving() {
        when(productRepository.existsByCompanyIdAndSku(companyId, "SKU-001")).thenReturn(true);
        CreateProductRequest request = new CreateProductRequest(
                "Produto", "sku-001", null,
                new BigDecimal("10.00"), new BigDecimal("20.00"), 1, 0, null);

        assertThatThrownBy(() -> productService.create(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("SKU");

        verify(productRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void getQueriesProductByTenantCompanyAndHidesForeignProducts() {
        UUID productId = UUID.randomUUID();
        when(productRepository.findByIdAndCompanyId(productId, companyId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.get(productId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Produto não encontrado");

        verify(productRepository).findByIdAndCompanyId(productId, companyId);
        verify(productRepository, never()).findById(any());
    }

    @Test
    void deactivateCannotTouchProductFromAnotherCompany() {
        UUID productId = UUID.randomUUID();
        when(productRepository.findByIdAndCompanyId(productId, companyId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.deactivate(productId))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(productRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void updateRejectsSkuConflictAndDoesNotPersist() {
        UUID productId = UUID.randomUUID();
        Product existing = new Product(companyId, "Produto", "SKU-002", null,
                new BigDecimal("10.00"), new BigDecimal("20.00"), 5, 1, true);
        when(productRepository.findByIdAndCompanyId(productId, companyId)).thenReturn(Optional.of(existing));
        when(productRepository.existsByCompanyIdAndSkuAndIdNot(eq(companyId), eq("SKU-001"), isNull()))
                .thenReturn(true);

        UpdateProductRequest request = new UpdateProductRequest(
                "Produto", "sku-001", null,
                new BigDecimal("10.00"), new BigDecimal("20.00"), 2, null);

        assertThatThrownBy(() -> productService.update(productId, request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("SKU");

        verify(productRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditService);
    }
}

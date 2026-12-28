package com.comercialhub.customer;

import com.comercialhub.common.audit.AuditActions;
import com.comercialhub.common.audit.AuditService;
import com.comercialhub.common.exception.BadRequestException;
import com.comercialhub.common.exception.ConflictException;
import com.comercialhub.common.exception.ForbiddenException;
import com.comercialhub.common.exception.ResourceNotFoundException;
import com.comercialhub.customer.dto.CustomerPurchaseHistoryResponse;
import com.comercialhub.customer.dto.CustomerRequest;
import com.comercialhub.customer.dto.CustomerResponse;
import com.comercialhub.membership.MembershipRole;
import com.comercialhub.sale.PaymentMethod;
import com.comercialhub.sale.Sale;
import com.comercialhub.sale.SaleRepository;
import com.comercialhub.sale.SaleStatus;
import com.comercialhub.security.context.TenantContext;
import com.comercialhub.security.context.TenantProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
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
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private SaleRepository saleRepository;

    @Mock
    private TenantProvider tenantProvider;

    @Mock
    private AuditService auditService;

    private final UUID userId = UUID.randomUUID();
    private final UUID companyId = UUID.randomUUID();
    private final UUID membershipId = UUID.randomUUID();

    private CustomerService customerService;

    @BeforeEach
    void setUp() {
        customerService = new CustomerService(customerRepository, saleRepository, tenantProvider, auditService);
    }

    private void authenticateAs(MembershipRole role) {
        when(tenantProvider.currentTenant())
                .thenReturn(new TenantContext(userId, companyId, membershipId, role));
    }

    private static CustomerRequest request(String name, String document, String state, String zipCode, Boolean active) {
        return new CustomerRequest(
                name, document, "(11) 99999-0000", "cliente@exemplo.com",
                "Rua A, 100", "São Paulo", state, zipCode, active);
    }

    @Test
    void createNormalizesFieldsAndScopesCustomerToTenant() {
        authenticateAs(MembershipRole.OWNER);
        when(customerRepository.existsByCompanyIdAndDocument(companyId, "52998224725")).thenReturn(false);
        when(customerRepository.saveAndFlush(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CustomerRequest request = new CustomerRequest(
                "  Maria Silva  ", "529.982.247-25", " (11) 98888-7777 ", " MARIA@EXEMPLO.COM ",
                " Rua das Flores, 100 ", " São Paulo ", "sp", "01310-100", null);

        CustomerResponse response = customerService.create(request);

        ArgumentCaptor<Customer> captor = ArgumentCaptor.forClass(Customer.class);
        verify(customerRepository).saveAndFlush(captor.capture());
        Customer saved = captor.getValue();

        assertThat(saved.getCompanyId()).isEqualTo(companyId);
        assertThat(saved.getName()).isEqualTo("Maria Silva");
        assertThat(saved.getDocument()).isEqualTo("52998224725");
        assertThat(saved.getPhone()).isEqualTo("(11) 98888-7777");
        assertThat(saved.getEmail()).isEqualTo("maria@exemplo.com");
        assertThat(saved.getAddressLine()).isEqualTo("Rua das Flores, 100");
        assertThat(saved.getCity()).isEqualTo("São Paulo");
        assertThat(saved.getState()).isEqualTo("SP");
        assertThat(saved.getZipCode()).isEqualTo("01310100");
        assertThat(saved.isActive()).isTrue();

        assertThat(response.companyId()).isEqualTo(companyId);
        assertThat(response.document()).isEqualTo("52998224725");
        verify(auditService).record(eq(companyId), eq(userId), eq(AuditActions.CUSTOMER_CREATED),
                eq("CUSTOMER"), any(), anyMap());
    }

    @Test
    void createRejectsInvalidCpfOrCnpj() {
        authenticateAs(MembershipRole.OWNER);

        assertThatThrownBy(() -> customerService.create(request("Maria", "111.111.111-11", "SP", "01310-100", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CPF/CNPJ inválido");

        verifyNoInteractions(customerRepository, auditService);
    }

    @Test
    void createRejectsInvalidStateAndZipCode() {
        authenticateAs(MembershipRole.OWNER);

        assertThatThrownBy(() -> customerService.create(request("Maria", "52998224725", "São Paulo", "01310-100", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("UF inválida");

        assertThatThrownBy(() -> customerService.create(request("Maria", "52998224725", "SP", "1310", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CEP inválido");

        verifyNoInteractions(customerRepository, auditService);
    }

    @Test
    void createRejectsDuplicateDocumentWithinCompany() {
        authenticateAs(MembershipRole.OWNER);
        when(customerRepository.existsByCompanyIdAndDocument(companyId, "52998224725")).thenReturn(true);

        assertThatThrownBy(() -> customerService.create(request("Outro Cliente", "529.982.247-25", "SP", "01310-100", null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Já existe um cliente com este CPF/CNPJ nesta empresa");

        verify(customerRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void updateRejectsDocumentOwnedByAnotherCustomer() {
        authenticateAs(MembershipRole.OWNER);
        UUID customerId = UUID.randomUUID();
        Customer existing = new Customer(companyId, "Maria", "52998224725", null, null, null, null, null, null, true);
        when(customerRepository.findByIdAndCompanyId(customerId, companyId)).thenReturn(Optional.of(existing));
        when(customerRepository.existsByCompanyIdAndDocumentAndIdNot(eq(companyId), eq("11222333000181"), isNull()))
                .thenReturn(true);

        assertThatThrownBy(() -> customerService.update(customerId,
                request("Maria", "11.222.333/0001-81", "SP", "01310-100", null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Já existe um cliente com este CPF/CNPJ nesta empresa");

        verify(customerRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void updateDoesNotAllowOperatorToChangeCustomerStatus() {
        authenticateAs(MembershipRole.OPERATOR);
        UUID customerId = UUID.randomUUID();
        Customer existing = new Customer(companyId, "Maria", null, null, null, null, null, null, null, true);
        when(customerRepository.findByIdAndCompanyId(customerId, companyId)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> customerService.update(customerId,
                request("Maria Atualizada", null, "SP", "01310-100", false)))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas OWNER ou ADMIN podem alterar o status do cliente");

        assertThat(existing.isActive()).isTrue();
        verify(customerRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void deactivateMarksCustomerInactiveAndAudits() {
        authenticateAs(MembershipRole.ADMIN);
        UUID customerId = UUID.randomUUID();
        Customer customer = new Customer(companyId, "Maria", null, null, null, null, null, null, null, true);
        when(customerRepository.findByIdAndCompanyId(customerId, companyId)).thenReturn(Optional.of(customer));

        customerService.deactivate(customerId);

        assertThat(customer.isActive()).isFalse();
        verify(customerRepository).saveAndFlush(customer);
        verify(auditService).record(eq(companyId), eq(userId), eq(AuditActions.CUSTOMER_DEACTIVATED),
                eq("CUSTOMER"), isNull(), anyMap());
    }

    @Test
    void getHidesCustomerFromAnotherCompany() {
        authenticateAs(MembershipRole.OWNER);
        UUID customerId = UUID.randomUUID();
        when(customerRepository.findByIdAndCompanyId(customerId, companyId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> customerService.get(customerId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Cliente não encontrado");

        verify(customerRepository, never()).findById(any());
    }

    @Test
    void purchaseHistoryCountsOnlyCompletedSales() {
        authenticateAs(MembershipRole.OWNER);
        UUID customerId = UUID.randomUUID();
        Customer customer = new Customer(companyId, "Maria", "52998224725", null, null, null, null, null, null, true);
        Instant firstPurchase = Instant.parse("2026-01-10T12:00:00Z");
        Instant secondPurchase = Instant.parse("2026-01-11T12:00:00Z");

        Sale completed = new Sale(companyId, null, new BigDecimal("100.00"), new BigDecimal("0.00"),
                new BigDecimal("100.00"), PaymentMethod.PIX, firstPurchase, userId);
        Sale cancelled = new Sale(companyId, null, new BigDecimal("50.00"), new BigDecimal("0.00"),
                new BigDecimal("50.00"), PaymentMethod.CASH, secondPurchase, userId);
        cancelled.cancel(userId, secondPurchase.plusSeconds(60), "Cliente desistiu");

        when(customerRepository.findByIdAndCompanyId(customerId, companyId)).thenReturn(Optional.of(customer));
        when(saleRepository.findByCompanyIdAndCustomerIdOrderBySoldAtDesc(eq(companyId), isNull()))
                .thenReturn(List.of(cancelled, completed));

        CustomerPurchaseHistoryResponse history = customerService.purchaseHistory(customerId);

        assertThat(history.customerName()).isEqualTo("Maria");
        assertThat(history.purchaseCount()).isEqualTo(1);
        assertThat(history.totalSpent()).isEqualByComparingTo("100.00");
        assertThat(history.lastPurchaseAt()).isEqualTo(firstPurchase);
        assertThat(history.purchases()).hasSize(2);
        assertThat(history.purchases()).extracting(CustomerPurchaseHistoryResponse.CustomerPurchaseResponse::status)
                .containsExactlyInAnyOrder(SaleStatus.COMPLETED, SaleStatus.CANCELLED);
    }
}

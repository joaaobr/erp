package com.comercialhub.customer;

import com.comercialhub.common.api.PageResponse;
import com.comercialhub.common.audit.AuditActions;
import com.comercialhub.common.audit.AuditService;
import com.comercialhub.common.exception.BadRequestException;
import com.comercialhub.common.exception.ConflictException;
import com.comercialhub.common.exception.ForbiddenException;
import com.comercialhub.common.exception.ResourceNotFoundException;
import com.comercialhub.customer.dto.CustomerPurchaseHistoryResponse;
import com.comercialhub.customer.dto.CustomerPurchaseHistoryResponse.CustomerPurchaseResponse;
import com.comercialhub.customer.dto.CustomerRequest;
import com.comercialhub.customer.dto.CustomerResponse;
import com.comercialhub.membership.MembershipRole;
import com.comercialhub.sale.Sale;
import com.comercialhub.sale.SaleRepository;
import com.comercialhub.sale.SaleStatus;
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
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final SaleRepository saleRepository;
    private final TenantProvider tenantProvider;
    private final AuditService auditService;

    public CustomerService(CustomerRepository customerRepository,
                           SaleRepository saleRepository,
                           TenantProvider tenantProvider,
                           AuditService auditService) {
        this.customerRepository = customerRepository;
        this.saleRepository = saleRepository;
        this.tenantProvider = tenantProvider;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerResponse> list(String search, Boolean active, int page, int size) {
        TenantContext tenant = tenantProvider.currentTenant();
        if (page < 0) {
            throw new BadRequestException("O parâmetro page deve ser maior ou igual a 0");
        }
        if (size < 1 || size > 100) {
            throw new BadRequestException("O parâmetro size deve estar entre 1 e 100");
        }

        String term = normalizeSearch(search);
        Specification<Customer> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("companyId"), tenant.companyId()));
            if (term != null) {
                String pattern = "%" + escapeLike(term.toLowerCase(Locale.ROOT)) + "%";
                List<Predicate> or = new ArrayList<>();
                or.add(cb.like(cb.lower(root.get("name")), pattern, '\\'));
                or.add(cb.like(cb.lower(cb.coalesce(root.get("document"), "")), pattern, '\\'));
                or.add(cb.like(cb.lower(cb.coalesce(root.get("email"), "")), pattern, '\\'));
                or.add(cb.like(cb.lower(cb.coalesce(root.get("phone"), "")), pattern, '\\'));
                predicates.add(cb.or(or.toArray(Predicate[]::new)));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Pageable pageable = PageRequest.of(page, size,
                Sort.by(Sort.Order.asc("name").ignoreCase(), Sort.Order.asc("id")));
        Page<Customer> result = customerRepository.findAll(specification, pageable);
        return PageResponse.from(result, CustomerResponse::from);
    }

    @Transactional(readOnly = true)
    public CustomerResponse get(UUID id) {
        TenantContext tenant = tenantProvider.currentTenant();
        return CustomerResponse.from(findTenantCustomer(tenant.companyId(), id));
    }

    @Transactional
    public CustomerResponse create(CustomerRequest request) {
        TenantContext tenant = tenantProvider.currentTenant();
        NormalizedCustomer normalized = normalize(request);

        if (normalized.document() != null
                && customerRepository.existsByCompanyIdAndDocument(tenant.companyId(), normalized.document())) {
            throw new ConflictException("Já existe um cliente com este CPF/CNPJ nesta empresa");
        }

        Customer customer = new Customer(
                tenant.companyId(), normalized.name(), normalized.document(), normalized.phone(),
                normalized.email(), normalized.addressLine(), normalized.city(), normalized.state(),
                normalized.zipCode(), true);
        customer = customerRepository.saveAndFlush(customer);

        auditService.record(tenant.companyId(), tenant.userId(), AuditActions.CUSTOMER_CREATED,
                "CUSTOMER", customer.getId(), Map.of("name", customer.getName()));

        return CustomerResponse.from(customer);
    }

    @Transactional
    public CustomerResponse update(UUID id, CustomerRequest request) {
        TenantContext tenant = tenantProvider.currentTenant();
        Customer customer = findTenantCustomer(tenant.companyId(), id);
        NormalizedCustomer normalized = normalize(request);

        if (normalized.document() != null
                && customerRepository.existsByCompanyIdAndDocumentAndIdNot(
                        tenant.companyId(), normalized.document(), customer.getId())) {
            throw new ConflictException("Já existe um cliente com este CPF/CNPJ nesta empresa");
        }

        boolean active = request.active() == null ? customer.isActive() : request.active();
        if (active != customer.isActive() && tenant.role() == MembershipRole.OPERATOR) {
            throw new ForbiddenException("Apenas OWNER ou ADMIN podem alterar o status do cliente");
        }
        customer.updateDetails(
                normalized.name(), normalized.document(), normalized.phone(), normalized.email(),
                normalized.addressLine(), normalized.city(), normalized.state(), normalized.zipCode(), active);
        customer = customerRepository.saveAndFlush(customer);

        auditService.record(tenant.companyId(), tenant.userId(), AuditActions.CUSTOMER_UPDATED,
                "CUSTOMER", customer.getId(), Map.of("name", customer.getName()));

        return CustomerResponse.from(customer);
    }

    @Transactional
    public void deactivate(UUID id) {
        TenantContext tenant = tenantProvider.currentTenant();
        Customer customer = findTenantCustomer(tenant.companyId(), id);
        if (!customer.isActive()) {
            return;
        }
        customer.deactivate();
        customerRepository.saveAndFlush(customer);
        auditService.record(tenant.companyId(), tenant.userId(), AuditActions.CUSTOMER_DEACTIVATED,
                "CUSTOMER", customer.getId(), Map.of("name", customer.getName()));
    }

    @Transactional(readOnly = true)
    public CustomerPurchaseHistoryResponse purchaseHistory(UUID id) {
        TenantContext tenant = tenantProvider.currentTenant();
        Customer customer = findTenantCustomer(tenant.companyId(), id);
        List<Sale> sales = saleRepository.findByCompanyIdAndCustomerIdOrderBySoldAtDesc(
                tenant.companyId(), customer.getId());

        List<CustomerPurchaseResponse> purchases = sales.stream()
                .map(sale -> new CustomerPurchaseResponse(
                        sale.getId(), sale.getSoldAt(), sale.getTotal(), sale.getStatus(), sale.getPaymentMethod()))
                .toList();

        List<Sale> completed = sales.stream().filter(sale -> sale.getStatus() == SaleStatus.COMPLETED).toList();
        BigDecimal totalSpent = completed.stream()
                .map(Sale::getTotal)
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        Instant lastPurchaseAt = completed.stream()
                .map(Sale::getSoldAt)
                .max(Instant::compareTo)
                .orElse(null);

        return new CustomerPurchaseHistoryResponse(
                customer.getId(), customer.getName(), completed.size(), totalSpent, lastPurchaseAt, purchases);
    }

    private Customer findTenantCustomer(UUID companyId, UUID id) {
        return customerRepository.findByIdAndCompanyId(id, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente não encontrado"));
    }

    private NormalizedCustomer normalize(CustomerRequest request) {
        String name = request.name().trim();
        String document = normalizeDocument(request.document());
        String phone = trimToNull(request.phone());
        String email = normalizeEmail(request.email());
        String addressLine = trimToNull(request.addressLine());
        String city = trimToNull(request.city());
        String state = normalizeState(request.state());
        String zipCode = normalizeZipCode(request.zipCode());
        return new NormalizedCustomer(name, document, phone, email, addressLine, city, state, zipCode);
    }

    private static String normalizeDocument(String raw) {
        String trimmed = trimToNull(raw);
        if (trimmed == null) {
            return null;
        }
        String digits = trimmed.replaceAll("\\D", "");
        if (!DocumentValidator.isValid(digits)) {
            throw new BadRequestException("CPF/CNPJ inválido");
        }
        return digits;
    }

    private static String normalizeEmail(String raw) {
        String trimmed = trimToNull(raw);
        return trimmed == null ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    private static String normalizeState(String raw) {
        String trimmed = trimToNull(raw);
        if (trimmed == null) {
            return null;
        }
        String upper = trimmed.toUpperCase(Locale.ROOT);
        if (!upper.matches("[A-Z]{2}")) {
            throw new BadRequestException("UF inválida");
        }
        return upper;
    }

    private static String normalizeZipCode(String raw) {
        String trimmed = trimToNull(raw);
        if (trimmed == null) {
            return null;
        }
        String digits = trimmed.replaceAll("\\D", "");
        if (digits.length() != 8) {
            throw new BadRequestException("CEP inválido");
        }
        return digits;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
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

    private record NormalizedCustomer(
            String name,
            String document,
            String phone,
            String email,
            String addressLine,
            String city,
            String state,
            String zipCode
    ) {
    }
}

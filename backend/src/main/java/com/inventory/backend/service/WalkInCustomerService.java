package com.inventory.backend.service;

import com.inventory.backend.model.Customer;
import com.inventory.backend.model.CustomerStatus;
import com.inventory.backend.model.CustomerType;
import com.inventory.backend.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * The single, explicitly defined walk-in customer for anonymous POS sales.
 *
 * <p>POS removes customer selection. A sale with no named customer is still a
 * real sale that must link to a customer where the domain model requires one,
 * so we attach exactly one {@code WALK_IN} customer per organization. We never
 * create a duplicate walk-in customer per transaction, and we never touch the
 * customer management module's own records.
 */
@Service
@RequiredArgsConstructor
public class WalkInCustomerService {

    public static final String WALK_IN_NUMBER = POSContextService.WALK_IN_CUSTOMER_NUMBER;
    public static final String WALK_IN_NAME = POSContextService.WALK_IN_CUSTOMER_NAME;

    private final CustomerRepository customerRepository;

    /** Returns (creating once if necessary) the organization's walk-in customer. */
    @Transactional
    public Customer getOrCreate(String tenantId) {
        String effectiveTenant = (tenantId == null || tenantId.isBlank()) ? "default" : tenantId;

        for (Customer c : customerRepository.findAll()) {
            if (WALK_IN_NUMBER.equals(c.getCustomerNumber())
                    && effectiveTenant.equals(c.getTenantId())) {
                return c;
            }
        }

        Customer walkIn = new Customer();
        walkIn.setCustomerNumber(WALK_IN_NUMBER);
        walkIn.setName(WALK_IN_NAME);
        walkIn.setCustomerType(CustomerType.WALK_IN);
        walkIn.setStatus(CustomerStatus.ACTIVE);
        walkIn.setCreditLimit(BigDecimal.ZERO);
        walkIn.setOutstandingBalance(BigDecimal.ZERO);
        walkIn.setTenantId(effectiveTenant);
        return customerRepository.save(walkIn);
    }
}

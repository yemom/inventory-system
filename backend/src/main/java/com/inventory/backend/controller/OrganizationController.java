package com.inventory.backend.controller;

import com.inventory.backend.dto.BranchCreateRequest;
import com.inventory.backend.dto.OrganizationProvisionRequest;
import com.inventory.backend.dto.SetDefaultSellingWarehouseRequest;
import com.inventory.backend.dto.StrictMakerCheckerRequest;
import com.inventory.backend.service.OrganizationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/organizations")
@RequiredArgsConstructor
public class OrganizationController {
    private final OrganizationService organizationService;

    /** Creates a tenant and its first administrator; this is restricted to super admins. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public Map<String, Object> provision(@Valid @RequestBody OrganizationProvisionRequest request) {
        return organizationService.provision(request);
    }

    @GetMapping("/current")
    @PreAuthorize("hasAuthority('SETTINGS_VIEW')")
    public Map<String, Object> currentOrganization() {
        return organizationService.currentOrganization();
    }

    @GetMapping("/branches")
    @PreAuthorize("hasAuthority('SETTINGS_VIEW')")
    public List<Map<String, Object>> branches() {
        return organizationService.branches();
    }

    @PostMapping("/branches")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('SYSTEM_SETTINGS_MANAGE')")
    public Map<String, Object> createBranch(@Valid @RequestBody BranchCreateRequest request) {
        return organizationService.createBranch(request);
    }

    @PutMapping("/branches/{branchId}/default-selling-warehouse")
    @PreAuthorize("hasAuthority('SYSTEM_SETTINGS_MANAGE')")
    public Map<String, Object> setDefaultSellingWarehouse(
            @PathVariable String branchId,
            @Valid @RequestBody SetDefaultSellingWarehouseRequest body) {
        return organizationService.setDefaultSellingWarehouse(branchId, body.getWarehouseId());
    }

    @GetMapping("/branches/{branchId}/eligible-warehouses")
    @PreAuthorize("hasAnyAuthority('SETTINGS_VIEW', 'SYSTEM_SETTINGS_MANAGE')")
    public List<Map<String, Object>> eligibleWarehouses(@PathVariable String branchId) {
        return organizationService.eligibleSellingWarehouses(branchId);
    }

    @PutMapping("/current/maker-checker")
    @PreAuthorize("hasAuthority('SYSTEM_SETTINGS_MANAGE')")
    public Map<String, Object> setStrictMakerChecker(@Valid @RequestBody StrictMakerCheckerRequest body) {
        return organizationService.updateStrictMakerChecker(Boolean.TRUE.equals(body.getStrictMakerChecker()));
    }
}

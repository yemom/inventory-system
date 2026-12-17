package com.inventory.backend.controller;

import com.inventory.backend.dto.ApiResponse;
import com.inventory.backend.dto.ManufacturingDTO;
import com.inventory.backend.service.ManufacturingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/manufacturing")
@RequiredArgsConstructor
public class ManufacturingController {
    private final ManufacturingService manufacturingService;

    @GetMapping("/boms")
    @PreAuthorize("hasAuthority('INVENTORY_READ')")
    public ResponseEntity<ApiResponse<List<ManufacturingDTO.Bom>>> boms() {
        return ResponseEntity.ok(ApiResponse.ok("Bills of material retrieved", manufacturingService.boms()));
    }

    @PostMapping("/boms")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    public ResponseEntity<ApiResponse<ManufacturingDTO.Bom>> createBom(
            @Valid @RequestBody ManufacturingDTO.BomRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Bill of material created", manufacturingService.createBom(request)));
    }

    @GetMapping("/orders")
    @PreAuthorize("hasAuthority('INVENTORY_READ')")
    public ResponseEntity<ApiResponse<List<ManufacturingDTO.ProductionOrder>>> orders() {
        return ResponseEntity.ok(ApiResponse.ok("Production orders retrieved", manufacturingService.orders()));
    }

    @PostMapping("/orders")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    public ResponseEntity<ApiResponse<ManufacturingDTO.ProductionOrder>> createOrder(
            @Valid @RequestBody ManufacturingDTO.ProductionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Production order created", manufacturingService.createOrder(request)));
    }

    @PostMapping("/orders/{id}/start")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    public ResponseEntity<ApiResponse<ManufacturingDTO.ProductionOrder>> startOrder(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Production order started", manufacturingService.startOrder(id)));
    }

    @PostMapping("/orders/{id}/complete")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    public ResponseEntity<ApiResponse<ManufacturingDTO.ProductionOrder>> completeOrder(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Production order completed", manufacturingService.completeOrder(id)));
    }

    @PostMapping("/orders/{id}/cancel")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    public ResponseEntity<ApiResponse<ManufacturingDTO.ProductionOrder>> cancelOrder(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Production order cancelled", manufacturingService.cancelOrder(id)));
    }
}

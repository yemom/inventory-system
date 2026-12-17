package com.inventory.backend.service;

import com.inventory.backend.chapa.ChapaProperties;
import com.inventory.backend.exception.BusinessRuleViolationException;
import com.inventory.backend.model.Branch;
import com.inventory.backend.model.Product;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.SaleOrderItem;
import com.inventory.backend.model.StockMovement;
import com.inventory.backend.model.StockReservation;
import com.inventory.backend.model.User;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.model.WarehouseStock;
import com.inventory.backend.repository.ProductRepository;
import com.inventory.backend.repository.StockMovementRepository;
import com.inventory.backend.repository.StockReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class StockReservationServiceTest {

    private StockReservationRepository stockReservationRepository;
    private ProductRepository productRepository;
    private WarehouseStockService warehouseStockService;
    private StockLedgerService stockLedgerService;
    private StockMovementRepository stockMovementRepository;
    private AuditLogService auditLogService;
    private ChapaProperties chapaProperties;
    private StockReservationService service;

    private Branch branch;
    private Warehouse warehouse;
    private Product product;
    private User actor;

    @BeforeEach
    void setUp() {
        stockReservationRepository = Mockito.mock(StockReservationRepository.class);
        productRepository = Mockito.mock(ProductRepository.class);
        warehouseStockService = Mockito.mock(WarehouseStockService.class);
        stockLedgerService = Mockito.mock(StockLedgerService.class);
        stockMovementRepository = Mockito.mock(StockMovementRepository.class);
        auditLogService = Mockito.mock(AuditLogService.class);
        chapaProperties = new ChapaProperties();
        chapaProperties.setStockReservationMinutes(15);

        service = new StockReservationService(
                stockReservationRepository,
                productRepository,
                warehouseStockService,
                stockLedgerService,
                stockMovementRepository,
                auditLogService,
                chapaProperties);

        branch = new Branch();
        branch.setId("default-main");
        branch.setTenantId("default");
        branch.setName("Main Branch");

        warehouse = Warehouse.builder().id(1L).name("Main Warehouse").active(true).isDeleted(false).build();
        warehouse.setTenantId("default");
        warehouse.setBranch(branch);

        product = new Product();
        product.setId(10L);
        product.setSku("SKU-10");
        product.setName("Widget A");
        product.setActive(true);
        product.setPurchasePrice(new BigDecimal("50.00"));
        product.setSellingPrice(new BigDecimal("100.00"));
        product.setTenantId("default");

        actor = new User();
        actor.setId(5L);
        actor.setUsername("cashier1");
        actor.setTenantId("default");
    }

    private SaleOrder sampleOrder(int qty) {
        SaleOrder order = SaleOrder.builder()
                .id(100L)
                .orderNumber("SO-000100")
                .warehouse(warehouse)
                .branch(branch)
                .status("PENDING")
                .paymentStatus("UNPAID")
                .paymentMethod("CHAPA")
                .build();
        order.setTenantId("default");
        SaleOrderItem item = new SaleOrderItem();
        item.setId(1001L);
        item.setSaleOrder(order);
        item.setProduct(product);
        item.setQuantity(qty);
        item.setUnitCost(new BigDecimal("50.00"));
        item.setUnitPrice(new BigDecimal("100.00"));
        order.setItems(List.of(item));
        return order;
    }

    @Test
    void reserveForSale_createsActiveReservationsWithConfiguredExpiry_withoutPhysicalDeduction() {
        SaleOrder order = sampleOrder(3);
        WarehouseStock stock = WarehouseStock.builder().product(product).warehouse(warehouse).quantity(10).build();
        when(stockReservationRepository.findBySaleOrderIdAndStatusForUpdate(100L, StockReservation.STATUS_ACTIVE))
                .thenReturn(List.of());
        when(productRepository.findByIdWithLock(10L)).thenReturn(Optional.of(product));
        when(warehouseStockService.lockStock(10L, 1L)).thenReturn(stock);
        when(stockReservationRepository.sumActiveQuantity(10L, 1L)).thenReturn(0);
        when(stockReservationRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<StockReservation> result = service.reserveForSale(order, warehouse, branch, actor);

        assertEquals(1, result.size());
        StockReservation sr = result.get(0);
        assertEquals(StockReservation.STATUS_ACTIVE, sr.getStatus());
        assertEquals(3, sr.getQuantity());
        assertNotNull(sr.getExpiresAt());
        assertTrue(sr.getExpiresAt().isAfter(LocalDateTime.now().plusMinutes(14)));
        assertTrue(sr.getExpiresAt().isBefore(LocalDateTime.now().plusMinutes(16)));
        verifyNoInteractions(stockLedgerService);
    }

    @Test
    void reserveForSale_rejectsInsufficientAvailableStock_whenExistingReservationsLockUnits() {
        SaleOrder order = sampleOrder(4);
        // Physical is 10, but 7 are already reserved -> only 3 available
        WarehouseStock stock = WarehouseStock.builder().product(product).warehouse(warehouse).quantity(10).build();
        when(stockReservationRepository.findBySaleOrderIdAndStatusForUpdate(100L, StockReservation.STATUS_ACTIVE))
                .thenReturn(List.of());
        when(productRepository.findByIdWithLock(10L)).thenReturn(Optional.of(product));
        when(warehouseStockService.lockStock(10L, 1L)).thenReturn(stock);
        when(stockReservationRepository.sumActiveQuantity(10L, 1L)).thenReturn(7);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.reserveForSale(order, warehouse, branch, actor));
        assertTrue(ex.getMessage().contains("Insufficient available stock"));
        verify(stockReservationRepository, never()).saveAll(anyList());
    }

    @Test
    void reserveForSale_preventsDuplicateActiveReservations() {
        SaleOrder order = sampleOrder(3);
        StockReservation existing = StockReservation.builder().id(9L).quantity(3).status(StockReservation.STATUS_ACTIVE).build();
        when(stockReservationRepository.findBySaleOrderIdAndStatusForUpdate(100L, StockReservation.STATUS_ACTIVE))
                .thenReturn(List.of(existing));

        List<StockReservation> result = service.reserveForSale(order, warehouse, branch, actor);
        assertEquals(1, result.size());
        assertEquals(9L, result.get(0).getId());
        verify(stockReservationRepository, never()).saveAll(anyList());
    }

    @Test
    void reserveForSale_rejectsInactiveWarehouseOrWrongTenantOrInactiveProduct() {
        SaleOrder order = sampleOrder(1);
        warehouse.setActive(false);
        assertThrows(BusinessRuleViolationException.class,
                () -> service.reserveForSale(order, warehouse, branch, actor));

        warehouse.setActive(true);
        warehouse.setTenantId("other-tenant");
        assertThrows(AccessDeniedException.class,
                () -> service.reserveForSale(order, warehouse, branch, actor));

        warehouse.setTenantId("default");
        product.setActive(false);
        when(stockReservationRepository.findBySaleOrderIdAndStatusForUpdate(100L, StockReservation.STATUS_ACTIVE))
                .thenReturn(List.of());
        when(productRepository.findByIdWithLock(10L)).thenReturn(Optional.of(product));
        assertThrows(IllegalArgumentException.class,
                () -> service.reserveForSale(order, warehouse, branch, actor));
    }

    @Test
    void reserveForSale_rejectsZeroOrNegativeQuantity() {
        SaleOrder order = sampleOrder(0);
        when(stockReservationRepository.findBySaleOrderIdAndStatusForUpdate(100L, StockReservation.STATUS_ACTIVE))
                .thenReturn(List.of());
        assertThrows(IllegalArgumentException.class,
                () -> service.reserveForSale(order, warehouse, branch, actor));
    }

    @Test
    void consumeReservationsForSale_marksConsumedAndPostsMovementOnce() {
        SaleOrder order = sampleOrder(3);
        StockReservation active = StockReservation.builder()
                .id(1L).saleOrder(order).saleOrderItem(order.getItems().get(0))
                .product(product).warehouse(warehouse).quantity(3).status(StockReservation.STATUS_ACTIVE).build();
        WarehouseStock stock = WarehouseStock.builder().product(product).warehouse(warehouse).quantity(10).build();

        when(stockReservationRepository.findBySaleOrderIdForUpdate(100L)).thenReturn(List.of(active));
        when(productRepository.findByIdWithLock(10L)).thenReturn(Optional.of(product));
        when(warehouseStockService.lockStock(10L, 1L)).thenReturn(stock);
        when(stockMovementRepository.countByMovementGroup("SALE-100")).thenReturn(0L);

        var outcome = service.consumeReservationsForSale(order, actor, "webhook");

        assertEquals(StockReservationService.ConsumptionOutcome.CONSUMED, outcome);
        assertEquals(StockReservation.STATUS_CONSUMED, active.getStatus());
        assertNotNull(active.getConsumedAt());
        verify(stockLedgerService, times(1)).post(
                eq(StockMovement.TYPE_SALE), eq(10L), eq(1L), eq(-3),
                eq("SO-000100"), anyString(), anyString(), any(), eq("SALE-100"),
                eq(StockMovement.Status.APPROVED), eq(actor));

        // Second call when already consumed -> idempotent no-op
        var second = service.consumeReservationsForSale(order, actor, "webhook");
        assertEquals(StockReservationService.ConsumptionOutcome.ALREADY_CONSUMED, second);
        verifyNoMoreInteractions(stockLedgerService);
    }

    @Test
    void consumeReservationsForSale_afterExpiry_reReservesWhenStockAvailable_orReportsUnavailable() {
        SaleOrder order = sampleOrder(3);
        StockReservation expired = StockReservation.builder()
                .id(1L).saleOrder(order).saleOrderItem(order.getItems().get(0))
                .product(product).warehouse(warehouse).quantity(3).status(StockReservation.STATUS_EXPIRED).build();
        WarehouseStock stockLow = WarehouseStock.builder().product(product).warehouse(warehouse).quantity(2).build();

        when(stockReservationRepository.findBySaleOrderIdForUpdate(100L)).thenReturn(List.of(expired));
        when(productRepository.findByIdWithLock(10L)).thenReturn(Optional.of(product));
        when(warehouseStockService.lockStock(10L, 1L)).thenReturn(stockLow);
        when(stockReservationRepository.sumActiveQuantity(10L, 1L)).thenReturn(0);

        var unavailable = service.consumeReservationsForSale(order, actor, "webhook");
        assertEquals(StockReservationService.ConsumptionOutcome.STOCK_UNAVAILABLE, unavailable);
        verifyNoInteractions(stockLedgerService);

        // Now stock is available -> re-reserves and consumes
        WarehouseStock stockOk = WarehouseStock.builder().product(product).warehouse(warehouse).quantity(5).build();
        when(warehouseStockService.lockStock(10L, 1L)).thenReturn(stockOk);
        when(stockMovementRepository.countByMovementGroup("SALE-100")).thenReturn(0L);

        var recovered = service.consumeReservationsForSale(order, actor, "webhook");
        assertEquals(StockReservationService.ConsumptionOutcome.RE_RESERVED_AND_CONSUMED, recovered);
        verify(stockLedgerService, times(1)).post(
                eq(StockMovement.TYPE_SALE), eq(10L), eq(1L), eq(-3),
                eq("SO-000100"), anyString(), anyString(), any(), eq("SALE-100"),
                eq(StockMovement.Status.APPROVED), eq(actor));
    }

    @Test
    void releaseReservationsForSale_isIdempotentAndNeverReleasesConsumed() {
        when(stockReservationRepository.findBySaleOrderIdAndStatusForUpdate(100L, StockReservation.STATUS_ACTIVE))
                .thenReturn(List.of());
        assertEquals(0, service.releaseReservationsForSale(
                100L, StockReservation.STATUS_RELEASED, "PAYMENT_FAILED", "WEBHOOK", actor));

        StockReservation active = StockReservation.builder()
                .id(2L).product(product).warehouse(warehouse).quantity(3).status(StockReservation.STATUS_ACTIVE).build();
        when(stockReservationRepository.findBySaleOrderIdAndStatusForUpdate(100L, StockReservation.STATUS_ACTIVE))
                .thenReturn(List.of(active));

        int count = service.releaseReservationsForSale(
                100L, StockReservation.STATUS_EXPIRED, "RESERVATION_EXPIRED", "SCHEDULER", null);
        assertEquals(1, count);
        assertEquals(StockReservation.STATUS_EXPIRED, active.getStatus());
        assertNotNull(active.getReleasedAt());
        assertEquals("RESERVATION_EXPIRED", active.getReleaseReason());
        assertEquals("SCHEDULER", active.getReleaseSource());
    }
}

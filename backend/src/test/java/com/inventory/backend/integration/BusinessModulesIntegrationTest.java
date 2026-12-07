package com.inventory.backend.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.dto.CreateProductRequest;
import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.service.ProductService;
import com.inventory.backend.service.WarehouseStockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BusinessModulesIntegrationTest extends BaseIntegrationTest {
    @Autowired private ObjectMapper json;
    @Autowired private ProductService productService;
    @Autowired private ProductRepository productRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private HrAttendanceRepository attendanceRepository;
    @Autowired private HrLeaveRequestRepository leaveRepository;
    @Autowired private HrEmploymentContractRepository contractRepository;
    @Autowired private CrmLeadRepository leadRepository;
    @Autowired private CrmOpportunityRepository opportunityRepository;
    @Autowired private CrmQuotationRepository quotationRepository;
    @Autowired private CrmCommissionRepository commissionRepository;
    @Autowired private SaleOrderRepository saleOrderRepository;
    @Autowired private WarehouseStockService warehouseStockService;
    @Autowired private ManufacturingBomRepository bomRepository;
    @Autowired private ProductionOrderRepository productionOrderRepository;

    private String token;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() throws Exception {
        token = loginAsSuperAdmin();
        warehouse = warehouseRepository.findAll().stream().findFirst().orElseThrow();
    }

    @Test
    void hrAttendanceLeaveAndContractArePersisted() throws Exception {
        User employee = userRepository.findByUsername("superadmin").orElseThrow();
        LocalDate today = LocalDate.now();

        mockMvc.perform(post("/api/v1/hr/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "employeeUserId", employee.getId(),
                                "workDate", today.toString(),
                                "status", "PRESENT",
                                "checkIn", "09:00:00"))))
                .andExpect(status().isOk());

        MvcResult leaveResult = mockMvc.perform(post("/api/v1/hr/leave")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "employeeUserId", employee.getId(),
                                "leaveType", "ANNUAL",
                                "startDate", today.plusDays(1).toString(),
                                "endDate", today.plusDays(2).toString()))))
                .andExpect(status().isCreated())
                .andReturn();
        long leaveId = json.readTree(leaveResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/hr/leave/" + leaveId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/hr/contracts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "employeeUserId", employee.getId(),
                                "contractType", "PERMANENT",
                                "startDate", today.toString()))))
                .andExpect(status().isCreated());

        assertEquals(1, attendanceRepository.count());
        assertEquals("APPROVED", leaveRepository.findById(leaveId).orElseThrow().getStatus());
        assertEquals(1, contractRepository.count());
    }

    @Test
    void acceptedCrmQuoteCreatesAnUnpaidSaleAndEarnedCommission() throws Exception {
        Long productId = createProduct("CRM", 5);
        MvcResult leadResult = mockMvc.perform(post("/api/v1/crm/leads")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "contactName", "CRM Test Contact",
                                "companyName", "CRM Test Company",
                                "expectedValue", 500.00))))
                .andExpect(status().isCreated())
                .andReturn();
        long leadId = idFrom(leadResult);

        MvcResult opportunityResult = mockMvc.perform(post("/api/v1/crm/leads/" + leadId + "/convert")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "title", "CRM integration opportunity",
                                "amount", 500.00,
                                "commissionRate", 5.00))))
                .andExpect(status().isCreated())
                .andReturn();
        long opportunityId = idFrom(opportunityResult);

        MvcResult quoteResult = mockMvc.perform(post("/api/v1/crm/quotations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "opportunityId", opportunityId,
                                "validUntil", LocalDate.now().plusDays(10).toString(),
                                "items", java.util.List.of(Map.of(
                                        "productId", productId,
                                        "quantity", 1,
                                        "unitPrice", 100.00))))))
                .andExpect(status().isCreated())
                .andReturn();
        long quoteId = idFrom(quoteResult);
        String auth = "Bearer " + token;

        mockMvc.perform(patch("/api/v1/crm/quotations/" + quoteId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SENT\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/crm/quotations/" + quoteId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isOk());
        MvcResult converted = mockMvc.perform(post("/api/v1/crm/quotations/" + quoteId + "/convert")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode conversionData = json.readTree(converted.getResponse().getContentAsString()).path("data");
        long saleId = conversionData.path("saleOrderId").asLong();
        assertEquals("CONVERTED", quotationRepository.findById(quoteId).orElseThrow().getStatus());
        assertEquals("UNPAID", saleOrderRepository.findById(saleId).orElseThrow().getPaymentStatus());
        assertTrue(commissionRepository.existsBySaleOrder_Id(saleId));

        CrmCommission commission = commissionRepository.findAll().stream()
                .filter(row -> row.getSaleOrder().getId().equals(saleId)).findFirst().orElseThrow();
        mockMvc.perform(post("/api/v1/crm/commissions/" + commission.getId() + "/payout")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payoutReference\":\"MANUAL-CRM-PAYOUT-01\"}"))
                .andExpect(status().isOk());
        assertEquals("PAID", commissionRepository.findById(commission.getId()).orElseThrow().getStatus());
    }

    @Test
    void productionCompletionConsumesComponentsAndReceivesFinishedGoodsOnce() throws Exception {
        Long componentId = createProduct("COMP", 10);
        Long outputId = createProduct("OUTPUT", 0);
        String auth = "Bearer " + token;
        MvcResult bomResult = mockMvc.perform(post("/api/v1/manufacturing/boms")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "productId", outputId,
                                "name", "Test finished assembly",
                                "batchSize", 1,
                                "items", java.util.List.of(Map.of(
                                        "componentProductId", componentId,
                                        "quantity", 2))))))
                .andExpect(status().isCreated())
                .andReturn();
        long bomId = idFrom(bomResult);

        Map<String, Object> orderRequest = Map.of(
                "bomId", bomId,
                "warehouseId", warehouse.getId(),
                "quantity", 2,
                "idempotencyKey", "e2e-production-" + UUID.randomUUID());
        MvcResult orderResult = mockMvc.perform(post("/api/v1/manufacturing/orders")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(orderRequest)))
                .andExpect(status().isCreated())
                .andReturn();
        long orderId = idFrom(orderResult);
        MvcResult retry = mockMvc.perform(post("/api/v1/manufacturing/orders")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(orderRequest)))
                .andExpect(status().isCreated())
                .andReturn();
        assertEquals(orderId, idFrom(retry));

        mockMvc.perform(post("/api/v1/manufacturing/orders/" + orderId + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/manufacturing/orders/" + orderId + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk());

        assertEquals(6, warehouseStockService.quantityIn(componentId, warehouse.getId()));
        assertEquals(2, warehouseStockService.quantityIn(outputId, warehouse.getId()));
        assertEquals("COMPLETED", productionOrderRepository.findById(orderId).orElseThrow().getStatus());
        assertEquals(2, bomRepository.findById(bomId).orElseThrow().getItems().get(0).getQuantity());
    }

    private Long createProduct(String prefix, int openingStock) {
        CreateProductRequest request = new CreateProductRequest();
        request.setSku(prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        request.setName("Test " + prefix + " " + UUID.randomUUID().toString().substring(0, 6));
        request.setCategoryId(categoryRepository.findAll().get(0).getId());
        request.setSellingPrice(new BigDecimal("100.00"));
        request.setPurchasePrice(new BigDecimal("20.00"));
        request.setInitialQuantity(openingStock);
        return productService.createProduct(request).getId();
    }

    private long idFrom(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }
}

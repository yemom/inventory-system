package com.inventory.backend.integration;

import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.dto.CreateProductRequest;
import com.inventory.backend.dto.CreatePurchaseOrderItem;
import com.inventory.backend.dto.CreatePurchaseOrderRequest;
import com.inventory.backend.dto.CreateSaleOrderItem;
import com.inventory.backend.dto.CreateSaleOrderRequest;
import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.service.ProductService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class Phase2FinanceAndAccountingIntegrationTest extends BaseIntegrationTest {

    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private SupplierRepository supplierRepository;
    @Autowired private ProductService productService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Real-time GL postings across PO receipt, credit limit sale, payment, expense, shrinkage, and financial statements")
    void endToEndDoubleEntryAccountingAndStatements() throws Exception {
        String token = loginAsSuperAdmin();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Warehouse wh = warehouseRepository.findAll().stream()
                .filter(w -> w.isActive() && w.getBranch() != null && "default-main".equals(w.getBranch().getId()))
                .findFirst().orElseThrow();
        Long catId = categoryRepository.findAll().stream().findFirst().orElseThrow().getId();

        CreateProductRequest prodReq = new CreateProductRequest();
        prodReq.setSku("P2-" + suffix);
        prodReq.setName("Phase2 Widget " + suffix);
        prodReq.setCategoryId(catId);
        prodReq.setSellingPrice(new BigDecimal("100.00"));
        prodReq.setPurchasePrice(new BigDecimal("50.00"));
        prodReq.setInitialQuantity(0);
        Long prodId = productService.createProduct(prodReq).getId();

        Supplier supplier = supplierRepository.saveAndFlush(Supplier.builder()
                .supplierNumber("SUP-P2-" + suffix).companyName("Phase2 Supplier " + suffix).build());
        Customer customer = customerRepository.saveAndFlush(Customer.builder()
                .customerNumber("CUST-P2-" + suffix).name("Phase2 Customer " + suffix)
                .creditLimit(new BigDecimal("400.00")).build());

        // 1. PO + Receive: net 500 + VAT 75 = 575 AP
        CreatePurchaseOrderItem poItem = new CreatePurchaseOrderItem();
        poItem.setProductId(prodId);
        poItem.setQuantity(10);
        poItem.setUnitCost(new BigDecimal("50.00"));
        CreatePurchaseOrderRequest poReq = new CreatePurchaseOrderRequest();
        poReq.setSupplierId(supplier.getId());
        poReq.setSupplierName(supplier.getCompanyName());
        poReq.setWarehouseId(wh.getId());
        poReq.setTax(new BigDecimal("75.00"));
        poReq.setItems(List.of(poItem));

        long poId = objectMapper.readTree(mockMvc.perform(post("/api/v1/purchases")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(poReq)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/purchases/" + poId + "/receive")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        // Supplier partial payment: 300.00
        mockMvc.perform(post("/api/v1/payments/purchases/" + poId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", "300.00", "method", "BANK_TRANSFER"))))
                .andExpect(status().isOk());

        // 2. Credit sale within limit: 2 * 100 + 30 VAT = 230 (<= 400)
        CreateSaleOrderItem saleItem = new CreateSaleOrderItem();
        saleItem.setProductId(prodId);
        saleItem.setQuantity(2);
        saleItem.setUnitPrice(new BigDecimal("100.00"));
        CreateSaleOrderRequest saleReq = new CreateSaleOrderRequest();
        saleReq.setCustomerId(customer.getId());
        saleReq.setTax(new BigDecimal("30.00"));
        saleReq.setPaymentStatus("UNPAID");
        saleReq.setPaymentMethod("CREDIT");
        saleReq.setItems(List.of(saleItem));

        long saleId = objectMapper.readTree(mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(saleReq)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // Exceeding credit limit (230 + 230 = 460 > 400) -> refused!
        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(saleReq)))
                .andExpect(status().is4xxClientError());

        // Customer partial payment: 130.00
        mockMvc.perform(post("/api/v1/payments/sales/" + saleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", "130.00", "method", "CASH"))))
                .andExpect(status().isOk());

        var paymentPage = objectMapper.readTree(mockMvc.perform(get("/api/v1/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .param("page", "0").param("size", "100"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(paymentPage.path("content").isArray()).isTrue();
        assertThat(paymentPage.path("content").toString())
                .contains("Phase2 Supplier " + suffix)
                .contains("Phase2 Customer " + suffix);

        var purchasePage = objectMapper.readTree(mockMvc.perform(get("/api/v1/purchases")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .param("page", "0").param("size", "100"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(purchasePage.path("content").isArray()).isTrue();
        assertThat(purchasePage.path("content").toString()).contains("PO-");
        assertThat(purchasePage.path("content").get(0).path("amountPaid").decimalValue())
                .isEqualByComparingTo("300.00");

        // 3. Operating Expense (approved) -> 80.00
        long expId = objectMapper.readTree(mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", "80.00", "category", "UTILITIES", "description", "P2 Power"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("id").asLong();
        mockMvc.perform(post("/api/v1/expenses/" + expId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        // 4. Negative stock shrinkage adjustment (-1 unit @ 50.00 = 50.00)
        mockMvc.perform(post("/api/v1/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "productId", prodId, "warehouseId", wh.getId(),
                                "type", "DAMAGE", "quantity", -1,
                                "reason", "Damaged in warehouse"))))
                .andExpect(status().isOk());

        // 5. Idempotent sync produces 0 duplicates
        String syncBody = mockMvc.perform(post("/api/v1/accounting/sync")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(syncBody).path("data").asInt()).isEqualTo(0);

        // 6. Verify Trial Balance, P&L, Balance Sheet, Cash Flow, AR/AP Aging, Statements, Reconciliation
        var tb = objectMapper.readTree(mockMvc.perform(get("/api/v1/accounting/trial-balance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(tb.path("balanced").asBoolean()).isTrue();
        assertThat(new BigDecimal(tb.path("discrepancy").asText())).isEqualByComparingTo("0.00");

        var pnl = objectMapper.readTree(mockMvc.perform(get("/api/v1/accounting/profit-loss")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(new BigDecimal(pnl.path("salesRevenue").asText())).isEqualByComparingTo("200.00");
        assertThat(new BigDecimal(pnl.path("costOfGoodsSold").asText())).isEqualByComparingTo("100.00");

        var bs = objectMapper.readTree(mockMvc.perform(get("/api/v1/accounting/balance-sheet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(bs.path("balanced").asBoolean()).isTrue();
        assertThat(new BigDecimal(bs.path("discrepancy").asText())).isEqualByComparingTo("0.00");

        var cf = objectMapper.readTree(mockMvc.perform(get("/api/v1/accounting/cash-flow")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        // Cash in = 130 (cust), Cash out = 300 (sup) + 80 (exp) => -250.00
        assertThat(new BigDecimal(cf.path("operatingCashFlow").asText())).isEqualByComparingTo("-250.00");

        var arAging = objectMapper.readTree(mockMvc.perform(get("/api/v1/accounting/ar/aging")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(new BigDecimal(arAging.path("grandTotalOutstanding").asText())).isEqualByComparingTo("100.00");

        var apAging = objectMapper.readTree(mockMvc.perform(get("/api/v1/accounting/ap/aging")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(new BigDecimal(apAging.path("grandTotalOutstanding").asText())).isEqualByComparingTo("275.00");

        var stmt = objectMapper.readTree(mockMvc.perform(get("/api/v1/accounting/ar/statement/" + customer.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(new BigDecimal(stmt.path("closingBalance").asText())).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("Closed periods reject postings, reversals create opposite entries, bank transfers & reconciliations balance, credit notes reduce AR")
    void periodLockReversalBankingAndCreditNotes() throws Exception {
        String token = loginAsSuperAdmin();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String ym = YearMonth.now().toString();

        // 1. Opening balance entry + reversal test
        MvcResult obRes = mockMvc.perform(post("/api/v1/accounting/opening-balances")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "entryDate", LocalDate.now().toString(),
                                "description", "Initial capital",
                                "lines", List.of(
                                        Map.of("accountCode", "1020", "debit", 1000, "credit", 0),
                                        Map.of("accountCode", "3010", "debit", 0, "credit", 1000))))))
                .andExpect(status().isCreated()).andReturn();
        long obJeId = objectMapper.readTree(obRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Bank accounts & transfer + reconciliation
        long bank1 = objectMapper.readTree(mockMvc.perform(post("/api/v1/banking/accounts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "accountName", "CBE Main " + suffix,
                                "accountNumber", "CBE-" + suffix,
                                "bankName", "CBE",
                                "accountType", "BANK",
                                "openingBalance", 1000))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .path("data").path("id").asLong();

        long bank2 = objectMapper.readTree(mockMvc.perform(post("/api/v1/banking/accounts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "accountName", "Safe Cash " + suffix,
                                "accountNumber", "CASH-" + suffix,
                                "bankName", "Safe",
                                "accountType", "CASH",
                                "openingBalance", 100))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/banking/accounts/" + bank1 + "/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "transactionType", "TRANSFER", "amount", 250,
                                "counterpartyAccountId", bank2, "description", "Cash replenishment"))))
                .andExpect(status().isCreated());

        var reconRes = objectMapper.readTree(mockMvc.perform(post("/api/v1/banking/accounts/" + bank1 + "/reconcile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "statementDate", LocalDate.now().toString(),
                                "statementEndingBalance", 750,
                                "clearedTransactionIds", List.of()))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(reconRes.path("status").asText()).isEqualTo("RECONCILED");

        // Credit Note on Customer
        Customer cust = customerRepository.saveAndFlush(Customer.builder()
                .customerNumber("CN-C-" + suffix).name("CN Customer " + suffix)
                .outstandingBalance(new BigDecimal("200.00")).build());
        var cnRes = objectMapper.readTree(mockMvc.perform(post("/api/v1/accounting/credit-notes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "noteType", "CUSTOMER", "customerId", cust.getId(),
                                "amount", 50, "reason", "Price adjustment"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(cnRes.path("status").asText()).isEqualTo("ISSUED");
        assertThat(customerRepository.findById(cust.getId()).orElseThrow().getOutstandingBalance())
                .isEqualByComparingTo("150.00");

        // Reversal of Opening Entry
        var revRes = objectMapper.readTree(mockMvc.perform(post("/api/v1/accounting/journal-entries/" + obJeId + "/reverse")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Wrong opening balance"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(revRes.path("sourceType").asText()).isEqualTo("REVERSAL");

        // Close Period -> Posting into closed period rejected -> Reopen -> Posting allowed again
        mockMvc.perform(post("/api/v1/accounting/periods/" + ym + "/close")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/accounting/journal-entries")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "entryDate", LocalDate.now().toString(),
                                "description", "Should fail in closed period",
                                "lines", List.of(
                                        Map.of("accountCode", "6010", "debit", 10, "credit", 0),
                                        Map.of("accountCode", "1010", "debit", 0, "credit", 10))))))
                .andExpect(status().is4xxClientError());

        mockMvc.perform(post("/api/v1/accounting/periods/" + ym + "/reopen")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Audit adjustment"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/accounting/journal-entries")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "entryDate", LocalDate.now().toString(),
                                "description", "Allowed after reopen",
                                "lines", List.of(
                                        Map.of("accountCode", "6010", "debit", 10, "credit", 0),
                                        Map.of("accountCode", "1010", "debit", 0, "credit", 10))))))
                .andExpect(status().isCreated());
    }
}

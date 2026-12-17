package com.inventory.backend.service;

import com.inventory.backend.dto.CreateProductRequest;
import com.inventory.backend.dto.ProductDTO;
import com.inventory.backend.dto.UpdateProductRequest;
import com.inventory.backend.model.Category;
import com.inventory.backend.exception.BusinessRuleViolationException;
import com.inventory.backend.model.Product;
import com.inventory.backend.model.StockMovement;
import com.inventory.backend.model.User;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.CategoryRepository;
import com.inventory.backend.repository.ProductRepository;
import com.inventory.backend.repository.StockMovementRepository;
import com.inventory.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final StockMovementRepository stockMovementRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final WarehouseStockService warehouseStockService;

    @Transactional(readOnly = true)
    public Page<ProductDTO> listProducts(String search, Pageable pageable) {
        return listProducts(search, null, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<ProductDTO> listProducts(String search, Long warehouseId, Pageable pageable) {
        return listProducts(search, warehouseId, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<ProductDTO> listProducts(String search, Long warehouseId, Long categoryId,
                                         Boolean active, Pageable pageable) {
        String trimmedSearch = (search != null && !search.trim().isEmpty()) ? search.trim() : null;
        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (trimmedSearch != null) {
                String pattern = "%" + trimmedSearch.toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("sku")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("barcode"), "")), pattern)
                ));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Product> page = productRepository.findAll(spec, pageable);
        if (warehouseId == null) {
            Map<Long, Integer> reservedAll = warehouseStockService.reservedStockMapAllWarehouses();
            return page.map(p -> toDTO(p, reservedAll.getOrDefault(p.getId(), 0)));
        }
        Map<Long, Integer> physicalMap = warehouseStockService.physicalStockMapForWarehouse(warehouseId);
        Map<Long, Integer> reservedMap = warehouseStockService.reservedStockMapForWarehouse(warehouseId);
        return page.map(p -> {
            int physical = physicalMap.getOrDefault(p.getId(), 0);
            int reserved = reservedMap.getOrDefault(p.getId(), 0);
            int available = Math.max(0, physical - reserved);
            return toDTO(p, warehouseId, available, physical, reserved, available);
        });
    }

    @Transactional(readOnly = true)
    public ProductDTO getProduct(Long id) {
        return getProduct(id, null);
    }

    @Transactional(readOnly = true)
    public ProductDTO getProduct(Long id, Long warehouseId) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Product not found"));
        if (warehouseId == null) {
            return toDTO(product);
        }
        int physical = warehouseStockService.physicalQuantityIn(product.getId(), warehouseId);
        int reserved = warehouseStockService.reservedQuantityIn(product.getId(), warehouseId);
        int available = Math.max(0, physical - reserved);
        return toDTO(product, warehouseId, available, physical, reserved, available);
    }

    @Transactional(readOnly = true)
    public ProductDTO lookupByBarcode(String code, Long warehouseId) {
        String trimmed = code == null ? "" : code.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Barcode is required");
        }
        Product product = productRepository.findFirstByBarcodeIgnoreCaseAndActiveTrue(trimmed)
                .or(() -> productRepository.findFirstBySkuIgnoreCaseAndActiveTrue(trimmed))
                .orElseThrow(() -> new jakarta.persistence.EntityNotFoundException(
                        "No active product found for barcode or SKU: " + trimmed));
        if (warehouseId == null) {
            return toDTO(product);
        }
        int physical = warehouseStockService.physicalQuantityIn(product.getId(), warehouseId);
        int reserved = warehouseStockService.reservedQuantityIn(product.getId(), warehouseId);
        int available = Math.max(0, physical - reserved);
        return toDTO(product, warehouseId, available, physical, reserved, available);
    }

    /**
     * Creates a product and, when an opening quantity was supplied, records that
     * stock as a real movement.
     *
     * <p>The opening quantity has to do three things to be correct:
     * <ol>
     *   <li>become {@code Product.quantity}, so the product reads 50 on hand
     *       instead of 0 and is not flagged out of stock;</li>
     *   <li>appear in stock history — an opening balance that exists only as a
     *       number on the product row cannot be reconciled against movements,
     *       and an unexplained gap in the ledger is exactly what a stock count
     *       is meant to find;</li>
     *   <li>be attributable, so the ledger says who opened the product and when.</li>
     * </ol>
     *
     * <p>All three happen in this one transaction, so a failure cannot leave a
     * product with stock that no movement accounts for, or a movement for a
     * product that was never saved.
     *
     * <p>A negative opening quantity is rejected rather than clamped: a request
     * for -5 is a mistake, and silently turning it into 0 would hide it. An
     * opening balance of 0 records no movement, since there is nothing to record.
     */
    public ProductDTO createProduct(CreateProductRequest request) {
        if (productRepository.existsBySku(request.getSku())) {
            throw new IllegalArgumentException("Product with this SKU already exists");
        }

        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new IllegalArgumentException("Category not found"));

        Integer openingQuantity = request.getInitialQuantity();
        if (openingQuantity != null && openingQuantity < 0) {
            throw new IllegalArgumentException("Opening quantity cannot be negative.");
        }

        Product product = new Product();
        product.setSku(request.getSku());
        product.setBarcode(request.getBarcode());
        product.setName(request.getName());
        product.setUnit(request.getUnit());
        product.setDescription(request.getDescription());
        product.setCategory(category);
        product.setPurchasePrice(request.getPurchasePrice());
        product.setSellingPrice(request.getSellingPrice());
        product.setMinSellingPrice(request.getMinSellingPrice());
        product.setMinStockLevel(request.getMinStockLevel());
        product.setMaxStockLevel(request.getMaxStockLevel());
        product.setReorderLevel(request.getReorderLevel());
        product.setBatchTracked(request.isBatchTracked());
        product.setExpiryTracked(request.isExpiryTracked());
        product.setActive(true);
        // Opening stock is the quantity on hand from the moment the product exists.
        // The warehouse split below republishes this figure from the per-warehouse
        // rows, so it is set here only as the starting value for the case where no
        // warehouse can be attributed yet.
        product.setQuantity(openingQuantity != null ? openingQuantity : 0);

        Product saved = productRepository.save(product);

        if (openingQuantity != null && openingQuantity > 0) {
            User actor = currentUser();
            recordOpeningStock(saved, openingQuantity, request.getPurchasePrice(), actor,
                    request.getWarehouseId());
        }

        return toDTO(saved);
    }

    /**
     * Records opening stock as a ledger movement attributed to a warehouse.
     *
     * <p>Routing through {@link WarehouseStockService} rather than writing the
     * quantity directly is what keeps {@code products.quantity} and the
     * per-warehouse rows in agreement from the very first movement. A product
     * whose stock exists only as a number would be invisible to every
     * per-warehouse report and to the valuation.
     *
     * <p>Where no single warehouse can be chosen, the movement is still recorded
     * — an opening balance has to exist in the ledger even before locations are
     * configured — but it carries no warehouse, and the note says so rather than
     * pretending the stock has a home it does not.
     */
    private void recordOpeningStock(Product product, int quantity, BigDecimal unitCost, User actor,
                                     Long requestedWarehouseId) {
        Warehouse warehouse = null;
        try {
            warehouse = warehouseStockService.resolveDefaultWarehouse(requestedWarehouseId);
        } catch (BusinessRuleViolationException | IllegalStateException undecided) {
            // Several warehouses exist and none was named. Recorded unassigned
            // rather than guessed at — putting the stock in the wrong place is
            // worse than leaving it unattributed and visible as such.
            //
            // Both exception types are caught deliberately: resolveDefaultWarehouse
            // signals "ambiguous" with BusinessRuleViolationException, while
            // "no warehouse exists at all" is still an IllegalStateException.
            // Catching only one of them lets an unresolvable location abort the
            // whole product creation, which is how adding a second warehouse
            // silently stopped new products from being creatable.
        }

        if (warehouse != null) {
            warehouseStockService.applyMovement(product.getId(), warehouse.getId(), quantity,
                    unitCost, "Opening stock", actor);
            stockMovementRepository.save(StockMovement.builder()
                    .product(product)
                    .warehouse(warehouse)
                    .type(StockMovement.TYPE_OPENING)
                    .quantity(quantity)
                    .reference(product.getSku())
                    .reason("Opening stock at product creation")
                    .unitCost(unitCost)
                    .notes("Opening stock recorded when the product was created at "
                            + warehouse.getName())
                    .createdBy(actor)
                    .status(StockMovement.Status.APPROVED)
                    .approvedAt(java.time.LocalDateTime.now())
                    .approvedBy(actor)
                    .build());
        } else {
            stockMovementRepository.save(StockMovement.builder()
                    .product(product)
                    .type(StockMovement.TYPE_OPENING)
                    .quantity(quantity)
                    .reference(product.getSku())
                    .reason("Opening stock at product creation")
                    .unitCost(unitCost)
                    .notes("Opening stock recorded when the product was created. "
                            + "No warehouse was chosen, so this quantity is not yet "
                            + "attributed to a location.")
                    .createdBy(actor)
                    .status(StockMovement.Status.APPROVED)
                    .approvedAt(java.time.LocalDateTime.now())
                    .approvedBy(actor)
                    .build());
        }

        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "PRODUCT_OPENING_STOCK", "PRODUCT", String.valueOf(product.getId()),
                "Created " + product.getSku() + " with opening stock of " + quantity
                        + " " + (product.getUnit() == null ? "units" : product.getUnit())
                        + (warehouse == null ? " (warehouse not yet attributed)" : ""));
    }

    private boolean changesPricing(Product product, UpdateProductRequest request) {
        return isDifferent(request.getSellingPrice(), product.getSellingPrice())
                || isDifferent(request.getPurchasePrice(), product.getPurchasePrice())
                || isDifferent(request.getMinSellingPrice(), product.getMinSellingPrice());
    }

    private boolean isDifferent(java.math.BigDecimal requested, java.math.BigDecimal current) {
        return requested != null && (current == null || requested.compareTo(current) != 0);
    }

    private void requireAuthority(String authority, String message) {
        var authentication = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        boolean granted = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> authority.equals(a.getAuthority()));
        if (!granted) {
            throw new org.springframework.security.access.AccessDeniedException(message);
        }
    }

    private User currentUser() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            return null;
        }
        String principal = authentication.getName();
        return userRepository.findByEmail(principal)
                .or(() -> userRepository.findByUsername(principal))
                .orElse(null);
    }

    /**
     * Updates a product.
     *
     * <p>Pricing is separated from the rest of the edit on purpose. Only roles
     * holding {@code PRICE_CHANGE_APPROVE} (Manager, Super Admin) may change a
     * price; editing a name or reorder level does not require it. The check is in
     * the service rather than only on the endpoint so that adding a second route
     * to update a product cannot quietly reopen the ability to re-price as a
     * side effect.
     */
    public ProductDTO updateProduct(Long id, UpdateProductRequest request) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Product not found"));

        if (changesPricing(product, request)) {
            requireAuthority("PRICE_CHANGE_APPROVE",
                    "You do not have permission to change prices.");
            User actor = currentUser();
            BigDecimal previousSelling = product.getSellingPrice();
            auditLogService.log(actor == null ? null : actor.getId(),
                    actor == null ? "system" : actor.getUsername(),
                    "PRODUCT_PRICE_CHANGED", "PRODUCT", String.valueOf(id),
                    "Selling price " + previousSelling + " -> " + request.getSellingPrice());
        }

        if (request.getSku() != null) {
            if (!product.getSku().equals(request.getSku()) && productRepository.existsBySku(request.getSku())) {
                throw new IllegalArgumentException("Product with this SKU already exists");
            }
            product.setSku(request.getSku());
        }
        if (request.getBarcode() != null) product.setBarcode(request.getBarcode());
        if (request.getName() != null) product.setName(request.getName());
        if (request.getUnit() != null) product.setUnit(request.getUnit());
        if (request.getDescription() != null) product.setDescription(request.getDescription());
        if (request.getCategoryId() != null) {
            Category category = categoryRepository.findById(request.getCategoryId())
                    .orElseThrow(() -> new IllegalArgumentException("Category not found"));
            product.setCategory(category);
        }
        if (request.getPurchasePrice() != null) product.setPurchasePrice(request.getPurchasePrice());
        if (request.getSellingPrice() != null) product.setSellingPrice(request.getSellingPrice());
        if (request.getMinSellingPrice() != null) product.setMinSellingPrice(request.getMinSellingPrice());
        if (request.getMinStockLevel() != null) product.setMinStockLevel(request.getMinStockLevel());
        if (request.getMaxStockLevel() != null) product.setMaxStockLevel(request.getMaxStockLevel());
        if (request.getReorderLevel() != null) product.setReorderLevel(request.getReorderLevel());
        if (request.getBatchTracked() != null) product.setBatchTracked(request.getBatchTracked());
        if (request.getExpiryTracked() != null) product.setExpiryTracked(request.getExpiryTracked());
        if (request.getActive() != null) product.setActive(request.getActive());

        return toDTO(productRepository.save(product));
    }

    public void deleteProduct(Long id) {
        // Soft delete — preserve inventory history
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Product not found"));
        product.setActive(false);
        productRepository.save(product);
    }

    public ProductDTO toDTO(Product product) {
        int reserved = product.getId() != null ? warehouseStockService.totalReservedForProduct(product.getId()) : 0;
        return toDTO(product, reserved);
    }

    private ProductDTO toDTO(Product product, int reserved) {
        int physical = product.getQuantity() != null ? product.getQuantity() : 0;
        int available = Math.max(0, physical - reserved);
        return toDTO(product, null, physical, physical, reserved, available);
    }

    private ProductDTO toDTO(Product product, Long warehouseId, int displayQuantity,
                             int physicalQuantity, int reservedQuantity, int availableQuantity) {
        ProductDTO dto = new ProductDTO();
        dto.setId(product.getId());
        dto.setSku(product.getSku());
        dto.setBarcode(product.getBarcode());
        dto.setName(product.getName());
        dto.setUnit(product.getUnit());
        dto.setDescription(product.getDescription());
        if (product.getCategory() != null) {
            dto.setCategoryId(product.getCategory().getId());
            dto.setCategoryName(product.getCategory().getName());
        }
        dto.setPurchasePrice(product.getPurchasePrice());
        dto.setSellingPrice(product.getSellingPrice());
        dto.setMinSellingPrice(product.getMinSellingPrice());
        dto.setMinStockLevel(product.getMinStockLevel());
        dto.setMaxStockLevel(product.getMaxStockLevel());
        dto.setReorderLevel(product.getReorderLevel());
        dto.setQuantity(displayQuantity);
        dto.setPhysicalQuantity(physicalQuantity);
        dto.setReservedQuantity(reservedQuantity);
        dto.setAvailableQuantity(availableQuantity);
        dto.setWarehouseId(warehouseId);
        dto.setSellable(isSellable(product, availableQuantity));
        dto.setBatchTracked(product.isBatchTracked());
        dto.setExpiryTracked(product.isExpiryTracked());
        dto.setActive(product.isActive());
        dto.setCreatedAt(product.getCreatedAt());
        dto.setUpdatedAt(product.getUpdatedAt());
        return dto;
    }

    private static boolean isSellable(Product product, int quantity) {
        return product.isActive()
                && product.getSellingPrice() != null
                && product.getSellingPrice().signum() > 0
                && quantity > 0;
    }
}

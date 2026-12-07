package com.inventory.backend.service;

import com.inventory.backend.dto.WarehouseDTO;
import com.inventory.backend.dto.CreateWarehouseRequest;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.BranchRepository;
import com.inventory.backend.repository.WarehouseRepository;
import com.inventory.backend.tenant.BranchContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class WarehouseService {
    private final WarehouseRepository warehouseRepository;
    private final BranchRepository branchRepository;

    public List<WarehouseDTO> listWarehouses() {
        return listWarehouses(false);
    }

    @Transactional(readOnly = true)
    public List<WarehouseDTO> listWarehouses(boolean allBranches) {
        String branchId = allBranches ? null : BranchContext.getCurrentBranchId();
        List<Warehouse> warehouses = branchId == null
                ? warehouseRepository.findAllByIsDeletedFalseOrderByIdAsc()
                : warehouseRepository.findAllByBranch_IdAndIsDeletedFalseOrderByIdAsc(branchId);
        return warehouses.stream().map(this::toDTO).collect(Collectors.toList());
    }

    public WarehouseDTO getWarehouse(Long id) {
        return findWarehouse(id).map(this::toDTO)
                .orElseThrow(() -> new IllegalArgumentException("Warehouse not found"));
    }

    public WarehouseDTO createWarehouse(CreateWarehouseRequest request) {
        if (warehouseRepository.existsByName(request.getName())) {
            throw new IllegalArgumentException("Warehouse with this name already exists");
        }
        Warehouse w = new Warehouse();
        w.setName(request.getName());
        w.setLocation(request.getLocation());
        w.setManagerName(request.getManagerName());
        w.setContactPhone(request.getContactPhone());
        String branchId = BranchContext.getCurrentBranchId();
        if (branchId != null) w.setBranch(branchRepository.findById(branchId)
                .orElseThrow(() -> new IllegalArgumentException("Branch not found")));
        return toDTO(warehouseRepository.save(w));
    }

    public WarehouseDTO updateWarehouse(Long id, CreateWarehouseRequest request) {
        Warehouse w = findWarehouse(id)
                .orElseThrow(() -> new IllegalArgumentException("Warehouse not found"));
        
        if (!w.getName().equals(request.getName()) && warehouseRepository.existsByName(request.getName())) {
            throw new IllegalArgumentException("Warehouse with this name already exists");
        }
        
        w.setName(request.getName());
        w.setLocation(request.getLocation());
        w.setManagerName(request.getManagerName());
        w.setContactPhone(request.getContactPhone());
        return toDTO(warehouseRepository.save(w));
    }

    public void deleteWarehouse(Long id) {
        Warehouse w = findWarehouse(id)
                .orElseThrow(() -> new IllegalArgumentException("Warehouse not found"));
        w.setActive(false);
        w.setDeleted(true);
        warehouseRepository.save(w);
    }

    private WarehouseDTO toDTO(Warehouse w) {
        WarehouseDTO dto = new WarehouseDTO();
        dto.setId(w.getId());
        dto.setName(w.getName());
        dto.setLocation(w.getLocation());
        dto.setManagerName(w.getManagerName());
        dto.setContactPhone(w.getContactPhone());
        if (w.getBranch() != null) {
            dto.setBranchId(w.getBranch().getId());
            dto.setBranchName(w.getBranch().getName());
        }
        dto.setActive(w.isActive());
        dto.setSellingEnabled(w.isSellingEnabled());
        dto.setDeleted(w.isDeleted());
        dto.setCreatedAt(w.getCreatedAt());
        return dto;
    }

    private java.util.Optional<Warehouse> findWarehouse(Long id) {
        String branchId = BranchContext.getCurrentBranchId();
        return branchId == null ? warehouseRepository.findById(id)
                : warehouseRepository.findByIdAndBranch_Id(id, branchId);
    }
}

package com.inventory.backend.dto;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class WarehouseDTO {
    private Long id;
    private String name;
    private String location;
    private String managerName;
    private String contactPhone;
    private String branchId;
    private String branchName;
    private boolean active;
    private boolean sellingEnabled;
    private boolean deleted;
    private LocalDateTime createdAt;
}

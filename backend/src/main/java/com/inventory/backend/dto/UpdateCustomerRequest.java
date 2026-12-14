package com.inventory.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import lombok.*;
import java.math.BigDecimal;

@Data @Builder @AllArgsConstructor @NoArgsConstructor
public class UpdateCustomerRequest {
    private String name;
    private String phone;
    @Email(message = "email must be valid")
    private String email;
    private String address;
    private String customerType;
    @DecimalMin(value = "0.00", message = "creditLimit cannot be negative")
    private BigDecimal creditLimit;
    private String status;
}

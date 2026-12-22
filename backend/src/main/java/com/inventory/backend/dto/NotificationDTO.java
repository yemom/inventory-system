package com.inventory.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDTO {
    private String id;
    private String category;   // APPROVAL, INVENTORY, FINANCE, SALES, PURCHASES, HR, PAYROLL, MANUFACTURING
    private String severity;   // CRITICAL, WARNING, INFO
    private String title;
    private String message;
    private String titleKey;
    private String messageKey;
    private Map<String, Object> params;
    private String href;
    private Integer count;
    private LocalDateTime createdAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FeedResponse {
        private int totalCount;
        private String role;
        private LocalDateTime generatedAt;
        private List<NotificationDTO> items;
    }
}

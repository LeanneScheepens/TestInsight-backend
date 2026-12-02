package nl.testinsight.backend.common.dto;

import java.time.LocalDateTime;

public record TestOverviewDto (
        String testName,
        String application,
        String status,
        LocalDateTime executedAt,
        String sourceType,
        Long notPassedCount,
        Long totalCount

){
}

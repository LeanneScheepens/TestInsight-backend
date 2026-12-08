package nl.testinsight.backend.common.dto;

import java.time.LocalDateTime;

public record TestOverviewDto (
        String testName,
        String application,
        Integer testResultId,
        String status,
        LocalDateTime executedAt,
        String sourceType,
        Long notPassedCount,
        Long totalCount

){
}

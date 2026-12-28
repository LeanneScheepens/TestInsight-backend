package nl.testinsight.backend.common.core.dto;

import java.time.LocalDateTime;

public record TestOverviewDto (
        String testName,
        String application,
        Integer testResultId,
        Integer testCaseId,
        String status,
        LocalDateTime executedAt,
        String sourceType,
        Long notPassedCount,
        Long totalCount

){
}

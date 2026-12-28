package nl.testinsight.backend.common.core.dto;

import java.time.LocalDateTime;

public record TestDetailDto(
        Long testResultId,
        Integer testCaseId,
        String testName,
        String status,
        String errorMessage,
        String failedStep,
        LocalDateTime executedAt,
        String application,
        String sourceType
) {
}

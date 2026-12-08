package nl.testinsight.backend.common.dto;

import nl.testinsight.backend.common.SourceType;
import nl.testinsight.backend.common.TestStatus;

import java.time.LocalDateTime;

public record TestDetailDto(
        Long testResultId,
        String testName,
        String status,
        String errorMessage,
        String failedStep,
        LocalDateTime executedAt,
        String application,
        String sourceType
) {
}

package nl.testinsight.backend.common.flakytest.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record FlakyTestExecutionDto(
        Integer testCaseId,
        String testName,
        Integer applicationId,
        String sourceType,
        UUID runId,
        Integer retryIndex,
        String status,
        LocalDateTime executedAt
) {
}
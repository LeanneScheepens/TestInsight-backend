package nl.testinsight.backend.common.flakytest.dto;

import java.time.LocalDateTime;
import java.util.UUID;

// Contains execution information required for AI flakiness analysis.
public record FlakyAiTestExecutionDto(

        UUID runId,
        Integer applicationId,
        Integer retryIndex,
        String status,
        LocalDateTime executedAt,
        String failedStep,
        String errorMessage

) {
}
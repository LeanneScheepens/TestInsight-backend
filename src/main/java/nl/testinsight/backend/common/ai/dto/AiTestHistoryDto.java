package nl.testinsight.backend.common.ai.dto;

import java.time.LocalDateTime;
import java.util.UUID;

// Contains previous test results used as context for AI analysis.
public record AiTestHistoryDto(

        Integer testResultId,
        UUID runId,
        String status,
        String failedStep,
        String errorMessage,
        LocalDateTime executedAt

) {
}
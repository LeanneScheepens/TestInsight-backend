package nl.testinsight.backend.common.ai.dto;

import java.time.LocalDateTime;
import java.util.UUID;

// Contains the test result information needed for AI failure analysis.
public record AiTestContextDto(

        Integer testResultId,
        Integer testCaseId,
        UUID runId,
        Integer applicationId,
        String applicationName,
        String testName,
        String sourceType,
        String status,
        String failedStep,
        String errorMessage,
        LocalDateTime executedAt

) {
}
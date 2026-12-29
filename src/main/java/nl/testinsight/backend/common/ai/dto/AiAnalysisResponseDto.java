package nl.testinsight.backend.common.ai.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Contains the AI analysis and additional information
 * returned to the frontend.
 */
public record AiAnalysisResponseDto(

        Integer testResultId,

        String failureSummary,

        List<String> possibleCauses,

        List<AiEvidenceDto> supportingEvidence,

        String relevantTestHistory,

        String uncertainty,

        String modelName,

        LocalDateTime createdAt

) {
}
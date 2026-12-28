package nl.testinsight.backend.common.flakytest.dto;

import java.time.OffsetDateTime;
import java.util.List;

// Contains the AI flakiness analysis returned to the frontend.
public record FlakyAiAnalysisResponseDto(

        Integer testCaseId,
        String flakinessSummary,
        List<String> possibleCauses,
        List<String> supportingEvidence,
        String relevantTestHistory,
        String uncertainty,
        String modelName,
        OffsetDateTime createdAt,
        OffsetDateTime fromDate,
        OffsetDateTime toDate

) {
}
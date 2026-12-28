package nl.testinsight.backend.common.flakytest.dto;

import java.util.List;

public record FlakyAiGeneratedAnalysisDto(
        String flakinessSummary,
        List<String> possibleCauses,
        List<String> supportingEvidence,
        String relevantTestHistory,
        String uncertainty
) {
}
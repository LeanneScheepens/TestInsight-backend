package nl.testinsight.backend.common.ai.dto;

import java.util.List;

public record AiStoredAnalysisDto(
        String failureSummary,
        List<String> possibleCauses,
        List<AiEvidenceDto> supportingEvidence,
        String relevantTestHistory,
        String uncertainty
) {
}
package nl.testinsight.backend.common.flakytest.dto;

import nl.testinsight.backend.common.flakytest.enums.FlakinessLevel;

public record FlakyTestDto(
        Integer testCaseId,
        String testName,
        Long totalExecutions,
        Long totalSwitches,
        Double switchRate,
        Long totalRuns,
        Long recoveredRuns,
        Long unchangedCodeSwitches,
        FlakinessLevel flakinessLevel
) {
}

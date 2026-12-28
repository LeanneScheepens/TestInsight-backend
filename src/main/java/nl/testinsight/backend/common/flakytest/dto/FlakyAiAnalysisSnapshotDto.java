package nl.testinsight.backend.common.flakytest.dto;

import java.util.List;

// Contains the analysis context collected without using AI.
public record FlakyAiAnalysisSnapshotDto(

        FlakyTestDto statistics,
        List<FlakyAiTestExecutionDto> executions,
        FlakyTestDateRangeDto dateRange,
        String contextHash

) {
}
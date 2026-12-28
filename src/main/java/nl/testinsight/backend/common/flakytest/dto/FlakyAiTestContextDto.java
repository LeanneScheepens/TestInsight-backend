package nl.testinsight.backend.common.flakytest.dto;

import nl.testinsight.backend.common.ai.dto.AiSourceCodeDto;

import java.util.List;

public record FlakyAiTestContextDto(
        FlakyTestDto statistics,
        List<FlakyAiTestExecutionDto> executions,
        List<AiSourceCodeDto> sourceCode
) {
}
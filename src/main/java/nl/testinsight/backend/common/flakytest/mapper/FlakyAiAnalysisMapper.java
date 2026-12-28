package nl.testinsight.backend.common.flakytest.mapper;

import nl.testinsight.backend.common.flakytest.dto.FlakyAiAnalysisResponseDto;
import nl.testinsight.backend.common.flakytest.entity.FlakyAiAnalysisEntity;
import org.springframework.stereotype.Component;

@Component
public class FlakyAiAnalysisMapper {

    // Converts a stored AI flakiness analysis into a response DTO.
    public FlakyAiAnalysisResponseDto toResponseDto(
            FlakyAiAnalysisEntity entity
    ) {
        return new FlakyAiAnalysisResponseDto(
                entity.getTestCaseId(),
                entity.getFlakinessSummary(),
                entity.getPossibleCauses(),
                entity.getSupportingEvidence(),
                entity.getRelevantTestHistory(),
                entity.getUncertainty(),
                entity.getModelName(),
                entity.getCreatedAt(),
                entity.getFromDate(),
                entity.getToDate()
        );
    }
}
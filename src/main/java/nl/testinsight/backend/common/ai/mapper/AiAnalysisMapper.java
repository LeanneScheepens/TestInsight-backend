package nl.testinsight.backend.common.ai.mapper;

import nl.testinsight.backend.common.ai.dto.AiAnalysisResponseDto;
import nl.testinsight.backend.common.ai.dto.AiGeneratedAnalysisDto;
import nl.testinsight.backend.common.ai.entity.AiAnalysisEntity;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class AiAnalysisMapper {

    private final ObjectMapper objectMapper;

    public AiAnalysisMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }


    /**
     *Combines the stored analysis and database information
     * into the response returned to the frontend.
     */
    public AiAnalysisResponseDto toResponseDto(
            AiAnalysisEntity entity) {

        AiGeneratedAnalysisDto analysis =
                fromJson(entity.getAnalysis());

        return new AiAnalysisResponseDto(
                entity.getTestResultEntity().getId(),
                analysis.failureSummary(),
                analysis.possibleCauses(),
                analysis.supportingEvidence(),
                analysis.relevantTestHistory(),
                analysis.uncertainty(),
                entity.getModelName(),
                entity.getCreatedAt()
        );
    }

    // Converts the generated analysis into JSON for database storage.
    public String toJson(AiGeneratedAnalysisDto analysis) {

        try {
            return objectMapper.writeValueAsString(analysis);

        } catch (JacksonException exception) {

            throw new IllegalStateException(
                    "Failed to convert AI analysis to JSON",
                    exception
            );
        }
    }

    // Converts the stored JSON back into a Java object.
    public AiGeneratedAnalysisDto fromJson(String analysis) {

        try {
            return objectMapper.readValue(
                    analysis,
                    AiGeneratedAnalysisDto.class
            );

        } catch (JacksonException exception) {

            throw new IllegalStateException(
                    "Failed to read the stored AI analysis",
                    exception
            );
        }
    }


}
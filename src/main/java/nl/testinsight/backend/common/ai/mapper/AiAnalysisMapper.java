package nl.testinsight.backend.common.ai.mapper;

import nl.testinsight.backend.common.ai.dto.AiAnalysisResponseDto;
import nl.testinsight.backend.common.ai.dto.AiEvidenceDto;
import nl.testinsight.backend.common.ai.dto.AiGeneratedAnalysisDto;
import nl.testinsight.backend.common.ai.dto.AiStoredAnalysisDto;
import nl.testinsight.backend.common.ai.entity.AiAnalysisEntity;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;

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

        AiStoredAnalysisDto analysis =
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
    public String toJson(
            AiGeneratedAnalysisDto analysis,
            List<AiEvidenceDto> resolvedEvidence
    ) {
        AiStoredAnalysisDto storedAnalysis = new AiStoredAnalysisDto(
                analysis.failureSummary(),
                analysis.possibleCauses(),
                resolvedEvidence,
                analysis.relevantTestHistory(),
                analysis.uncertainty()
        );

        try {
            return objectMapper.writeValueAsString(storedAnalysis);

        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Failed to convert AI analysis to JSON",
                    exception
            );
        }
    }

    // Converts the stored JSON back into a Java object.
    public AiStoredAnalysisDto fromJson(String analysis) {

        try {
            ObjectNode json = (ObjectNode) objectMapper.readTree(analysis);

            ArrayNode evidence = objectMapper.createArrayNode();

            for (JsonNode item : json.get("supportingEvidence")) {

                if (item.isString()) {
                    ObjectNode convertedEvidence = objectMapper.createObjectNode();

                    convertedEvidence.put("description", item.stringValue());
                    convertedEvidence.putNull("sourceUrl");

                    evidence.add(convertedEvidence);
                } else {
                    evidence.add(item);
                }
            }

            json.set("supportingEvidence", evidence);

            return objectMapper.treeToValue(
                    json,
                    AiStoredAnalysisDto.class
            );

        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Failed to read the stored AI analysis",
                    exception
            );
        }
    }


}
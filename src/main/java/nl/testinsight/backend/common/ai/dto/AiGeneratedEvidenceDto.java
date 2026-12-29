package nl.testinsight.backend.common.ai.dto;

public record AiGeneratedEvidenceDto(
        String description,
        String sourceReference,
        Integer startLine,
        Integer endLine
) {
}
package nl.testinsight.backend.common.ai.dto;

import java.util.UUID;

// Contains the information required to retrieve relevant source code.
public record SourceCodeRetrievalContextDto(

        UUID runId,
        Integer applicationId,
        String testName,
        String failedStep,
        String errorMessage

) {
}
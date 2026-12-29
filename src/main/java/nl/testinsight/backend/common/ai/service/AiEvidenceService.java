package nl.testinsight.backend.common.ai.service;

import nl.testinsight.backend.common.ai.dto.AiEvidenceDto;
import nl.testinsight.backend.common.ai.dto.AiGeneratedEvidenceDto;
import nl.testinsight.backend.common.ai.dto.AiSourceCodeDto;
import nl.testinsight.backend.common.core.service.SourceCodeLinkService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AiEvidenceService {

    private final SourceCodeLinkService sourceCodeLinkService;

    public AiEvidenceService(SourceCodeLinkService sourceCodeLinkService) {
        this.sourceCodeLinkService = sourceCodeLinkService;
    }

    public List<AiEvidenceDto> resolveEvidence(
            List<AiGeneratedEvidenceDto> evidence,
            List<AiSourceCodeDto> sourceCode
    ) {
        return evidence.stream()
                .map(item -> new AiEvidenceDto(
                        item.description(),
                        resolveSourceUrl(item.sourceReference(), item.startLine(), item.endLine(), sourceCode)
                ))
                .toList();
    }

    private String resolveSourceUrl(
            String sourceReference,
            Integer startLine,
            Integer endLine,
            List<AiSourceCodeDto> sourceCode
    ) {
        if (sourceReference == null) {
            return null;
        }

        for (int i = 0; i < sourceCode.size(); i++) {

            if (sourceReference.equals("SOURCE_" + (i + 1))) {

                AiSourceCodeDto chunk = sourceCode.get(i);

                boolean validLineRange =
                        startLine != null
                                && endLine != null
                                && chunk.startLine() != null
                                && chunk.endLine() != null
                                && startLine >= chunk.startLine()
                                && endLine <= chunk.endLine()
                                && endLine >= startLine;

                return sourceCodeLinkService.generateLink(
                        chunk.repositoryUrl(),
                        chunk.commitHash(),
                        chunk.filePath(),
                        validLineRange ? startLine : chunk.startLine(),
                        validLineRange ? endLine : chunk.endLine()
                );
            }
        }

        return null;
    }
}
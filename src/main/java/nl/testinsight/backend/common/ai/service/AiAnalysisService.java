package nl.testinsight.backend.common.ai.service;

import nl.testinsight.backend.common.ai.dto.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

/**
 * Coordinates the AI failure analysis process using RAG.
 * Retrieves existing analyses and coordinates the generation
 * of new analyses.
 */
@Service
public class AiAnalysisService {

    private final AiTestContextService aiTestContextService;
    private final SourceCodeRetrievalService sourceCodeRetrievalService;
    private final AiAnalysisStorageService aiAnalysisStorageService;
    private final AiPromptService aiPromptService;
    private final AiGenerationService aiGenerationService;
    private final AiEvidenceService aiEvidenceService;

    private final AiAnalysisRequestCoordinator<Integer, AiAnalysisResponseDto>
            requestCoordinator = new AiAnalysisRequestCoordinator<>();

    public AiAnalysisService(
            AiTestContextService aiTestContextService,
            SourceCodeRetrievalService sourceCodeRetrievalService,
            AiAnalysisStorageService aiAnalysisStorageService,
            AiPromptService aiPromptService,
            AiGenerationService aiGenerationService,
            AiEvidenceService aiEvidenceService
    ) {
        this.aiTestContextService = aiTestContextService;
        this.sourceCodeRetrievalService = sourceCodeRetrievalService;
        this.aiAnalysisStorageService = aiAnalysisStorageService;
        this.aiPromptService = aiPromptService;
        this.aiGenerationService = aiGenerationService;
        this.aiEvidenceService = aiEvidenceService;
    }

    /**
     * Retrieves an existing AI analysis without generating a new one
     * or consuming AI tokens.
     */
    public Optional<AiAnalysisResponseDto> getExistingAnalysis(
            Integer testResultId
    ) {
        aiTestContextService.getFailedTestContext(testResultId);

        return aiAnalysisStorageService.findExistingAnalysis(
                testResultId
        );
    }

    /**
     * Retrieves an existing AI analysis or generates a new one
     * when confirmed. Simultaneous requests share the same result.
     */
    public AiAnalysisResponseDto analyseTestFailure(
            Integer testResultId,
            boolean confirmGeneration
    ) {
        if (!confirmGeneration) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Generating a new AI analysis requires confirmation "
                            + "because it consumes AI credits."
            );
        }

        return requestCoordinator.execute(
                testResultId,
                () -> generateOrRetrieveAnalysis(testResultId)
        );
    }

    /**
     * Retrieves a stored analysis or coordinates the generation
     * and storage of a new AI failure analysis using RAG.
     */
    private AiAnalysisResponseDto generateOrRetrieveAnalysis(
            Integer testResultId
    ) {
        AiTestContextDto testContext =
                aiTestContextService.getFailedTestContext(testResultId);

        // Check whether an analysis has already been stored.
        Optional<AiAnalysisResponseDto> existingAnalysis =
                aiAnalysisStorageService.findExistingAnalysis(
                        testResultId
                );

        // Reuse the stored analysis to prevent unnecessary AI costs.
        if (existingAnalysis.isPresent()) {
            return existingAnalysis.get();
        }

        List<AiTestHistoryDto> history =
                aiTestContextService.getTestHistory(testResultId);

        List<AiSourceCodeDto> sourceCode =
                sourceCodeRetrievalService.getRelevantSourceCode(
                        testContext
                );

        String systemPrompt =
                aiPromptService.buildSystemPrompt();

        String userPrompt =
                aiPromptService.buildUserPrompt(
                        testContext,
                        history,
                        sourceCode
                );

        AiGeneratedAnalysisDto analysis =
                aiGenerationService.generateAnalysis(
                        systemPrompt,
                        userPrompt
                );

        List<AiEvidenceDto> resolvedEvidence =
                aiEvidenceService.resolveEvidence(
                        analysis.supportingEvidence(),
                        sourceCode
                );

        return aiAnalysisStorageService.saveAnalysis(
                testResultId,
                analysis,
                resolvedEvidence
        );
    }
}
package nl.testinsight.backend.ai.service;

import nl.testinsight.backend.ai.dto.AiAnalysisResponseDto;
import nl.testinsight.backend.ai.dto.AiGeneratedAnalysisDto;
import nl.testinsight.backend.ai.dto.AiSourceCodeDto;
import nl.testinsight.backend.ai.dto.AiTestContextDto;
import nl.testinsight.backend.ai.dto.AiTestHistoryDto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Coordinates the AI failure analysis process using RAG.
 * Retrieves existing analyses, coordinates the generation of new analyses
 * and prevents duplicate AI requests for the same test result.
 */
@Service
public class AiAnalysisService {

    private final AiTestContextService aiTestContextService;
    private final SourceCodeRetrievalService sourceCodeRetrievalService;
    private final AiAnalysisStorageService aiAnalysisStorageService;
    private final AiPromptService aiPromptService;
    private final AiGenerationService aiGenerationService;

    // Tracks ongoing analyses within the current application instance.
    private final ConcurrentHashMap<Integer,
            CompletableFuture<AiAnalysisResponseDto>> runningAnalyses =
            new ConcurrentHashMap<>();

    public AiAnalysisService(
            AiTestContextService aiTestContextService,
            SourceCodeRetrievalService sourceCodeRetrievalService,
            AiAnalysisStorageService aiAnalysisStorageService,
            AiPromptService aiPromptService,
            AiGenerationService aiGenerationService
    ) {
        this.aiTestContextService = aiTestContextService;
        this.sourceCodeRetrievalService = sourceCodeRetrievalService;
        this.aiAnalysisStorageService = aiAnalysisStorageService;
        this.aiPromptService = aiPromptService;
        this.aiGenerationService = aiGenerationService;
    }

    /**
     * Retrieves an existing AI analysis without generating a new one
     * or consuming AI tokens.
     */
    public Optional<AiAnalysisResponseDto> getExistingAnalysis(
            Integer testResultId
    ) {
        aiTestContextService.getFailedTestContext(testResultId);

        return aiAnalysisStorageService.findExistingAnalysis(testResultId);
    }

    /**
     * Retrieves an existing AI analysis or generates a new one when confirmed.
     * Allows simultaneous requests for the same test result to share
     * the result of an ongoing analysis.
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

        // Create a future object to share the analysis result with simultaneous requests
        CompletableFuture<AiAnalysisResponseDto> newAnalysis =
                new CompletableFuture<>();

        // Register the analysis if no other request is processing it.
        CompletableFuture<AiAnalysisResponseDto> runningAnalysis =
                runningAnalyses.putIfAbsent(testResultId, newAnalysis);

        if (runningAnalysis != null) {
            return waitForRunningAnalysis(runningAnalysis);
        }

        try {
            AiAnalysisResponseDto analysis =
                    generateOrRetrieveAnalysis(testResultId);

            // Make the result available to other waiting requests.
            newAnalysis.complete(analysis);

            return analysis;

        } catch (RuntimeException | Error exception) {

            // Inform waiting requests when the analysis fails.
            newAnalysis.completeExceptionally(exception);

            throw exception;

        } finally {
            // Remove the completed or failed analysis from memory.
            runningAnalyses.remove(testResultId, newAnalysis);
        }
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

        // Check again because another request may have stored
        // an analysis since the initial GET request.
        Optional<AiAnalysisResponseDto> existingAnalysis =
                aiAnalysisStorageService.findExistingAnalysis(testResultId);

        // Reuse the stored analysis to prevent unnecessary AI costs.
        if (existingAnalysis.isPresent()) {
            return existingAnalysis.get();
        }

        List<AiTestHistoryDto> history =
                aiTestContextService.getTestHistory(testResultId);

        List<AiSourceCodeDto> sourceCode =
                sourceCodeRetrievalService.getRelevantSourceCode(testContext);

        String systemPrompt = aiPromptService.buildSystemPrompt();

        String userPrompt = aiPromptService.buildUserPrompt(
                testContext,
                history,
                sourceCode
        );

        AiGeneratedAnalysisDto analysis =
                aiGenerationService.generateAnalysis(
                        systemPrompt,
                        userPrompt
                );

        return aiAnalysisStorageService.saveAnalysis(
                testResultId,
                analysis
        );
    }

    /**
     * Waits for an ongoing analysis and returns its result.
     * Propagates the underlying runtime exception if the analysis fails.
     */
    private AiAnalysisResponseDto waitForRunningAnalysis(
            CompletableFuture<AiAnalysisResponseDto> runningAnalysis
    ) {
        try {
            return runningAnalysis.join();

        } catch (CompletionException exception) {

            if (exception.getCause() instanceof RuntimeException cause) {
                throw cause;
            }

            throw exception;
        }
    }
}
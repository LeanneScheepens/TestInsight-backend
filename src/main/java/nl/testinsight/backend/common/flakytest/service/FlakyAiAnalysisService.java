package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.ai.service.AiAnalysisRequestCoordinator;
import nl.testinsight.backend.common.ai.service.AiGenerationService;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiAnalysisResponseDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiAnalysisSnapshotDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiGeneratedAnalysisDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiTestContextDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Coordinates the AI flakiness analysis process,
 * including retrieval, generation and storage.
 */
@Service
public class FlakyAiAnalysisService {

    private final FlakyAiAnalysisSnapshotService snapshotService;
    private final FlakyAiAnalysisStorageService storageService;
    private final FlakyAiTestContextService testContextService;
    private final FlakyAiPromptService promptService;
    private final AiGenerationService aiGenerationService;

    private final String modelName;

    private final AiAnalysisRequestCoordinator<String, FlakyAiAnalysisResponseDto>
            requestCoordinator = new AiAnalysisRequestCoordinator<>();

    public FlakyAiAnalysisService(
            FlakyAiAnalysisSnapshotService snapshotService,
            FlakyAiAnalysisStorageService storageService,
            FlakyAiTestContextService testContextService,
            FlakyAiPromptService promptService,
            AiGenerationService aiGenerationService,
            @Value("${spring.ai.openai.chat.model}")
            String modelName
    ) {
        this.snapshotService = snapshotService;
        this.storageService = storageService;
        this.testContextService = testContextService;
        this.promptService = promptService;
        this.aiGenerationService = aiGenerationService;
        this.modelName = modelName;
    }

    /**
     * Retrieves an existing analysis without consuming AI credits.
     */
    public Optional<FlakyAiAnalysisResponseDto> getExistingAnalysis(
            Integer testCaseId,
            OffsetDateTime fromDate,
            OffsetDateTime toDate
    ) {
        FlakyAiAnalysisSnapshotDto snapshot =
                snapshotService.createSnapshot(
                        testCaseId,
                        fromDate,
                        toDate
                );

        return storageService.getExistingAnalysis(
                testCaseId,
                snapshot.contextHash()
        );
    }

    /**
     * Coordinates the generation of an AI flakiness analysis
     * after explicit user confirmation.
     */
    public FlakyAiAnalysisResponseDto generateAnalysis(
            Integer testCaseId,
            OffsetDateTime fromDate,
            OffsetDateTime toDate,
            boolean confirmGeneration
    ) {
        if (!confirmGeneration) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Generating a new AI analysis requires confirmation "
                            + "because it consumes AI credits."
            );
        }

        FlakyAiAnalysisSnapshotDto snapshot =
                snapshotService.createSnapshot(
                        testCaseId,
                        fromDate,
                        toDate
                );

        // Share the result between simultaneous requests.
        return requestCoordinator.execute(
                snapshot.contextHash(),
                () -> generateOrRetrieveAnalysis(snapshot)
        );
    }

    /**
     * Retrieves a stored analysis or generates and stores
     * a new analysis using the available context.
     */
    private FlakyAiAnalysisResponseDto generateOrRetrieveAnalysis(
            FlakyAiAnalysisSnapshotDto snapshot
    ) {
        // Check whether an analysis has already been stored.
        Optional<FlakyAiAnalysisResponseDto> existingAnalysis =
                storageService.getExistingAnalysis(
                        snapshot.statistics().testCaseId(),
                        snapshot.contextHash()
                );

        if (existingAnalysis.isPresent()) {
            return existingAnalysis.get();
        }

        // Collect relevant execution and source code evidence.
        FlakyAiTestContextDto testContext =
                testContextService.buildTestContext(snapshot);

        // Construct the AI prompts.
        String systemPrompt =
                promptService.buildSystemPrompt();

        String userPrompt =
                promptService.buildUserPrompt(testContext);

        // Generate the AI flakiness analysis.
        FlakyAiGeneratedAnalysisDto generatedAnalysis =
                aiGenerationService.generateFlakyAnalysis(
                        systemPrompt,
                        userPrompt
                );

        // Store and return the generated analysis.
        return storageService.storeAnalysis(
                snapshot,
                generatedAnalysis,
                modelName
        );
    }
}
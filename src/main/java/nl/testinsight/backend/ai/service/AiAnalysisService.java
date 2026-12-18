package nl.testinsight.backend.ai.service;

import jakarta.persistence.EntityManager;
import nl.testinsight.backend.ai.dto.*;
import nl.testinsight.backend.ai.entity.AiAnalysisEntity;
import nl.testinsight.backend.ai.mapper.AiAnalysisMapper;
import nl.testinsight.backend.ai.repository.AiAnalysisRepository;
import nl.testinsight.backend.ai.repository.AiAnalysisStorageRepository;
import nl.testinsight.backend.common.entity.TestResultEntity;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AiAnalysisService {

    private final AiAnalysisRepository aiAnalysisRepository;
    private final EmbeddingModel embeddingModel;
    private final AiPromptService aiPromptService;
    private final AiGenerationService aiGenerationService;
    private final AiAnalysisStorageRepository aiAnalysisStorageRepository;
    private final EntityManager entityManager;
    private final String modelName;
    private final double similarityThreshold;
    private final int maxSourceCodeChunks;

    // Tracks ongoing AI analyses to prevent duplicate API requests.
    // Keeps track of analyses that are currently being generated.
    private final ConcurrentHashMap<Integer,
            CompletableFuture<AiAnalysisResponseDto>> runningAnalyses =
            new ConcurrentHashMap<>();
    private final AiAnalysisMapper aiAnalysisMapper;

    public AiAnalysisService(
            AiAnalysisRepository aiAnalysisRepository,
            EmbeddingModel embeddingModel,
            AiPromptService aiPromptService,
            AiGenerationService aiGenerationService,
            AiAnalysisStorageRepository aiAnalysisStorageRepository,
            EntityManager entityManager,
            @Value("${testinsight.ai.similarity-threshold}")
            double similarityThreshold,
            @Value("${testinsight.ai.max-source-code-chunks}")
            int maxSourceCodeChunks,
            @Value("${spring.ai.openai.chat.model}")
            String modelName,
            AiAnalysisMapper aiAnalysisMapper
    ) {
        this.aiAnalysisRepository = aiAnalysisRepository;
        this.embeddingModel = embeddingModel;
        this.aiPromptService = aiPromptService;
        this.aiGenerationService = aiGenerationService;
        this.aiAnalysisStorageRepository = aiAnalysisStorageRepository;
        this.entityManager = entityManager;
        this.similarityThreshold = similarityThreshold;
        this.maxSourceCodeChunks = maxSourceCodeChunks;
        this.modelName = modelName;
        this.aiAnalysisMapper = aiAnalysisMapper;
    }

    // Coordinates the complete AI failure analysis using RAG.
    private AiAnalysisResponseDto generateOrRetrieveAnalysis(
            Integer testResultId) {

        // Retrieve and validate the selected failed test.
        AiTestContextDto testContext =
                getFailedTestContext(testResultId);

        // Check whether an analysis has already been generated.
        Optional<AiAnalysisEntity> existingAnalysis =
                aiAnalysisStorageRepository.findByTestResultEntity_Id(
                        testResultId
                );

        // Reuse the stored analysis to prevent unnecessary AI costs.
        if (existingAnalysis.isPresent()) {
            return aiAnalysisMapper.toResponseDto(existingAnalysis.get());
        }

        // Retrieve previous executions of the same test.
        List<AiTestHistoryDto> history =
                getTestHistory(testResultId);

        // Retrieve relevant source code using hybrid retrieval.
        List<AiSourceCodeDto> sourceCode =
                getRelevantSourceCode(testContext);

        // Build the instructions for the AI model.
        String systemPrompt = aiPromptService.buildSystemPrompt();

        // Combine the collected information into the user prompt.
        String userPrompt = aiPromptService.buildUserPrompt(
                testContext,
                history,
                sourceCode
        );

        // Generate the structured AI analysis.
        AiGeneratedAnalysisDto analysis =
                aiGenerationService.generateAnalysis(
                        systemPrompt,
                        userPrompt
                );

        // Store the generated analysis.
        AiAnalysisEntity savedAnalysis =
                saveAnalysis(testResultId, analysis);

        // Convert the saved analysis into the frontend response.
        return aiAnalysisMapper.toResponseDto(savedAnalysis);
    }

    // Retrieves the selected test result and checks whether it failed.
    public AiTestContextDto getFailedTestContext(Integer testResultId) {

        AiTestContextDto testContext = aiAnalysisRepository
                .findAiTestContextById(testResultId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Test result not found"
                ));

        if (!"FAILED".equals(testContext.status())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "AI analysis is only available for failed tests"
            );
        }

        return testContext;
    }
    // Retrieves previous executions of the same test
    // to provide historical context for the AI analysis.
    public List<AiTestHistoryDto> getTestHistory(Integer testResultId) {

        return aiAnalysisRepository.findTestHistoryByTestResultId(testResultId);
    }

    // Combines relevant failure information into a search query
    // used to retrieve related source code from the vector store.
    public String buildSearchQuery(AiTestContextDto testContext) {

        StringBuilder query = new StringBuilder();

        query.append("Test name: ")
                .append(testContext.testName())
                .append("\n");

        if (testContext.failedStep() != null
                && !testContext.failedStep().isBlank()) {

            query.append("Failed step: ")
                    .append(testContext.failedStep())
                    .append("\n");
        }

        if (testContext.errorMessage() != null
                && !testContext.errorMessage().isBlank()) {

            // Use the first line to exclude the remaining stack trace.
            String errorMessage = testContext.errorMessage()
                    .lines()
                    .findFirst()
                    .orElse("");

            query.append("Error message: ")
                    .append(errorMessage);
        }

        return query.toString().trim();
    }

    // Converts the search query into an embedding using the model that was used to generate the source code embeddings.
    public float[] generateSearchEmbedding(AiTestContextDto testContext) {

        String searchQuery = buildSearchQuery(testContext);

        return embeddingModel.embed(searchQuery);
    }

    // Combines exact file path matching with semantic similarity search.
// Files mentioned in the stack trace receive priority.
    public List<AiSourceCodeDto> getRelevantSourceCode(
            AiTestContextDto testContext
    ) {

        // Prevent duplicate chunks while preserving their insertion order.
        Map<String, AiSourceCodeDto> combinedResults = new LinkedHashMap<>();

        // Extract source file paths from the stack trace.
        List<String> filePaths = extractSourceFilePaths(
                testContext.errorMessage()
        );

        // Retrieve files directly mentioned in the stack trace.
        for (String filePath : filePaths) {

            List<AiSourceCodeDto> exactMatches =
                    aiAnalysisRepository.findSourceCodeByFilePath(
                            testContext.runId(),
                            testContext.applicationId(),
                            filePath
                    );

            for (AiSourceCodeDto chunk : exactMatches) {

                String key = chunk.filePath() + ":" + chunk.chunkIndex();

                combinedResults.putIfAbsent(key, chunk);
            }

            if (combinedResults.size() >= maxSourceCodeChunks) {
                break;
            }
        }

        // Retrieve additional chunks that meet the similarity threshold.
        if (combinedResults.size() < maxSourceCodeChunks) {

            float[] embedding = generateSearchEmbedding(testContext);

            String embeddingString = Arrays.toString(embedding);

            List<AiSourceCodeDto> similarChunks =
                    aiAnalysisRepository.findRelevantSourceCode(
                            testContext.runId(),
                            testContext.applicationId(),
                            embeddingString,
                            maxSourceCodeChunks,
                            similarityThreshold
                    );

            for (AiSourceCodeDto chunk : similarChunks) {

                String key = chunk.filePath() + ":" + chunk.chunkIndex();

                combinedResults.putIfAbsent(key, chunk);
            }
        }

        // Limit the number of source code chunks included in the prompt.
        return combinedResults.values()
                .stream()
                .limit(maxSourceCodeChunks)
                .toList();
    }

    // Extracts project-relative source file paths from the stack trace.
    public List<String> extractSourceFilePaths(String errorMessage) {

        if (errorMessage == null || errorMessage.isBlank()) {
            return List.of();
        }

        // Normalize Windows and Linux file paths.
        String normalizedMessage = errorMessage.replace('\\', '/');

        Pattern pattern = Pattern.compile(
                "(?:^|[/\\s(])((?:features|pages|utils)/[^\\r\\n():]+?\\.(?:js|feature))(?=:\\d+)",
                Pattern.CASE_INSENSITIVE | Pattern.MULTILINE
        );

        Matcher matcher = pattern.matcher(normalizedMessage);

        // Prevent duplicate file paths while preserving their order.
        Set<String> filePaths = new LinkedHashSet<>();

        while (matcher.find()) {
            filePaths.add(matcher.group(1));
        }

        return List.copyOf(filePaths);
    }

    // Stores the generated AI analysis and links it to the test result.
    private AiAnalysisEntity saveAnalysis(
            Integer testResultId,
            AiGeneratedAnalysisDto analysis) {

        // Get a reference to the existing test result.
        TestResultEntity testResult = entityManager.getReference(
                TestResultEntity.class,
                testResultId
        );

        AiAnalysisEntity aiAnalysis = new AiAnalysisEntity();

        aiAnalysis.setTestResultEntity(testResult);

        // Convert the structured analysis into JSON for storage.
        aiAnalysis.setAnalysis(aiAnalysisMapper.toJson(analysis));

        aiAnalysis.setModelName(modelName);

        // Save and return the analysis with its database information.
        return aiAnalysisStorageRepository.save(aiAnalysis);
    }


    // Prevents simultaneous AI requests for the same test result.
    public AiAnalysisResponseDto analyseTestFailure(
            Integer testResultId,
            boolean confirmGeneration) {

        // Only return an existing analysis when generation is not confirmed.
        if (!confirmGeneration) {

            return getExistingAnalysis(testResultId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Generating a new AI analysis requires confirmation "
                                    + "because it consumes AI credits."
                    ));
        }

        CompletableFuture<AiAnalysisResponseDto> newAnalysis =
                new CompletableFuture<>();

        // Register the analysis only if no other request is processing it.
        CompletableFuture<AiAnalysisResponseDto> existingAnalysis =
                runningAnalyses.putIfAbsent(testResultId, newAnalysis);

        if (existingAnalysis != null) {

            // Wait for the existing analysis and reuse its result.
            try {
                return existingAnalysis.join();

            } catch (CompletionException exception) {

                if (exception.getCause() instanceof RuntimeException cause) {
                    throw cause;
                }

                throw exception;
            }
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
     * Retrieves an existing AI analysis without generating a new one.
     */
// Retrieves an existing analysis without consuming AI credits.
    public Optional<AiAnalysisResponseDto> getExistingAnalysis(
            Integer testResultId) {

        // Check whether the test result exists and has failed.
        getFailedTestContext(testResultId);

        // Convert the stored analysis into the frontend response.
        return aiAnalysisStorageRepository
                .findByTestResultEntity_Id(testResultId)
                .map(aiAnalysisMapper::toResponseDto);
    }
}
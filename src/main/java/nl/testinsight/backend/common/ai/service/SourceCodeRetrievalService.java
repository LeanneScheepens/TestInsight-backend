package nl.testinsight.backend.common.ai.service;

import nl.testinsight.backend.common.ai.dto.AiSourceCodeDto;
import nl.testinsight.backend.common.ai.dto.AiTestContextDto;
import nl.testinsight.backend.common.ai.dto.SourceCodeRetrievalContextDto;
import nl.testinsight.backend.common.ai.repository.SourceCodeRetrievalRepository;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;


import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Retrieves relevant source code for AI failure analysis using hybrid retrieval.
 * Combines exact file path matching with semantic similarity search
 * and prioritizes files mentioned in the stack trace.
 */
@Service
public class SourceCodeRetrievalService {

    private final SourceCodeRetrievalRepository sourceCodeRetrievalRepository;
    private final EmbeddingModel embeddingModel;
    private final double similarityThreshold;
    private final int maxSourceCodeChunks;

    public SourceCodeRetrievalService(
            SourceCodeRetrievalRepository sourceCodeRetrievalRepository,
            EmbeddingModel embeddingModel,
            @Value("${testinsight.ai.similarity-threshold}")
            double similarityThreshold,
            @Value("${testinsight.ai.max-source-code-chunks}")
            int maxSourceCodeChunks
    ) {
        this.sourceCodeRetrievalRepository = sourceCodeRetrievalRepository;
        this.embeddingModel = embeddingModel;
        this.similarityThreshold = similarityThreshold;
        this.maxSourceCodeChunks = maxSourceCodeChunks;
    }

    /**
     * Combines exact file path matching with semantic similarity search.
     * Files mentioned in the stack trace receive priority.
     */
    // Retrieves relevant source code for a failed test analysis.
    public List<AiSourceCodeDto> getRelevantSourceCode(
            AiTestContextDto testContext
    ) {
        return getRelevantSourceCode(
                new SourceCodeRetrievalContextDto(
                        testContext.runId(),
                        testContext.applicationId(),
                        testContext.testName(),
                        testContext.failedStep(),
                        testContext.errorMessage()
                )
        );
    }

    /**
     * Combines exact file path matching with semantic similarity search.
     * Files mentioned in the stack trace receive priority.
     */
    public List<AiSourceCodeDto> getRelevantSourceCode(
            SourceCodeRetrievalContextDto testContext
    ) {
        Map<String, AiSourceCodeDto> combinedResults = new LinkedHashMap<>();

        List<String> filePaths = extractSourceFilePaths(testContext);

        // Retrieve files directly mentioned in the stack trace.
        for (String filePath : filePaths) {

            List<AiSourceCodeDto> exactMatches =
                    sourceCodeRetrievalRepository.findSourceCodeByFilePath(
                            testContext.runId(),
                            testContext.applicationId(),
                            filePath
                    );

            addUniqueChunks(combinedResults, exactMatches);

            if (combinedResults.size() >= maxSourceCodeChunks) {
                break;
            }
        }

        // Retrieve additional chunks using semantic similarity search.
        if (combinedResults.size() < maxSourceCodeChunks) {

            List<AiSourceCodeDto> similarChunks =
                    findSimilarSourceCode(testContext);

            addUniqueChunks(combinedResults, similarChunks);
        }

        return List.copyOf(combinedResults.values());
    }

    /**
     * Retrieves source code chunks that meet the configured
     * similarity threshold for the selected test result.
     */
    private List<AiSourceCodeDto> findSimilarSourceCode(
            SourceCodeRetrievalContextDto testContext
    ) {
        float[] embedding = generateSearchEmbedding(testContext);

        return sourceCodeRetrievalRepository.findRelevantSourceCode(
                testContext.runId(),
                testContext.applicationId(),
                Arrays.toString(embedding),
                maxSourceCodeChunks,
                similarityThreshold
        );
    }

    /**
     * Adds unique source code chunks while preserving their order
     * and respecting the maximum number of allowed chunks.
     */
    private void addUniqueChunks(
            Map<String, AiSourceCodeDto> combinedResults,
            List<AiSourceCodeDto> chunks
    ) {
        for (AiSourceCodeDto chunk : chunks) {

            if (combinedResults.size() >= maxSourceCodeChunks) {
                break;
            }

            String key = chunk.filePath() + ":" + chunk.chunkIndex();

            combinedResults.putIfAbsent(key, chunk);
        }
    }

    /**
     * Converts the search query into an embedding using
     * the configured embedding model.
     */
    private float[] generateSearchEmbedding(
            SourceCodeRetrievalContextDto testContext
    ) {
        String searchQuery = buildSearchQuery(testContext);

        return embeddingModel.embed(searchQuery);
    }

    /**
     * Combines relevant failure information into a search query
     * used to retrieve related source code from the vector store.
     */
    private String buildSearchQuery(
            SourceCodeRetrievalContextDto testContext
    ) {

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

    /**
     * Extracts project-relative source file paths from the stack trace
     * by matching them against files linked to the selected test run.
     */
    private List<String> extractSourceFilePaths(
            SourceCodeRetrievalContextDto testContext
    ) {
        String errorMessage = testContext.errorMessage();

        if (errorMessage == null || errorMessage.isBlank()) {
            return List.of();
        }

        // Normalize Windows and Linux file paths.
        String normalizedMessage = errorMessage.replace('\\', '/');

        List<String> storedFilePaths =
                sourceCodeRetrievalRepository.findSourceFilePathsByRunId(
                        testContext.runId(),
                        testContext.applicationId()
                );

        Set<String> matchedPaths = new LinkedHashSet<>();

        // Match stack trace locations against imported source file paths.
        Pattern locationPattern = Pattern.compile(":\\\\d+".replace("\\\\", "\\"));
        Matcher matcher = locationPattern.matcher(normalizedMessage);

        while (matcher.find()) {

            String location = normalizedMessage.substring(0, matcher.start());

            storedFilePaths.stream()
                    .filter(path -> location.equals(path)
                            || location.endsWith("/" + path)
                            || location.endsWith("(" + path)
                            || location.endsWith(" " + path)
                            || location.endsWith("\n" + path))
                    .max(Comparator.comparingInt(String::length))
                    .ifPresent(matchedPaths::add);
        }

        return List.copyOf(matchedPaths);
    }
}

package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.ai.dto.AiSourceCodeDto;
import nl.testinsight.backend.common.ai.dto.SourceCodeRetrievalContextDto;
import nl.testinsight.backend.common.ai.service.SourceCodeRetrievalService;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiTestExecutionDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class FlakyAiSourceCodeService {

    private final int maxSourceCodeRuns;
    private final int maxSourceCodeChunks;

    private final SourceCodeRetrievalService sourceCodeRetrievalService;

    public FlakyAiSourceCodeService(
            SourceCodeRetrievalService sourceCodeRetrievalService,
            @Value("${testinsight.flakytest.ai.max-source-code-runs}")
            int maxSourceCodeRuns,
            @Value("${testinsight.flakytest.ai.max-source-code-chunks}")
            int maxSourceCodeChunks
    ) {
        if (maxSourceCodeRuns <= 0 || maxSourceCodeChunks <= 0) {
            throw new IllegalArgumentException(
                    "Invalid AI source code retrieval configuration"
            );
        }

        this.sourceCodeRetrievalService = sourceCodeRetrievalService;
        this.maxSourceCodeRuns = maxSourceCodeRuns;
        this.maxSourceCodeChunks = maxSourceCodeChunks;
    }

    // Retrieves relevant source code from selected failed executions.
    public List<AiSourceCodeDto> getRelevantSourceCode(
            String testName,
            List<FlakyAiTestExecutionDto> executions
    ) {
        Map<String, AiSourceCodeDto> uniqueChunks =
                new LinkedHashMap<>();

        Set<UUID> processedRuns = new HashSet<>();

        // Prioritize the most recent failed executions.
        for (FlakyAiTestExecutionDto execution : executions.reversed()) {

            if (processedRuns.size() >= maxSourceCodeRuns
                    || uniqueChunks.size() >= maxSourceCodeChunks) {
                break;
            }

            if (!"FAILED".equals(execution.status())
                    || execution.runId() == null
                    || execution.applicationId() == null
                    || !processedRuns.add(execution.runId())) {
                continue;
            }

            SourceCodeRetrievalContextDto retrievalContext =
                    new SourceCodeRetrievalContextDto(
                            execution.runId(),
                            execution.applicationId(),
                            testName,
                            execution.failedStep(),
                            execution.errorMessage()
                    );

            List<AiSourceCodeDto> chunks =
                    sourceCodeRetrievalService.getRelevantSourceCode(
                            retrievalContext
                    );

            addUniqueChunks(uniqueChunks, chunks);
        }

        return List.copyOf(uniqueChunks.values());
    }

    // Removes duplicate chunks while preserving source code versions.
    private void addUniqueChunks(
            Map<String, AiSourceCodeDto> uniqueChunks,
            List<AiSourceCodeDto> chunks
    ) {
        for (AiSourceCodeDto chunk : chunks) {

            if (uniqueChunks.size() >= maxSourceCodeChunks) {
                break;
            }

            String key = chunk.filePath()
                    + ":" + chunk.fileHash()
                    + ":" + chunk.chunkIndex();

            uniqueChunks.putIfAbsent(key, chunk);
        }
    }
}
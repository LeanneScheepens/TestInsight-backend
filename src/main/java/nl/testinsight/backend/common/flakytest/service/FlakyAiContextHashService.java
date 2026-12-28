package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.ai.service.ingestion.FileHashService;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiTestExecutionDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyTestDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class FlakyAiContextHashService {

    private final ObjectMapper objectMapper;
    private final FileHashService fileHashService;
    private final int defaultPeriodDays;

    public FlakyAiContextHashService(
            ObjectMapper objectMapper,
            FileHashService fileHashService,
            @Value("${testinsight.flakytest.default-period-days}")
            int defaultPeriodDays
    ) {
        this.objectMapper = objectMapper;
        this.fileHashService = fileHashService;
        this.defaultPeriodDays = defaultPeriodDays;
    }

    // Generates a hash identifying the available analysis context.
    public String generateContextHash(
            FlakyTestDto statistics,
            List<FlakyAiTestExecutionDto> executions,
            OffsetDateTime fromDate,
            OffsetDateTime toDate,
            String sourceCodeFingerprint
    ) {
        Integer analysisPeriodDays =
                fromDate == null && toDate == null
                        ? defaultPeriodDays
                        : null;

        HashContext context = new HashContext(
                statistics,
                executions,
                fromDate == null
                        ? null
                        : fromDate.toInstant().toString(),
                toDate == null
                        ? null
                        : toDate.toInstant().toString(),
                analysisPeriodDays,
                sourceCodeFingerprint
        );

        String serializedContext =
                objectMapper.writeValueAsString(context);

        return fileHashService.calculateHash(serializedContext);
    }

    // Defines the information used to identify an analysis context.
    private record HashContext(
            FlakyTestDto statistics,
            List<FlakyAiTestExecutionDto> executions,
            String fromDate,
            String toDate,
            Integer defaultPeriodDays,
            String sourceCodeFingerprint
    ) {
    }
}
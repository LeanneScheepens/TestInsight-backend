package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.flakytest.dto.FlakyAiAnalysisSnapshotDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiTestExecutionDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyTestDateRangeDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyTestDto;
import nl.testinsight.backend.common.flakytest.repository.FlakyTestRepository;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class FlakyAiAnalysisSnapshotService {

    private final FlakyTestService flakyTestService;
    private final FlakyTestRepository flakyTestRepository;
    private final FlakyTestDateRangeService dateRangeService;
    private final FlakyAiContextHashService contextHashService;
    private final FlakyAiSourceCodeFingerprintService sourceCodeFingerprintService;

    public FlakyAiAnalysisSnapshotService(
            FlakyTestService flakyTestService,
            FlakyTestRepository flakyTestRepository,
            FlakyTestDateRangeService dateRangeService,
            FlakyAiContextHashService contextHashService,
            FlakyAiSourceCodeFingerprintService sourceCodeFingerprintService
    ) {
        this.flakyTestService = flakyTestService;
        this.flakyTestRepository = flakyTestRepository;
        this.dateRangeService = dateRangeService;
        this.contextHashService = contextHashService;
        this.sourceCodeFingerprintService = sourceCodeFingerprintService;
    }

    // Collects the analysis context without performing AI requests.
    public FlakyAiAnalysisSnapshotDto createSnapshot(
            Integer testCaseId,
            OffsetDateTime fromDate,
            OffsetDateTime toDate
    ) {
        FlakyTestDateRangeDto dateRange =
                dateRangeService.resolveDateRange(
                        fromDate,
                        toDate
                );

        // Retrieve deterministic flakiness statistics.
        FlakyTestDto statistics = flakyTestService
                .findPotentialFlakyTests(
                        null,
                        testCaseId,
                        dateRange.fromDate(),
                        dateRange.toDate()
                )
                .stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "No potentially flaky test found for the selected period"
                ));

        // Retrieve the complete execution history.
        List<FlakyAiTestExecutionDto> executions =
                flakyTestRepository.findExecutionsForAiAnalysis(
                        testCaseId,
                        dateRange.fromDate(),
                        dateRange.toDate()
                );

        Integer applicationId = executions.stream()
                .findFirst()
                .map(FlakyAiTestExecutionDto::applicationId)
                .orElseThrow(() -> new IllegalStateException(
                        "No application found for the selected test"
                ));

        // Identify the available source code versions.
        String sourceCodeFingerprint =
                sourceCodeFingerprintService.generateFingerprint(
                        applicationId,
                        executions
                );

        // Identify the complete analysis context.
        String contextHash =
                contextHashService.generateContextHash(
                        statistics,
                        executions,
                        fromDate,
                        toDate,
                        sourceCodeFingerprint
                );

        return new FlakyAiAnalysisSnapshotDto(
                statistics,
                List.copyOf(executions),
                dateRange,
                contextHash
        );
    }
}
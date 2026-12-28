package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.flakytest.repository.FlakyTestRepository;
import nl.testinsight.backend.common.flakytest.dto.FlakyTestDto;
import org.springframework.stereotype.Service;
import nl.testinsight.backend.common.flakytest.enums.FlakinessLevel;
import nl.testinsight.backend.common.flakytest.dto.FlakyTestDateRangeDto;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class FlakyTestService {

    private final FlakyTestRepository flakyTestRepository;
    private final TestSourceComparisonService testSourceComparisonService;
    private final FlakinessClassificationService flakinessClassificationService;
    private final FlakyTestDateRangeService flakyTestDateRangeService;

    public FlakyTestService(
            FlakyTestRepository flakyTestRepository,
            TestSourceComparisonService testSourceComparisonService,
            FlakinessClassificationService flakinessClassificationService,
            FlakyTestDateRangeService flakyTestDateRangeService
    ) {
        this.flakyTestRepository = flakyTestRepository;
        this.testSourceComparisonService = testSourceComparisonService;
        this.flakinessClassificationService = flakinessClassificationService;
        this.flakyTestDateRangeService = flakyTestDateRangeService;
    }

    public List<FlakyTestDto> findPotentialFlakyTests(
            Long applicationId,
            OffsetDateTime fromDate,
            OffsetDateTime toDate
    ) {
        return findPotentialFlakyTests(
                applicationId, null, fromDate, toDate
        );
    }

    public List<FlakyTestDto> findPotentialFlakyTests(
            Long applicationId,
            Integer testCaseId,
            OffsetDateTime fromDate,
            OffsetDateTime toDate
    ) {
        FlakyTestDateRangeDto dateRange =
                flakyTestDateRangeService.resolveDateRange(
                        fromDate,
                        toDate
                );

        return flakyTestRepository.findPotentialFlakyTests(
                        applicationId,
                        testCaseId,
                        dateRange.fromDate(),
                        dateRange.toDate()
                ).stream()
                .map(test -> enrichWithSourceComparison(
                        test,
                        dateRange.fromDate(),
                        dateRange.toDate()
                ))
                .filter(this::isPotentiallyFlaky)
                .toList();
    }

    private FlakyTestDto enrichWithSourceComparison(
            FlakyTestDto test,
            OffsetDateTime fromDate,
            OffsetDateTime toDate
    ) {
        var executions = flakyTestRepository.findTestExecutions(
                test.testCaseId(),
                fromDate,
                toDate
        );

        long unchangedCodeSwitches = testSourceComparisonService
                .countUnchangedCodeSwitches(executions);

        FlakyTestDto enrichedTest = new FlakyTestDto(
                test.testCaseId(),
                test.testName(),
                test.totalExecutions(),
                test.totalSwitches(),
                test.switchRate(),
                test.totalRuns(),
                test.recoveredRuns(),
                unchangedCodeSwitches,
                null
        );

        FlakinessLevel level =
                flakinessClassificationService.classify(enrichedTest);

        return new FlakyTestDto(
                enrichedTest.testCaseId(),
                enrichedTest.testName(),
                enrichedTest.totalExecutions(),
                enrichedTest.totalSwitches(),
                enrichedTest.switchRate(),
                enrichedTest.totalRuns(),
                enrichedTest.recoveredRuns(),
                enrichedTest.unchangedCodeSwitches(),
                level
        );
    }

    private boolean isPotentiallyFlaky(FlakyTestDto test) {
        return test.flakinessLevel()
                != FlakinessLevel.POTENTIALLY_NOT_FLAKY;
    }
}
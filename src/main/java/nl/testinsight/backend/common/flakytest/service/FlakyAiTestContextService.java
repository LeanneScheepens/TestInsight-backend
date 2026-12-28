package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.ai.dto.AiSourceCodeDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiAnalysisSnapshotDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiTestContextDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiTestExecutionDto;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class FlakyAiTestContextService {

    private final FlakyAiExecutionSelectionService executionSelectionService;
    private final FlakyAiSourceCodeService flakyAiSourceCodeService;

    public FlakyAiTestContextService(
            FlakyAiExecutionSelectionService executionSelectionService,
            FlakyAiSourceCodeService flakyAiSourceCodeService
    ) {
        this.executionSelectionService = executionSelectionService;
        this.flakyAiSourceCodeService = flakyAiSourceCodeService;
    }

    // Builds the AI analysis context from an existing snapshot.
    public FlakyAiTestContextDto buildTestContext(
            FlakyAiAnalysisSnapshotDto snapshot
    ) {
        // Select relevant executions to limit AI token usage.
        List<FlakyAiTestExecutionDto> selectedExecutions =
                executionSelectionService.selectRelevantExecutions(
                        snapshot.executions()
                );

        // Retrieve relevant source code for the selected executions.
        List<AiSourceCodeDto> sourceCode =
                flakyAiSourceCodeService.getRelevantSourceCode(
                        snapshot.statistics().testName(),
                        selectedExecutions
                );

        return new FlakyAiTestContextDto(
                snapshot.statistics(),
                selectedExecutions,
                sourceCode
        );
    }
}
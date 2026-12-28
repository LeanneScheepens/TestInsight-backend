package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.flakytest.dto.FlakyAiTestExecutionDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class FlakyAiExecutionSelectionService {

    private final int maxExecutions;
    private final int maxErrorLength;

    public FlakyAiExecutionSelectionService(
            @Value("${testinsight.flakytest.ai.max-executions}")
            int maxExecutions,
            @Value("${testinsight.flakytest.ai.max-error-length}")
            int maxErrorLength
    ) {
        if (maxExecutions < 2 || maxErrorLength <= 0) {
            throw new IllegalArgumentException(
                    "Invalid AI execution selection configuration"
            );
        }

        this.maxExecutions = maxExecutions;
        this.maxErrorLength = maxErrorLength;
    }

    // Selects relevant executions for the AI flakiness analysis.
    public List<FlakyAiTestExecutionDto> selectRelevantExecutions(
            List<FlakyAiTestExecutionDto> executions
    ) {
        Set<Integer> selectedIndices = new LinkedHashSet<>();

        // Prioritize recent status changes.
        for (int index = executions.size() - 1; index > 0; index--) {

            FlakyAiTestExecutionDto current = executions.get(index);
            FlakyAiTestExecutionDto previous = executions.get(index - 1);

            if (!current.status().equals(previous.status())) {

                Set<Integer> candidateIndices =
                        new LinkedHashSet<>(selectedIndices);

                candidateIndices.add(index);
                candidateIndices.add(index - 1);

                // Preserve complete status change pairs.
                if (candidateIndices.size() <= maxExecutions) {
                    selectedIndices.addAll(candidateIndices);
                }

                if (selectedIndices.size() >= maxExecutions) {
                    break;
                }
            }
        }

        // Include recent executions with distinct failure information.
        Set<String> selectedErrors = new LinkedHashSet<>();

        for (Integer index : selectedIndices) {

            FlakyAiTestExecutionDto execution = executions.get(index);

            if ("FAILED".equals(execution.status())) {
                selectedErrors.add(createErrorKey(execution));
            }
        }

        for (int index = executions.size() - 1; index >= 0; index--) {

            if (selectedIndices.size() >= maxExecutions) {
                break;
            }

            FlakyAiTestExecutionDto execution = executions.get(index);

            if ("FAILED".equals(execution.status())
                    && selectedErrors.add(createErrorKey(execution))) {

                selectedIndices.add(index);
            }
        }

        // Fill remaining capacity with recent executions.
        for (int index = executions.size() - 1; index >= 0; index--) {

            if (selectedIndices.size() >= maxExecutions) {
                break;
            }

            selectedIndices.add(index);
        }

        // Preserve the chronological order of the selected executions.
        List<FlakyAiTestExecutionDto> selectedExecutions =
                new ArrayList<>();

        selectedIndices.stream()
                .sorted()
                .forEach(index -> selectedExecutions.add(
                        limitErrorMessage(executions.get(index))
                ));

        return List.copyOf(selectedExecutions);
    }

    // Identifies executions containing the same failure information.
    private String createErrorKey(
            FlakyAiTestExecutionDto execution
    ) {
        return execution.failedStep() + ":"
                + execution.errorMessage();
    }

    // Limits the error message length to reduce AI token usage.
    private FlakyAiTestExecutionDto limitErrorMessage(
            FlakyAiTestExecutionDto execution
    ) {
        String errorMessage = execution.errorMessage();

        if (errorMessage != null
                && errorMessage.length() > maxErrorLength) {

            errorMessage = errorMessage.substring(0, maxErrorLength)
                    + "... [truncated]";
        }

        return new FlakyAiTestExecutionDto(
                execution.runId(),
                execution.applicationId(),
                execution.retryIndex(),
                execution.status(),
                execution.executedAt(),
                execution.failedStep(),
                errorMessage
        );
    }
}
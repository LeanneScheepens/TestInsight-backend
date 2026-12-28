package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.flakytest.dto.FlakyTestExecutionDto;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class TestSourceComparisonService {

    private final TestSourceCodeService testSourceCodeService;
    private final TestSourceDependencyResolver dependencyResolver;
    private final TestSourceHashService testSourceHashService;


    public TestSourceComparisonService(
            TestSourceCodeService testSourceCodeService,
            TestSourceDependencyResolver dependencyResolver,
            TestSourceHashService testSourceHashService
    ) {
        this.testSourceCodeService = testSourceCodeService;
        this.dependencyResolver = dependencyResolver;
        this.testSourceHashService = testSourceHashService;
    }

    private Optional<String> getTestSourceHash(
            FlakyTestExecutionDto execution
    ) {
        if (!"CUCUMBER".equals(execution.sourceType())) {
            return Optional.empty();
        }

        var sourceFiles = testSourceCodeService.getSourceFiles(
                execution.runId(),
                execution.applicationId()
        );

        var dependencies = dependencyResolver.resolveDependencies(
                execution.testName(),
                sourceFiles
        );

        return testSourceHashService.generateTestSourceHash(
                dependencies,
                sourceFiles
        );
    }



    public long countUnchangedCodeSwitches(
            List<FlakyTestExecutionDto> executions
    ) {
        executions = getFinalRunExecutions(executions);

        long unchangedCodeSwitches = 0;

        for (int i = 1; i < executions.size(); i++) {
            var previous = executions.get(i - 1);
            var current = executions.get(i);

            if (previous.runId().equals(current.runId())
                    || previous.status().equals(current.status())) {
                continue;
            }

            Optional<String> previousHash = getTestSourceHash(previous);
            Optional<String> currentHash = getTestSourceHash(current);

            if (previousHash.isPresent()
                    && previousHash.equals(currentHash)) {
                unchangedCodeSwitches++;
            }
        }

        return unchangedCodeSwitches;
    }
    private List<FlakyTestExecutionDto> getFinalRunExecutions(
            List<FlakyTestExecutionDto> executions
    ) {
        Map<UUID, FlakyTestExecutionDto> finalExecutions =
                new HashMap<>();

        for (var execution : executions) {
            finalExecutions.merge(
                    execution.runId(),
                    execution,
                    (previous, current) ->
                            current.retryIndex() >= previous.retryIndex()
                                    ? current : previous
            );
        }

        return finalExecutions.values().stream()
                .sorted(Comparator.comparing(
                        FlakyTestExecutionDto::executedAt
                ).thenComparing(FlakyTestExecutionDto::runId))
                .toList();
    }
}
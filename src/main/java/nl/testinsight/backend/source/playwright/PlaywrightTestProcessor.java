package nl.testinsight.backend.source.playwright;

import nl.testinsight.backend.common.core.dto.TestDataDto;
import nl.testinsight.backend.common.core.SourceType;
import nl.testinsight.backend.common.core.TestStatus;
import nl.testinsight.backend.common.core.mapper.TestStatusMapper;
import nl.testinsight.backend.common.core.model.TestReportProcessor;
import nl.testinsight.backend.source.playwright.dto.*;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class PlaywrightTestProcessor implements TestReportProcessor<PlaywrightReportDto> {

    private final TestStatusMapper testStatusMapper;

    public PlaywrightTestProcessor(
            TestStatusMapper testStatusMapper
    ) {
        this.testStatusMapper = testStatusMapper;
    }

    @Override
    public List<TestDataDto> process( //Converts a Playwright report into normalized test case data
                                      PlaywrightReportDto report
    ) {

        List<TestDataDto> testCases = new ArrayList<>();

        if (report.suites() == null) {
            return testCases;
        }

        for (PlaywrightSuiteDto suite : report.suites()) {
            processSuite(suite, testCases);
        }

        return testCases;
    }


    // Processes the current suite
    private void processSuite(
            PlaywrightSuiteDto suite,
            List<TestDataDto> testCases
    ) {


        String groupId = suite.title();

        // The current suite is the direct parent of its specs.
        if (suite.specs() != null) {

            for (PlaywrightSpecDto spec : suite.specs()) {
                processSpec(groupId, spec, testCases);
            }
        }

        // Recursively process child suites.
        if (suite.suites() != null) {

            for (PlaywrightSuiteDto childSuite : suite.suites()) {
                processSuite(childSuite, testCases);
            }
        }
    }


    // Processes every execution attempts of a Playwright test
    private void processSpec(
            String groupId,
            PlaywrightSpecDto spec,
            List<TestDataDto> testCases
    ) {

        if (spec.tests() == null) {
            return;
        }


        for (PlaywrightTestDto test : spec.tests()) {

            if (test.results() == null) {
                continue;
            }

            for (PlaywrightResultDto result : test.results()) {

                // Normalize the execution status.
                TestStatus status =
                        testStatusMapper.mapStatus(result.status());

                // Extract execution details.
                String failedStep =
                        findFailedStep(result.steps());

                String errorMessage =
                        getErrorMessage(result);

                String executedAt =
                        result.startTime();


                // Convert to the shared DTO with MapStruct.
                TestDataDto testCaseData =
                        new TestDataDto(
                                groupId,
                                spec.id(),
                                spec.title(),
                                status,
                                result.retry(),
                                failedStep,
                                errorMessage,
                                SourceType.PLAYWRIGHT,
                                executedAt
                        );

                testCases.add(testCaseData);
            }
        }
    }

    // Finds the first failed step at the top level.
    private String findFailedStep(
            List<PlaywrightStepDto> steps
    ) {

        if (steps == null) {
            return null;
        }

        for (PlaywrightStepDto step : steps) {

            if (step != null && step.error() != null) {
                return step.title();
            }
        }

        return null;
    }


    // Returns the first available error message
    private String getErrorMessage(
            PlaywrightResultDto result
    ) {

        if (result.error() != null
                && result.error().message() != null) {

            return result.error().message();
        }

        if (result.errors() != null) {

            for (PlaywrightErrorDto error : result.errors()) {

                if (error != null && error.message() != null) {
                    return error.message();
                }
            }
        }

        return null;
    }
}

package nl.testinsight.backend.common.core.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import nl.testinsight.backend.common.core.dto.*;
import nl.testinsight.backend.common.core.service.TestResultService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/testresults")
public class TestResultController {

    private final TestResultService testResultService;

    private TestResultController(TestResultService testResultService){
        this.testResultService = testResultService;
    }

    @GetMapping("/latestStatus")
    @Operation(summary = "Retrieve latest test status counts", description = "Retrieves the latest result per test case " +
            "and aggregates the results by test status.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Test status counts successfully retrieved"), // Handled by Spring Boot
            @ApiResponse(responseCode = "406", description = "Not acceptable media type"), // Handled by Spring Boot
            @ApiResponse(responseCode = "500", description = "Internal server error") // Handled by Spring Boot
    })
    public List<TestStatusCountDto> getLatestTestResultsStatus(
            @RequestParam(name = "applicationId", required = false) Long applicationId,
            @RequestParam ( name = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(name = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to)
    {
        return testResultService.getLatestTestResultsWithStatus(applicationId, from, to);
    }

    @GetMapping("/statusTrend")
    @Operation(summary = "Retrieve test status trends over time", description = "Retrieves daily test status counts for the last 30 days " +
            "using the latest known result per test case for each day. " +
            "Days without new test executions retain the latest known test statuses.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Test status trends successfully retrieved"), // Handled by Spring Boot
            @ApiResponse(responseCode = "406", description = "Not acceptable media type"), // Handled by Spring Boot
            @ApiResponse(responseCode = "500", description = "Internal server error") // Handled by Spring Boot
    })
    public List<TestStatusTrendDto> getStatusTrendResults(
            @RequestParam (name = "applicationId", required = false) Long applicationId,
            @RequestParam ( name = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(name = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to)
    {
        return testResultService.getStatusTrendResultsWithExecutionDate(applicationId, from, to);
    }

    @GetMapping("/{testResultId}")
    @Operation(summary = "Retrieve test details", description = "Retrieves test details by searching for there id.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Test status trends successfully retrieved"), // Handled by Spring Boot
            @ApiResponse(responseCode = "406", description = "Not acceptable media type"), // Handled by Spring Boot
            @ApiResponse(responseCode = "500", description = "Internal server error") // Handled by Spring Boot
    })
    public List<TestDetailDto> getTestDetailsById(@PathVariable Long testResultId)
    {
        return testResultService.getTestDetailsById(testResultId);
    }

    @GetMapping("/testOverview")
    @Operation(summary = "Retrieve test results", description = "Retrieves the latest test results for each test case.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Test status trends successfully retrieved"), // Handled by Spring Boot
            @ApiResponse(responseCode = "406", description = "Not acceptable media type"), // Handled by Spring Boot
            @ApiResponse(responseCode = "500", description = "Internal server error") // Handled by Spring Boot
    })
    public List<TestOverviewDto> getLatestTestResults(
            @RequestParam(name = "applicationId", required = false) Long applicationId,
            @RequestParam ( name = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(name = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to)
    {
        return testResultService.getLatestTestResultsWithHistory(applicationId, from, to);
    }

    @GetMapping("/applications")
    @Operation(summary = "Retrieve all applications", description = "Retrieves all applications that have test results.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Applications successfully retrieved"), // Handled by Spring Boot
            @ApiResponse(responseCode = "406", description = "Not acceptable media type"), // Handled by Spring Boot
            @ApiResponse(responseCode = "500", description = "Internal server error") // Handled by Spring Boot
    })
    public List<ApplicationDisplayerDto> getAllApplications() {
        return testResultService.getAllApplications();
    }

    @GetMapping("/dateRange")
    @Operation(summary = "Retrieve date range of test results", description = "Retrieves the minimum and maximum execution dates of test results for a given application.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Date range successfully retrieved"), // Handled by Spring Boot
            @ApiResponse(responseCode = "406", description = "Not acceptable media type"), // Handled by Spring Boot
            @ApiResponse(responseCode = "500", description = "Internal server error") // Handled by Spring Boot
    })
    public TestResultDateRangeDto findDateRange(
            @RequestParam(name = "applicationId", required = false) Long applicationId) {
        return testResultService.findDateRange(applicationId);
    }

    @GetMapping("/testStatusChanges")
    @Operation(summary = "Retrieve test status changes",
            description = "Retrieves the three tests with the highest switch rate within the specified date range and application. " +
                    "Each execution is classified as PASSED or NOT PASSED.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "test status changes successfully retrieved"), // Handled by Spring Boot
            @ApiResponse(responseCode = "406", description = "Not acceptable media type"), // Handled by Spring Boot
            @ApiResponse(responseCode = "500", description = "Internal server error") // Handled by Spring Boot
    })
    public List<TestStatusChangesDto> getTestStatusChanges(
            @RequestParam(name = "applicationId", required = false) Long applicationId,
            @RequestParam( name = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(name = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
        return testResultService.getTestStatusChanges(applicationId, from, to);
    }
}

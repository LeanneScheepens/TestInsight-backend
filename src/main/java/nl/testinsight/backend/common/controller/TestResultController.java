package nl.testinsight.backend.common.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import nl.testinsight.backend.common.dto.*;
import nl.testinsight.backend.common.entity.TestResultEntity;
import nl.testinsight.backend.common.service.TestResultService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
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
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to)
    {
        return testResultService.getLatestTestResultsWithStatus(applicationId, from, to);
    }

    @GetMapping("/notPassedRates")
    @Operation(summary = "Retrieve not passed rates of test results", description = "Retrieves the not passed rates of test results for a given application within a specified date range. All the tests that haven't passed are considered as failed tests, even skipped.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Not passed rates successfully retrieved"), // Handled by Spring Boot
            @ApiResponse(responseCode = "406", description = "Not acceptable media type"), // Handled by Spring Boot
            @ApiResponse(responseCode = "500", description = "Internal server error") // Handled by Spring Boot
    })
    public List<NotPassedRateDto> getNotPassedRates(
            @RequestParam(name = "applicationId", required = false) Long applicationId,
            @RequestParam( name = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return testResultService.getNotPassedRates(applicationId, from, to);
    }
}

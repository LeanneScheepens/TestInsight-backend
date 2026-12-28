package nl.testinsight.backend.common.flakytest.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import nl.testinsight.backend.common.flakytest.dto.FlakyTestDto;
import nl.testinsight.backend.common.flakytest.service.FlakyTestService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/flakytests")
public class FlakyTestController {

    private final FlakyTestService flakyTestService;

    public FlakyTestController(FlakyTestService flakyTestService) {
        this.flakyTestService = flakyTestService;
    }

    @GetMapping
    @Operation(
            summary = "Retrieve potentially flaky tests",
            description = "Identifies potentially flaky tests based on "
                    + "status switch rates, successful retries and status "
                    + "changes between runs with unchanged relevant source code. "
                    + "Defaults to the last 30 days when no date filters are provided."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Potentially flaky tests successfully retrieved"),
            @ApiResponse(responseCode = "400", description = "Invalid request parameters"),
            @ApiResponse(responseCode = "406", description = "Not acceptable media type"),
            @ApiResponse(responseCode = "500", description = "Internal server error")
    })
    public List<FlakyTestDto> findPotentialFlakyTests(
            @RequestParam(name = "applicationId", required = false)
            Long applicationId,

            @RequestParam(name = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime fromDate,

            @RequestParam(name = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime toDate
    ) {
        return flakyTestService.findPotentialFlakyTests(
                applicationId,
                fromDate,
                toDate
        );
    }

    @GetMapping("/{testCaseId}")
    @Operation(
            summary = "Retrieve flaky test information by test case ID",
            description = "Determines whether a specific test case is "
                    + "potentially flaky based on its executions during "
                    + "the selected date range. Defaults to the last "
                    + "30 days when no date filters are provided. "
                    + "Returns an empty list when no potentially "
                    + "flaky test is identified."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Flaky test information successfully retrieved"),
            @ApiResponse(responseCode = "400", description = "Invalid request parameters"),
            @ApiResponse(responseCode = "406", description = "Not acceptable media type"),
            @ApiResponse(responseCode = "500", description = "Internal server error")
    })
    public List<FlakyTestDto> findPotentialFlakyTestById(
            @PathVariable Integer testCaseId,

            @RequestParam(name = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime fromDate,

            @RequestParam(name = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime toDate
    ) {
        return flakyTestService.findPotentialFlakyTests(
                null,
                testCaseId,
                fromDate,
                toDate
        );
    }

}
package nl.testinsight.backend.common.flakytest.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiAnalysisResponseDto;
import nl.testinsight.backend.common.flakytest.service.FlakyAiAnalysisService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;

@RestController
@RequestMapping("/api/ai/flaky-analysis")
@Tag(
        name = "AI flakiness analysis",
        description = "Generate and retrieve AI flakiness analyses"
)
public class FlakyAiAnalysisController {

    private final FlakyAiAnalysisService flakyAiAnalysisService;

    public FlakyAiAnalysisController(
            FlakyAiAnalysisService flakyAiAnalysisService
    ) {
        this.flakyAiAnalysisService = flakyAiAnalysisService;
    }

    /**
     * Retrieves an existing AI flakiness analysis
     * without consuming AI credits.
     */
    @GetMapping(
            value = "/{testCaseId}",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    @Operation(summary = "Retrieve an existing AI flakiness analysis")
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "Existing analysis retrieved"),
            @ApiResponse(responseCode = "204",
                    description = "No existing analysis available"),
            @ApiResponse(responseCode = "400",
                    description = "Invalid request")
    })
    public ResponseEntity<FlakyAiAnalysisResponseDto> getExistingAnalysis(
            @PathVariable @Positive Integer testCaseId,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime fromDate,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime toDate
    ) {
        return flakyAiAnalysisService.getExistingAnalysis(
                        testCaseId,
                        fromDate,
                        toDate
                )
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /**
     * Generates an AI flakiness analysis after explicit confirmation.
     */
    @PostMapping(
            value = "/{testCaseId}",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    @Operation(summary = "Generate an AI flakiness analysis")
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "Analysis retrieved or generated"),
            @ApiResponse(responseCode = "400",
                    description = "Invalid request"),
            @ApiResponse(responseCode = "409",
                    description = "User confirmation required"),
            @ApiResponse(responseCode = "502",
                    description = "AI generation failed")
    })
    public ResponseEntity<FlakyAiAnalysisResponseDto> generateAnalysis(
            @PathVariable @Positive Integer testCaseId,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime fromDate,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime toDate,

            @RequestParam(defaultValue = "false")
            boolean confirmGeneration
    ) {
        return ResponseEntity.ok(
                flakyAiAnalysisService.generateAnalysis(
                        testCaseId,
                        fromDate,
                        toDate,
                        confirmGeneration
                )
        );
    }
}
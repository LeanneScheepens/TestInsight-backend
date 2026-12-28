package nl.testinsight.backend.common.ai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import nl.testinsight.backend.common.ai.dto.AiAnalysisResponseDto;
import nl.testinsight.backend.common.ai.service.AiAnalysisService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
@Tag(
        name = "AI analysis",
        description = "Generate and retrieve AI failure analyses"
)
public class AiAnalysisController {

    private final AiAnalysisService aiAnalysisService;

    public AiAnalysisController(AiAnalysisService aiAnalysisService) {
        this.aiAnalysisService = aiAnalysisService;
    }

    // Retrieves an existing analysis without consuming AI credits.
    @GetMapping(
            value = "/analysis/{testResultId}",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    @Operation(
            summary = "Retrieve an existing AI analysis",
            description = "Checks whether an AI analysis already exists "
                    + "without generating a new analysis or consuming AI credits."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "Existing AI analysis retrieved"),
            @ApiResponse(responseCode = "204",
                    description = "No AI analysis available yet"),
            @ApiResponse(responseCode = "400",
                    description = "Invalid ID or test has not failed"),
            @ApiResponse(responseCode = "404",
                    description = "Test result not found"),
            @ApiResponse(responseCode = "500",
                    description = "Internal server error")
    })
    public ResponseEntity<AiAnalysisResponseDto> getExistingAnalysis(
            @PathVariable("testResultId")
            @Positive
            Integer testResultId) {

        return aiAnalysisService.getExistingAnalysis(testResultId)
                .map(ResponseEntity::ok) // Returns HTTP 200 with the existing analysis
                .orElseGet(() -> ResponseEntity.noContent().build()); // Returns HTTP 204 if no analysis is available
    }

    // Generates a new analysis after confirmation or reuses an existing one.
    @PostMapping(
            value = "/analysis/{testResultId}",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    @Operation(
            summary = "Generate an AI failure analysis",
            description = "Returns an existing analysis if available. "
                    + "Generating a new analysis requires explicit confirmation "
                    + "because it consumes AI credits."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "AI analysis generated or retrieved"),
            @ApiResponse(responseCode = "400",
                    description = "Invalid ID or test has not failed"),
            @ApiResponse(responseCode = "404",
                    description = "Test result not found"),
            @ApiResponse(responseCode = "409",
                    description = "Confirmation required to consume AI credits"),
            @ApiResponse(responseCode = "500",
                    description = "Internal server error"),
            @ApiResponse(responseCode = "502",
                    description = "AI service failed to generate an analysis")
    })
    public AiAnalysisResponseDto analyseTestFailure(

            @PathVariable("testResultId")
            @Positive
            Integer testResultId,

            @Parameter(
                    description = "Set to true to allow the generation of "
                            + "a new analysis using AI credits.",
                    example = "false"
            )
            @RequestParam(
                    name = "confirmGeneration",
                    defaultValue = "false"
            )
            boolean confirmGeneration) {

        return aiAnalysisService.analyseTestFailure(
                testResultId,
                confirmGeneration
        );
    }
}
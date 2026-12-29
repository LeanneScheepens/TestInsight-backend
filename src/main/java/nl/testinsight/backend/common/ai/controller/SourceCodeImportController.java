package nl.testinsight.backend.common.ai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import nl.testinsight.backend.common.ai.service.ingestion.DocumentIngestionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import java.util.UUID;

import java.io.IOException;

@RestController
@RequestMapping("/api/import")
@Tag(
        name = "Source code imports",
        description = "Import source code for AI analysis"
)
public class SourceCodeImportController {

    private static final Logger logger =
            LoggerFactory.getLogger(SourceCodeImportController.class);

    private final DocumentIngestionService documentIngestionService;

    public SourceCodeImportController(
            DocumentIngestionService documentIngestionService) {

        this.documentIngestionService = documentIngestionService;
    }

    @PostMapping(
            value = "/sourcecode",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            summary = "Import application source code",
            description = "Processes JavaScript and Cucumber files from a ZIP "
                    + "archive, stores their embeddings in the vector store "
                    + "and links each file version to the specified test run."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204",
                    description = "Source code processed successfully"),
            @ApiResponse(responseCode = "400",
                    description = "Invalid request, test run or ZIP file"),
            @ApiResponse(responseCode = "404",
                    description = "Application not found"),
            @ApiResponse(responseCode = "413",
                    description = "Maximum upload size exceeded"),
            @ApiResponse(responseCode = "415",
                    description = "Unsupported media type"),
            @ApiResponse(responseCode = "500",
                    description = "Internal server error")
    })
    public void importSourceCode(

            @RequestHeader("X-Application-Name")
            @NotBlank
            @Size(max = 100)
            String applicationName,

            @RequestParam("runId")
            UUID runId,

            @RequestParam("file")
            MultipartFile file,

            @RequestParam("repositoryUrl")
            String repositoryUrl,

            @RequestParam(value = "commitHash", required = false)
            String commitHash

    ) throws IOException {

        logger.info("Importing source code for application: {} and run: {}",
                applicationName, runId);

        documentIngestionService.importSourceCode(
                applicationName, file, runId, repositoryUrl, commitHash
        );

        logger.info("Source code import completed for application: {} and run: {}",
                applicationName, runId);
    }
}
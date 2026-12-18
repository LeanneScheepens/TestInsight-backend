package nl.testinsight.backend.ai.service.ingestion;

import nl.testinsight.backend.ai.repository.DocumentIngestionRepository;
import nl.testinsight.backend.ai.service.TestRunSourceFileService;
import nl.testinsight.backend.common.entity.ApplicationEntity;
import nl.testinsight.backend.common.service.ApplicationService;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/**
 * Coordinates the source code ingestion process from uploaded ZIP archives.
 * Validates test runs, checks existing file versions and coordinates the
 * storage of document chunks and embeddings.
 * Links source file versions to test runs so existing embeddings can be reused.
 */
@Service
public class DocumentIngestionService {

    private final DocumentIngestionRepository documentIngestionRepository;
    private final SourceFileService sourceFileService;
    private final FileHashService fileHashService;
    private final DocumentChunkingService documentChunkingService;
    private final ZipFileService zipFileService;
    private final TestRunSourceFileService testRunSourceFileService;
    private final ApplicationService applicationService;

    public DocumentIngestionService(
            DocumentIngestionRepository documentIngestionRepository,
            SourceFileService sourceFileService,
            FileHashService fileHashService,
            DocumentChunkingService documentChunkingService,
            ZipFileService zipFileService,
            TestRunSourceFileService testRunSourceFileService,
            ApplicationService applicationService
    ) {
        this.documentIngestionRepository = documentIngestionRepository;
        this.sourceFileService = sourceFileService;
        this.fileHashService = fileHashService;
        this.documentChunkingService = documentChunkingService;
        this.zipFileService = zipFileService;
        this.testRunSourceFileService = testRunSourceFileService;
        this.applicationService = applicationService;
    }

    /**
     * Imports an uploaded ZIP archive and links its source files
     * to the corresponding test run.
     */
    @Transactional(rollbackFor = IOException.class)
    public void importSourceCode(
            String applicationName,
            MultipartFile file,
            UUID runId
    ) throws IOException {

        if (file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty");
        }

        ApplicationEntity application =
                applicationService.getApplication(applicationName);

        Path temporaryFile = Files.createTempFile("sourcecode-", ".zip");

        try {
            file.transferTo(temporaryFile);

            ingestSourceZip(temporaryFile, application, runId);

        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    /**
     * Processes a ZIP archive and links each file version to the test run.
     */
    private void ingestSourceZip(
            Path zipFilePath,
            ApplicationEntity application,
            UUID runId
    ) throws IOException {

        testRunSourceFileService.validateTestRun(runId, application.getId());

        Long applicationId = application.getId().longValue();

        zipFileService.processSourceZip(zipFilePath, (filePath, content) -> {

            String fileHash = ingestSourceContent(
                    content, filePath, applicationId
            );

            String normalizedPath = sourceFileService.normalizeFilePath(filePath);

            testRunSourceFileService.linkSourceFileToTestRun(
                    runId, application, normalizedPath, fileHash
            );
        });
    }

    /**
     * Stores chunks if this file version is missing or incomplete. Returns the hash even when
     * no chunks are written, so the caller can identify the version for this run.
     */
    private String ingestSourceContent(
            String content,
            Path filePath,
            Long applicationId
    ) {
        String fileHash = fileHashService.generateFileHash(content);
        String normalizedPath = sourceFileService.normalizeFilePath(filePath);

        boolean alreadyProcessed =
                documentIngestionRepository.isFileAlreadyProcessed(
                        applicationId,
                        normalizedPath,
                        fileHash
                );

        if (alreadyProcessed) {
            return fileHash;
        }

        List<Document> chunks = documentChunkingService.splitSourceFile(
                content, filePath, applicationId, fileHash
        );

        if (!chunks.isEmpty()) {
            documentIngestionRepository.saveChunks(chunks);
        }

        return fileHash;
    }
}
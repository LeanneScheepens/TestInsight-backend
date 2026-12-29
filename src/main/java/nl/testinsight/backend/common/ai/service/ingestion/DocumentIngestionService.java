package nl.testinsight.backend.common.ai.service.ingestion;

import nl.testinsight.backend.common.ai.repository.DocumentIngestionRepository;
import nl.testinsight.backend.common.ai.service.TestRunSourceFileService;
import nl.testinsight.backend.common.core.entity.ApplicationEntity;
import nl.testinsight.backend.common.core.service.ApplicationService;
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
    private final SourceFileVersionService sourceFileVersionService;

    public DocumentIngestionService(
            DocumentIngestionRepository documentIngestionRepository,
            SourceFileService sourceFileService,
            FileHashService fileHashService,
            DocumentChunkingService documentChunkingService,
            ZipFileService zipFileService,
            TestRunSourceFileService testRunSourceFileService,
            ApplicationService applicationService,
            SourceFileVersionService sourceFileVersionService
    ) {
        this.documentIngestionRepository = documentIngestionRepository;
        this.sourceFileService = sourceFileService;
        this.fileHashService = fileHashService;
        this.documentChunkingService = documentChunkingService;
        this.zipFileService = zipFileService;
        this.testRunSourceFileService = testRunSourceFileService;
        this.applicationService = applicationService;
        this.sourceFileVersionService = sourceFileVersionService;
    }

    /**
     * Imports an uploaded ZIP archive and links its source files
     * to the corresponding test run.
     */
    @Transactional(rollbackFor = IOException.class)
    public void importSourceCode(
            String applicationName,
            MultipartFile file,
            UUID runId,
            String repositoryUrl,
            String commitHash
    ) throws IOException {

        if (file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty");
        }

        if (commitHash != null && !commitHash.matches("[a-fA-F0-9]{40}")) {
            throw new IllegalArgumentException("Invalid Git commit hash");
        }

        ApplicationEntity application =
                applicationService.getApplicationAndSaveRepositoryUrlIfAbsent(repositoryUrl,applicationName);

        Path temporaryFile = Files.createTempFile("sourcecode-", ".zip");

        try {
            file.transferTo(temporaryFile);

            ingestSourceZip(temporaryFile, application, runId, commitHash);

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
            UUID runId,
            String commitHash
    ) throws IOException {

        testRunSourceFileService.validateTestRun(runId, application.getId());

        zipFileService.processSourceZip(zipFilePath, (filePath, content) -> {

            String fileHash = ingestSourceContent(
                    content, filePath, application
            );

            String normalizedPath = sourceFileService.normalizeFilePath(filePath);

            testRunSourceFileService.linkSourceFileToTestRun(
                    runId, application, normalizedPath, fileHash, commitHash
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
            ApplicationEntity application
    ) {
        Long applicationId = application.getId().longValue();

        String fileHash = fileHashService.generateFileHash(content);
        String normalizedPath = sourceFileService.normalizeFilePath(filePath);

        sourceFileVersionService.saveSourceFileVersion(
                application,
                normalizedPath,
                fileHash,
                content
        );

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
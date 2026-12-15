package nl.testinsight.backend.ai.service;

import nl.testinsight.backend.ai.entity.TestRunSourceFileEntity;
import nl.testinsight.backend.ai.repository.DocumentIngestionRepository;
import nl.testinsight.backend.ai.repository.TestRunSourceFileRepository;
import nl.testinsight.backend.common.entity.ApplicationEntity;
import nl.testinsight.backend.common.exception.ApplicationNotFoundException;
import nl.testinsight.backend.common.exception.ZipLimitExceededException;
import nl.testinsight.backend.common.repository.ApplicationRepository;
import nl.testinsight.backend.common.repository.TestResultRepository;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import java.util.zip.*;

/**
 * Uses Spring AI to store source code as searchable chunks. Test runs reference file versions
 * by application, path and hash so multiple runs can share the same embeddings.
 */

@Service
public class DocumentIngestionService {

    // Allow up to 1 MiB per supported file and 10 MiB in total after decompression.
    private static final int MAX_FILE_SIZE = 1024 * 1024;
    private static final int MAX_TOTAL_SIZE = 10 * 1024 * 1024;
    private static final int MAX_ZIP_ENTRIES = 1000;
    private final VectorStore vectorStore;
    private final DocumentIngestionRepository documentIngestionRepository;
    private final ApplicationRepository applicationRepository;
    private final TestRunSourceFileRepository testRunSourceFileRepository;
    private final TestResultRepository testResultRepository;

    public DocumentIngestionService(
            VectorStore vectorStore,
            DocumentIngestionRepository documentIngestionRepository,
            ApplicationRepository applicationRepository,
            TestRunSourceFileRepository testRunSourceFileRepository,
            TestResultRepository testResultRepository
    ) {
        this.vectorStore = vectorStore;
        this.documentIngestionRepository = documentIngestionRepository;
        this.applicationRepository = applicationRepository;
        this.testRunSourceFileRepository = testRunSourceFileRepository;
        this.testResultRepository = testResultRepository;
    }

    /**
     * Reads source file.
     */
    public String readSourceFile(Path filePath) throws IOException {
        return Files.readString(filePath);
    }

    /**
     * Split into chunks and attaches the file version to each chunk.
     */
    public List<Document> splitSourceFile(String content, Path filePath,
                                          Long applicationId, String fileHash) {

        // Keep the run ID out of the metadata so other runs can reuse these chunks
        Map<String, Object> metadata = Map.of(
                "fileName", filePath.getFileName().toString(),
                "filePath", normalizeFilePath(filePath),
                "applicationId", applicationId,
                "fileHash", fileHash
        );

        Document document = new Document(content, metadata);

        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .build();

        return splitter.apply(List.of(document));
    }


    /**
     * Generates the file hash, even a change in whitespace can produce a different hash.
     */
    public String generateFileHash(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    content.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /**
     * Prepares chunks for inspection without writing them to the vector store.
     */
    public List<Document> processSourceFile(Path filePath, Long applicationId)
            throws IOException {

        String content = readSourceFile(filePath);
        String fileHash = generateFileHash(content);

        return splitSourceFile(content, filePath, applicationId, fileHash);
    }

    /**
     * Imports a single local file, reusing existing embeddings when possible.
     */
    public void ingestSourceFile(Path filePath, Long applicationId)
            throws IOException {

        String content = readSourceFile(filePath);

        ingestSourceContent(content, filePath, applicationId);
    }

    /**
     * Uses forward slashes so Windows and Unix paths match the same metadata format.
     */
    public String normalizeFilePath(Path filePath) {
        return filePath.normalize()
                .toString()
                .replace('\\', '/');
    }

    /**
     * Finds and sorts supported files in a folder and its subfolders.
     */
    public List<Path> findSourceFiles(Path directoryPath) throws IOException {

        try (Stream<Path> paths = Files.walk(directoryPath)) {

            return paths
                    .filter(Files::isRegularFile)
                    .filter(this::isSupportedSourceFile)
                    .sorted()
                    .toList();
        }
    }

    /**
     * Imports supported files and keeps their folder structure.
     */
    public void ingestSourceDirectory(Path directoryPath, Long applicationId)
            throws IOException {

        List<Path> sourceFiles = findSourceFiles(directoryPath);

        for (Path filePath : sourceFiles) {

            Path relativePath = directoryPath.relativize(filePath);

            String content = readSourceFile(filePath);

            ingestSourceContent(content, relativePath, applicationId);
        }
    }

    /**
     * Checks whether the file is a .js or .feature file.
     */
    public boolean isSupportedSourceFile(Path filePath) {
        String fileName = filePath.getFileName().toString();

        return fileName.endsWith(".js")
                || fileName.endsWith(".feature");
    }

    /**
     * Finds supported files in the ZIP without reading their content.
     */
    public List<Path> findSourceFilesInZip(Path zipFilePath)
            throws IOException {

        try (ZipFile zipFile = new ZipFile(zipFilePath.toFile())) {

            return zipFile.stream()
                    .filter(entry -> !entry.isDirectory())
                    .map(ZipEntry::getName)
                    .map(Path::of)
                    .filter(this::isSupportedSourceFile)
                    .sorted()
                    .toList();
        }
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
        String fileHash = generateFileHash(content);

        boolean alreadyProcessed =
                documentIngestionRepository.isFileAlreadyProcessed(
                        applicationId,
                        normalizeFilePath(filePath),
                        fileHash
                );

        if (alreadyProcessed) {
            return fileHash;
        }

        List<Document> chunks = splitSourceFile(
                content, filePath, applicationId, fileHash
        );

        if (!chunks.isEmpty()) {
            vectorStore.add(chunks);
        }

        return fileHash;
    }

    /**
     * Processes a ZIP archive without linking files to a test run.
     */
    @Transactional(rollbackFor = IOException.class)
    public void ingestSourceZip(Path zipFilePath, Long applicationId)
            throws IOException {

        // Process the ZIP without linking files to a test run.
        processSourceZip(zipFilePath, applicationId, (_, _) -> {});
    }

    /**
     * Processes a ZIP archive and links each file version to the test run.
     */
    @Transactional(rollbackFor = IOException.class)
    public void ingestSourceZip(
            Path zipFilePath,
            ApplicationEntity application,
            UUID runId
    ) throws IOException {

        validateTestRun(runId, application.getId());

        processSourceZip(
                zipFilePath,
                application.getId().longValue(),
                (filePath, fileHash) -> linkSourceFileToTestRun(
                        runId, application, filePath, fileHash
                )
        );
    }

    /**
     * Reads, validates and processes supported files from a ZIP archive.
     */
    private void processSourceZip(
            Path zipFilePath,
            Long applicationId,
            BiConsumer<String, String> onFileProcessed
    ) throws IOException {

        int totalSize = 0;

        try (ZipFile zipFile = new ZipFile(zipFilePath.toFile())) {

            if (zipFile.size() > MAX_ZIP_ENTRIES) {
                throw new ZipLimitExceededException(
                        "ZIP contains too many entries"
                );
            }

            var entries = zipFile.entries();

            while (entries.hasMoreElements()) {

                ZipEntry entry = entries.nextElement();

                if (entry.isDirectory()) {
                    continue;
                }

                Path filePath = Path.of(entry.getName()).normalize();

                if (filePath.isAbsolute() || filePath.startsWith("..")) {
                    throw new ZipException(
                            "Invalid ZIP entry: " + entry.getName()
                    );
                }

                if (!isSupportedSourceFile(filePath)) {
                    continue;
                }

                try (InputStream inputStream = zipFile.getInputStream(entry)) {

                    byte[] bytes = inputStream.readNBytes(MAX_FILE_SIZE + 1);

                    if (bytes.length > MAX_FILE_SIZE) {
                        throw new ZipLimitExceededException(
                                "File exceeds maximum size: " + entry.getName()
                        );
                    }

                    totalSize += bytes.length;

                    if (totalSize > MAX_TOTAL_SIZE) {
                        throw new ZipLimitExceededException(
                                "ZIP exceeds maximum extracted size"
                        );
                    }

                    String content = new String(bytes, StandardCharsets.UTF_8);

                    // Generate embeddings if this file version is new.
                    String fileHash = ingestSourceContent(
                            content, filePath, applicationId
                    );

                    // Handle the processed file, including unchanged versions.
                    onFileProcessed.accept(
                            normalizeFilePath(filePath), fileHash
                    );
                }
            }
        }
    }

    /**
     * Returns the application ID used for embedding metadata.
     */
    public Long getApplicationId(String applicationName) {

        return getApplication(applicationName).getId().longValue();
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

        ApplicationEntity application = getApplication(applicationName);

        Path temporaryFile = Files.createTempFile("sourcecode-", ".zip");

        try {
            file.transferTo(temporaryFile);

            ingestSourceZip(temporaryFile, application, runId);

        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    /**
     * Validates that the test run exists and belongs to the specified application.
     */
    public void validateTestRun(UUID runId, Integer applicationId) {

        if (runId == null) {
            throw new IllegalArgumentException("Run ID is required");
        }

        if (!testResultRepository.existsByRunIdAndApplicationId(
                runId, applicationId)) {

            throw new IllegalArgumentException(
                    "Test run not found for the specified application"
            );
        }
    }

    /**
     * Links a specific source file version to a test run.
     * Prevents duplicate links and changes to existing file versions.
     */
    public void linkSourceFileToTestRun(
            UUID runId,
            ApplicationEntity application,
            String filePath,
            String fileHash
    ) {
        Optional<TestRunSourceFileEntity> existingLink =
                testRunSourceFileRepository
                        .findByRunIdAndApplicationEntityAndFilePath(
                                runId, application, filePath
                        );

        if (existingLink.isPresent()) {

            if (!existingLink.get().getFileHash().equals(fileHash)) {
                throw new IllegalArgumentException(
                        "A different file version is already linked to this test run"
                );
            }

            return;
        }

        TestRunSourceFileEntity sourceFile = new TestRunSourceFileEntity();

        sourceFile.setRunId(runId);
        sourceFile.setApplicationEntity(application);
        sourceFile.setFilePath(filePath);
        sourceFile.setFileHash(fileHash);

        testRunSourceFileRepository.save(sourceFile);
    }
    /**
     *  Retrieves the application by name or throws an exception if it does not exist.
     */
    private ApplicationEntity getApplication(String applicationName) {

        return applicationRepository
                .findByName(applicationName)
                .orElseThrow(() ->
                        new ApplicationNotFoundException(applicationName)
                );
    }

}

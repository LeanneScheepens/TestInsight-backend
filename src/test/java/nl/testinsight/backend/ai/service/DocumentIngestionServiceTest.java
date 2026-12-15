package nl.testinsight.backend.ai.service;

import nl.testinsight.backend.common.repository.ApplicationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.ai.document.Document;
import java.util.List;
import java.nio.file.NoSuchFileException;
import org.springframework.ai.vectorstore.VectorStore;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import static org.mockito.Mockito.verifyNoInteractions;
import nl.testinsight.backend.ai.repository.DocumentIngestionRepository;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.verify;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import nl.testinsight.backend.common.entity.ApplicationEntity;
import java.util.Optional;
import static org.mockito.Mockito.mock;
import org.springframework.mock.web.MockMultipartFile;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipException;
import nl.testinsight.backend.common.exception.ApplicationNotFoundException;
import nl.testinsight.backend.common.exception.ZipLimitExceededException;
import nl.testinsight.backend.ai.repository.TestRunSourceFileRepository;
import nl.testinsight.backend.common.repository.TestResultRepository;
import java.util.UUID;
import nl.testinsight.backend.ai.entity.TestRunSourceFileEntity;
import nl.testinsight.backend.common.entity.ApplicationEntity;
import org.mockito.ArgumentCaptor;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class DocumentIngestionServiceTest {

    @Mock
    private VectorStore vectorStore;
    @Mock
    private DocumentIngestionRepository documentIngestionRepository;
    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private TestRunSourceFileRepository testRunSourceFileRepository;
    @Mock
    private TestResultRepository testResultRepository;
    @Captor
    private ArgumentCaptor<List<Document>> documentCaptor;

    @InjectMocks
    private DocumentIngestionService documentIngestionService;

    @BeforeEach
    void setUp() {
        documentIngestionService = new DocumentIngestionService(
                vectorStore,
                documentIngestionRepository,
                applicationRepository,
                testRunSourceFileRepository,
                testResultRepository
        );
    }

    @Test
    void shouldReadSourceFileContent(@TempDir Path tempDir) throws IOException {
        // Arrange
        Path filePath = tempDir.resolve("LoginService.java");

        String expectedContent = """
                public class LoginService {

                    public boolean login() {
                        return true;
                    }
                }
                """;

        Files.writeString(filePath, expectedContent);

        // Act
        String actualContent =
                documentIngestionService.readSourceFile(filePath);

        // Assert
        assertEquals(expectedContent, actualContent);
    }
    @Test
    void shouldSplitLargeSourceFileIntoMultipleChunksWithMetadata() {
        // Arrange
        String content = """
            public boolean login(String username, String password) {
                return username.equals("admin") && password.equals("test");
            }
            """.repeat(500);

        Path filePath = Path.of("src/main/java/LoginService.java");
        Long applicationId = 1L;
        String expectedFileHash = documentIngestionService.generateFileHash(content);

        // Act
        List<Document> chunks = documentIngestionService
                .splitSourceFile(content, filePath, applicationId, expectedFileHash);
        // Assert
        assertFalse(chunks.isEmpty());
        assertTrue(chunks.size() > 1);

        for (int i = 0; i < chunks.size(); i++) {
            Document chunk = chunks.get(i);
            assertFalse(chunk.getText().isBlank());

            assertEquals("LoginService.java", chunk.getMetadata().get("fileName"));
            assertEquals(filePath.normalize().toString().replace('\\', '/'),
                    chunk.getMetadata().get("filePath"));
            assertEquals(applicationId, chunk.getMetadata().get("applicationId"));
            assertEquals(expectedFileHash, chunk.getMetadata().get("fileHash"));
            assertEquals(i, chunk.getMetadata().get("chunk_index"));
            assertEquals(chunks.size(), chunk.getMetadata().get("total_chunks"));
            assertNotNull(chunk.getMetadata().get("parent_document_id"));
        }
    }
    @Test
    void shouldGenerateSameHashForIdenticalContent() {
        // Arrange
        String content = "public class LoginService {}";

        // Act
        String firstHash = documentIngestionService.generateFileHash(content);
        String secondHash = documentIngestionService.generateFileHash(content);

        // Assert
        assertEquals(firstHash, secondHash);
        assertEquals(64, firstHash.length());
    }
    @Test
    void shouldGenerateDifferentHashForChangedContent() {
        // Arrange
        String originalContent = "public class LoginService {}";
        String modifiedContent = "public class LoginService { private String username; }";

        // Act
        String originalHash = documentIngestionService.generateFileHash(originalContent);
        String modifiedHash = documentIngestionService.generateFileHash(modifiedContent);

        // Assert
        assertNotEquals(originalHash, modifiedHash);
    }
    @Test
    void shouldProcessSourceFileWithMetadata(@TempDir Path tempDir)
            throws IOException {

        // Arrange
        Path filePath = tempDir.resolve("LoginService.java");
        Long applicationId = 1L;

        String content = """
            public boolean login(String username, String password) {
                return username.equals("admin") && password.equals("test");
            }
            """.repeat(500);

        Files.writeString(filePath, content);

        String expectedFileHash =
                documentIngestionService.generateFileHash(content);

        // Act
        List<Document> chunks = documentIngestionService
                .processSourceFile(filePath, applicationId);

        // Assert
        assertTrue(chunks.size() > 1);

        for (int i = 0; i < chunks.size(); i++) {
            Document chunk = chunks.get(i);

            assertFalse(chunk.getText().isBlank());
            assertEquals("LoginService.java", chunk.getMetadata().get("fileName"));
            assertEquals(filePath.normalize().toString().replace('\\', '/'),
                    chunk.getMetadata().get("filePath"));
            assertEquals(applicationId, chunk.getMetadata().get("applicationId"));
            assertEquals(expectedFileHash, chunk.getMetadata().get("fileHash"));
            assertEquals(i, chunk.getMetadata().get("chunk_index"));
            assertEquals(chunks.size(), chunk.getMetadata().get("total_chunks"));
            assertNotNull(chunk.getMetadata().get("parent_document_id"));
        }
    }
    @Test
    void shouldThrowExceptionWhenSourceFileDoesNotExist(@TempDir Path tempDir) {
        // Arrange
        Path filePath = tempDir.resolve("NonExistingFile.java");
        Long applicationId = 1L;

        // Act & Assert
        assertThrows(NoSuchFileException.class, () ->
                documentIngestionService.processSourceFile(filePath, applicationId)
        );
    }
    @Test
    void shouldProcessLoginPageSourceFile() throws IOException {
        // Arrange
        Path filePath = Path.of("src/test/resources/sourcecode/LoginPage.js");
        Long applicationId = 1L;

        // Act
        List<Document> chunks = documentIngestionService
                .processSourceFile(filePath, applicationId);

        // Assert
        assertFalse(chunks.isEmpty());

        System.out.println("Total chunks: " + chunks.size());

        for (Document chunk : chunks) {
            assertFalse(chunk.getText().isBlank());
            assertEquals("LoginPage.js", chunk.getMetadata().get("fileName"));
            assertEquals(applicationId, chunk.getMetadata().get("applicationId"));

            System.out.println("----- CHUNK -----");
            System.out.println("Metadata: " + chunk.getMetadata());
            System.out.println("Content: " + chunk.getText());
        }
    }
    @Test
    void shouldSendProcessedChunksToVectorStore() throws IOException {
        // Arrange
        Path filePath = Path.of("src/test/resources/sourcecode/LoginPage.js");
        Long applicationId = 1L;

        // Act
        documentIngestionService.ingestSourceFile(filePath, applicationId);

        // Assert
        verify(vectorStore).add(documentCaptor.capture());

        List<Document> capturedChunks = documentCaptor.getValue();

        assertFalse(capturedChunks.isEmpty());

        for (Document chunk : capturedChunks) {
            assertFalse(chunk.getText().isBlank());
            assertEquals("LoginPage.js", chunk.getMetadata().get("fileName"));
            assertEquals(applicationId, chunk.getMetadata().get("applicationId"));
            assertNotNull(chunk.getMetadata().get("fileHash"));
        }
    }
    @Test
    void shouldNotStoreChunksWhenSourceFileDoesNotExist(@TempDir Path tempDir) {
        // Arrange
        Path filePath = tempDir.resolve("NonExistingFile.java");
        Long applicationId = 1L;

        // Act & Assert
        assertThrows(NoSuchFileException.class, () ->
                documentIngestionService.ingestSourceFile(filePath, applicationId)
        );

        verifyNoInteractions(vectorStore);
    }
    @Test
    void shouldNotStoreChunksWhenSourceFileIsEmpty(@TempDir Path tempDir)
            throws IOException {

        // Arrange
        Path filePath = tempDir.resolve("EmptyFile.java");
        Long applicationId = 1L;

        Files.createFile(filePath);

        // Act
        documentIngestionService.ingestSourceFile(filePath, applicationId);

        // Assert
        verifyNoInteractions(vectorStore);
    }
    @Test
    void shouldSkipAlreadyProcessedSourceFile() throws IOException {
        // Arrange
        Path filePath = Path.of("src/test/resources/sourcecode/LoginPage.js");
        Long applicationId = 1L;

        String content = Files.readString(filePath);
        String fileHash = documentIngestionService.generateFileHash(content);

        when(documentIngestionRepository.isFileAlreadyProcessed(
                applicationId, documentIngestionService.normalizeFilePath(filePath), fileHash
        )).thenReturn(true);

        // Act
        documentIngestionService.ingestSourceFile(filePath, applicationId);

        // Assert
        verify(documentIngestionRepository).isFileAlreadyProcessed(
                applicationId, documentIngestionService.normalizeFilePath(filePath), fileHash
        );

        verifyNoInteractions(vectorStore);
    }
    @Test
    void shouldProcessModifiedSourceFile(@TempDir Path tempDir)
            throws IOException {

        // Arrange
        Path filePath = tempDir.resolve("LoginService.java");
        Long applicationId = 1L;

        String originalContent = "public class LoginService {}";
        String modifiedContent =
                "public class LoginService { private String username; }";

        String originalHash =
                documentIngestionService.generateFileHash(originalContent);

        String modifiedHash =
                documentIngestionService.generateFileHash(modifiedContent);

        Files.writeString(filePath, modifiedContent);

        when(documentIngestionRepository.isFileAlreadyProcessed(
                applicationId, documentIngestionService.normalizeFilePath(filePath), modifiedHash
        )).thenReturn(false);

        // Act
        documentIngestionService.ingestSourceFile(filePath, applicationId);

        // Assert
        assertNotEquals(originalHash, modifiedHash);

        verify(documentIngestionRepository).isFileAlreadyProcessed(
                applicationId, documentIngestionService.normalizeFilePath(filePath), modifiedHash
        );

        verify(vectorStore).add(documentCaptor.capture());

        List<Document> capturedChunks = documentCaptor.getValue();

        assertFalse(capturedChunks.isEmpty());

        for (Document chunk : capturedChunks) {
            assertEquals(modifiedHash, chunk.getMetadata().get("fileHash"));
        }
    }
    @Test
    void shouldNormalizeFilePath() {
        // Arrange
        Path filePath = Path.of("src/main/java/../java/LoginService.java");

        // Act
        String normalizedPath =
                documentIngestionService.normalizeFilePath(filePath);

        // Assert
        assertEquals("src/main/java/LoginService.java", normalizedPath);
    }
    @Test
    void shouldFindSupportedSourceFilesInDirectoryAndSubdirectories(
            @TempDir Path tempDir) throws IOException {

        // Arrange
        Path pagesDirectory = Files.createDirectory(tempDir.resolve("pages"));
        Path featuresDirectory = Files.createDirectory(tempDir.resolve("features"));

        Path javascriptFile = Files.createFile(
                pagesDirectory.resolve("LoginPage.js")
        );

        Path featureFile = Files.createFile(
                featuresDirectory.resolve("login.feature")
        );

        Path unsupportedFile = Files.createFile(
                tempDir.resolve("README.md")
        );

        // Act
        List<Path> sourceFiles =
                documentIngestionService.findSourceFiles(tempDir);

        // Assert
        assertEquals(2, sourceFiles.size());
        assertTrue(sourceFiles.contains(javascriptFile));
        assertTrue(sourceFiles.contains(featureFile));
        assertFalse(sourceFiles.contains(unsupportedFile));
    }
    @Test
    void shouldIngestAllSupportedFilesFromDirectory(
            @TempDir Path tempDir) throws IOException {

        // Arrange
        Long applicationId = 4L;

        Path pagesDirectory = Files.createDirectory(tempDir.resolve("pages"));
        Path featuresDirectory = Files.createDirectory(tempDir.resolve("features"));

        Files.writeString(
                pagesDirectory.resolve("LoginPage.js"),
                "class LoginPage {}"
        );

        Files.writeString(
                featuresDirectory.resolve("login.feature"),
                "Feature: Parabank Login"
        );

        Files.writeString(
                tempDir.resolve("README.md"),
                "This file should be ignored"
        );

        // Act
        documentIngestionService.ingestSourceDirectory(
                tempDir, applicationId
        );

        // Assert
        verify(vectorStore, times(2)).add(documentCaptor.capture());

        List<List<Document>> capturedDocuments = documentCaptor.getAllValues();

        assertEquals(2, capturedDocuments.size());

        for (List<Document> chunks : capturedDocuments) {
            assertFalse(chunks.isEmpty());

            for (Document chunk : chunks) {
                assertEquals(applicationId,
                        chunk.getMetadata().get("applicationId"));
            }
        }
    }
    @Test
    void shouldFindSupportedSourceFilesInZip() throws IOException {
        // Arrange
        Path zipFilePath = Path.of("src/test/resources/sourcecode.zip");

        // Act
        List<Path> sourceFiles =
                documentIngestionService.findSourceFilesInZip(zipFilePath);

        // Assert
        assertEquals(3, sourceFiles.size());

        assertTrue(sourceFiles.contains(
                Path.of("LoginPage.js")
        ));

        assertTrue(sourceFiles.contains(
                Path.of("login.feature")
        ));

        assertTrue(sourceFiles.contains(
                Path.of("stepDefinitions/LoginStepDefinitions.js")
        ));
    }
    @Test
    void shouldIngestAllSupportedFilesFromZip() throws IOException {
        // Arrange
        Path zipFilePath = Path.of("src/test/resources/sourcecode.zip");
        Long applicationId = 4L;

        // Act
        documentIngestionService.ingestSourceZip(
                zipFilePath, applicationId
        );

        // Assert
        verify(vectorStore, times(3)).add(documentCaptor.capture());

        List<List<Document>> capturedDocuments = documentCaptor.getAllValues();

        assertEquals(3, capturedDocuments.size());

        for (List<Document> chunks : capturedDocuments) {
            assertFalse(chunks.isEmpty());

            for (Document chunk : chunks) {
                assertFalse(chunk.getText().isBlank());
                assertEquals(applicationId,
                        chunk.getMetadata().get("applicationId"));
                assertNotNull(chunk.getMetadata().get("fileName"));
                assertNotNull(chunk.getMetadata().get("filePath"));
                assertNotNull(chunk.getMetadata().get("fileHash"));
            }
        }
    }
    @Test
    void shouldUseSameRelativeFilePathsForDirectoryAndZip() throws IOException {
        // Arrange
        Path directoryPath = Path.of("src/test/resources/sourcecode");
        Path zipFilePath = Path.of("src/test/resources/sourcecode.zip");
        Long applicationId = 4L;

        // Act - Process directory
        documentIngestionService.ingestSourceDirectory(
                directoryPath, applicationId
        );

        verify(vectorStore, times(3)).add(documentCaptor.capture());

        List<String> directoryPaths = documentCaptor.getAllValues().stream()
                .flatMap(List::stream)
                .map(document -> (String) document.getMetadata().get("filePath"))
                .distinct()
                .sorted()
                .toList();

        clearInvocations(vectorStore);

        // Act - Process ZIP
        documentIngestionService.ingestSourceZip(
                zipFilePath, applicationId
        );

        ArgumentCaptor<List<Document>> zipCaptor = ArgumentCaptor.captor();

        verify(vectorStore, times(3)).add(zipCaptor.capture());

        List<String> zipPaths = zipCaptor.getAllValues().stream()
                .flatMap(List::stream)
                .map(document -> (String) document.getMetadata().get("filePath"))
                .distinct()
                .sorted()
                .toList();

        // Assert
        assertEquals(3, directoryPaths.size());
        assertEquals(directoryPaths, zipPaths);
    }
    @Test
    void shouldRejectOversizedFileInZip(@TempDir Path tempDir)
            throws IOException {

        // Arrange
        Path zipFilePath = tempDir.resolve("oversized.zip");
        Long applicationId = 4L;

        try (ZipOutputStream zipOutputStream =
                     new ZipOutputStream(Files.newOutputStream(zipFilePath))) {

            zipOutputStream.putNextEntry(new ZipEntry("LargeFile.js"));

            byte[] content = new byte[1024 * 1024 + 1];

            zipOutputStream.write(content);
            zipOutputStream.closeEntry();
        }

        // Act & Assert
        ZipLimitExceededException exception = assertThrows(
                ZipLimitExceededException.class,
                () -> documentIngestionService.ingestSourceZip(
                        zipFilePath, applicationId
                )
        );

        assertTrue(exception.getMessage().contains(
                "File exceeds maximum size"
        ));

        verifyNoInteractions(vectorStore);
    }
    @Test
    void shouldRejectZipExceedingMaximumTotalSize(@TempDir Path tempDir)
            throws IOException {

        // Arrange
        Path zipFilePath = tempDir.resolve("oversizedTotal.zip");
        Long applicationId = 4L;

        try (ZipOutputStream zipOutputStream =
                     new ZipOutputStream(Files.newOutputStream(zipFilePath))) {

            byte[] content = new byte[1024 * 1024];

            for (int i = 0; i < 10; i++) {
                zipOutputStream.putNextEntry(
                        new ZipEntry("File" + i + ".js")
                );

                zipOutputStream.write(content);
                zipOutputStream.closeEntry();
            }

            zipOutputStream.putNextEntry(new ZipEntry("ExtraFile.js"));
            zipOutputStream.write(new byte[1]);
            zipOutputStream.closeEntry();
        }

        when(documentIngestionRepository.isFileAlreadyProcessed(
                eq(applicationId), anyString(), anyString()
        )).thenReturn(true);

        // Act & Assert
        ZipLimitExceededException exception = assertThrows(
                ZipLimitExceededException.class,
                () -> documentIngestionService.ingestSourceZip(
                        zipFilePath, applicationId
                )
        );

        assertTrue(exception.getMessage().contains(
                "ZIP exceeds maximum extracted size"
        ));

        verify(documentIngestionRepository, times(10))
                .isFileAlreadyProcessed(
                        eq(applicationId), anyString(), anyString()
                );

        verifyNoInteractions(vectorStore);
    }
    @Test
    void shouldRejectZipContainingTooManyEntries(@TempDir Path tempDir)
            throws IOException {

        // Arrange
        Path zipFilePath = tempDir.resolve("tooManyEntries.zip");
        Long applicationId = 4L;

        try (ZipOutputStream zipOutputStream =
                     new ZipOutputStream(Files.newOutputStream(zipFilePath))) {

            for (int i = 0; i < 1001; i++) {
                zipOutputStream.putNextEntry(
                        new ZipEntry("File" + i + ".js")
                );

                zipOutputStream.closeEntry();
            }
        }

        // Act & Assert
        ZipLimitExceededException exception = assertThrows(
                ZipLimitExceededException.class,
                () -> documentIngestionService.ingestSourceZip(
                        zipFilePath, applicationId
                )
        );

        assertTrue(exception.getMessage().contains(
                "ZIP contains too many entries"
        ));

        verifyNoInteractions(vectorStore);
        verifyNoInteractions(documentIngestionRepository);
    }
    @Test
    void shouldRejectZipContainingInvalidFilePath(@TempDir Path tempDir)
            throws IOException {

        // Arrange
        Path zipFilePath = tempDir.resolve("invalidPath.zip");
        Long applicationId = 4L;

        try (ZipOutputStream zipOutputStream =
                     new ZipOutputStream(Files.newOutputStream(zipFilePath))) {

            zipOutputStream.putNextEntry(
                    new ZipEntry("../InvalidFile.js")
            );

            zipOutputStream.closeEntry();
        }

        // Act & Assert
        ZipException exception = assertThrows(ZipException.class, () ->
                documentIngestionService.ingestSourceZip(
                        zipFilePath, applicationId
                )
        );

        assertTrue(exception.getMessage().contains(
                "Invalid ZIP entry"
        ));

        verifyNoInteractions(vectorStore);
        verifyNoInteractions(documentIngestionRepository);
    }
    @Test
    void shouldReturnApplicationIdWhenApplicationExists() {
        // Arrange
        String applicationName = "ParaBank";

        ApplicationEntity application = mock(ApplicationEntity.class);

        when(application.getId()).thenReturn(4);

        when(applicationRepository.findByName(applicationName))
                .thenReturn(Optional.of(application));

        // Act
        Long applicationId =
                documentIngestionService.getApplicationId(applicationName);

        // Assert
        assertEquals(4L, applicationId);

        verify(applicationRepository).findByName(applicationName);
    }
    @Test
    void shouldThrowExceptionWhenApplicationDoesNotExist() {
        // Arrange
        String applicationName = "UnknownApplication";

        when(applicationRepository.findByName(applicationName))
                .thenReturn(Optional.empty());

        // Act & Assert
        ApplicationNotFoundException exception = assertThrows(
                ApplicationNotFoundException.class,
                () -> documentIngestionService.getApplicationId(applicationName)
        );

        assertEquals("Application not found: UnknownApplication",
                exception.getMessage());

        verify(applicationRepository).findByName(applicationName);
    }
    @Test
    void shouldImportSourceCodeFromUploadedZip() throws IOException {
        // Arrange
        String applicationName = "ParaBank";
        UUID runId = UUID.randomUUID();

        ApplicationEntity application = mock(ApplicationEntity.class);

        when(application.getId()).thenReturn(4);

        when(applicationRepository.findByName(applicationName))
                .thenReturn(Optional.of(application));

        when(testResultRepository.existsByRunIdAndApplicationId(
                runId, 4
        )).thenReturn(true);

        Path zipFilePath = Path.of("src/test/resources/sourcecode.zip");

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "sourcecode.zip",
                "application/zip",
                Files.readAllBytes(zipFilePath)
        );

        // Act
        documentIngestionService.importSourceCode(
                applicationName, file, runId
        );

        // Assert
        verify(applicationRepository).findByName(applicationName);

        verify(testResultRepository)
                .existsByRunIdAndApplicationId(runId, 4);

        verify(vectorStore, times(3)).add(documentCaptor.capture());

        List<List<Document>> capturedDocuments = documentCaptor.getAllValues();

        assertEquals(3, capturedDocuments.size());

        for (List<Document> chunks : capturedDocuments) {
            assertFalse(chunks.isEmpty());

            for (Document chunk : chunks) {
                assertEquals(4L, chunk.getMetadata().get("applicationId"));
                assertNotNull(chunk.getMetadata().get("fileName"));
                assertNotNull(chunk.getMetadata().get("fileHash"));
            }
        }

        // Verify that all three files are linked to the correct test run.
        ArgumentCaptor<TestRunSourceFileEntity> linkCaptor =
                ArgumentCaptor.forClass(TestRunSourceFileEntity.class);

        verify(testRunSourceFileRepository, times(3))
                .save(linkCaptor.capture());

        for (TestRunSourceFileEntity link : linkCaptor.getAllValues()) {
            assertEquals(runId, link.getRunId());
            assertEquals(application, link.getApplicationEntity());
            assertNotNull(link.getFilePath());
            assertNotNull(link.getFileHash());
        }
    }
    @Test
    void shouldRejectEmptyUploadedFile() {
        // Arrange
        String applicationName = "ParaBank";
        UUID runId = UUID.randomUUID();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "sourcecode.zip",
                "application/zip",
                new byte[0]
        );

        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> documentIngestionService.importSourceCode(
                        applicationName, file, runId
                )
        );

        assertEquals("Uploaded file is empty", exception.getMessage());

        verifyNoInteractions(applicationRepository);
        verifyNoInteractions(documentIngestionRepository);
        verifyNoInteractions(vectorStore);
        verifyNoInteractions(testResultRepository);
        verifyNoInteractions(testRunSourceFileRepository);
    }
    @Test
    void shouldRejectInvalidZipFile() {
        // Arrange
        String applicationName = "ParaBank";
        UUID runId = UUID.randomUUID();

        ApplicationEntity application = mock(ApplicationEntity.class);

        when(application.getId()).thenReturn(4);

        when(applicationRepository.findByName(applicationName))
                .thenReturn(Optional.of(application));

        when(testResultRepository.existsByRunIdAndApplicationId(
                runId, 4
        )).thenReturn(true);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "sourcecode.zip",
                "application/zip",
                "This is not a valid ZIP file".getBytes(StandardCharsets.UTF_8)
        );

        // Act & Assert
        assertThrows(ZipException.class, () ->
                documentIngestionService.importSourceCode(
                        applicationName, file, runId
                )
        );

        verify(applicationRepository).findByName(applicationName);

        verify(testResultRepository)
                .existsByRunIdAndApplicationId(runId, 4);

        verifyNoInteractions(documentIngestionRepository);
        verifyNoInteractions(vectorStore);
        verifyNoInteractions(testRunSourceFileRepository);
    }
    @Test
    void shouldAcceptTestRunBelongingToApplication() {

        UUID runId = UUID.randomUUID();
        Integer applicationId = 4;

        when(testResultRepository.existsByRunIdAndApplicationId(
                runId, applicationId
        )).thenReturn(true);

        assertDoesNotThrow(() ->
                documentIngestionService.validateTestRun(runId, applicationId)
        );

        verify(testResultRepository)
                .existsByRunIdAndApplicationId(runId, applicationId);
    }
    @Test
    void shouldRejectTestRunNotBelongingToApplication() {

        UUID runId = UUID.randomUUID();
        Integer applicationId = 4;

        when(testResultRepository.existsByRunIdAndApplicationId(
                runId, applicationId
        )).thenReturn(false);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> documentIngestionService.validateTestRun(
                        runId, applicationId
                )
        );

        assertEquals(
                "Test run not found for the specified application",
                exception.getMessage()
        );
    }
    @Test
    void shouldRejectMissingRunId() {

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> documentIngestionService.validateTestRun(null, 4)
        );

        assertEquals("Run ID is required", exception.getMessage());

        verifyNoInteractions(testResultRepository);
    }
    @Test
    void shouldLinkSourceFileToTestRun() {

        UUID runId = UUID.randomUUID();
        ApplicationEntity application = new ApplicationEntity();
        String filePath = "pages/LoginPage.js";
        String fileHash = "abc123";

        when(testRunSourceFileRepository
                .findByRunIdAndApplicationEntityAndFilePath(
                        runId, application, filePath
                )).thenReturn(Optional.empty());

        documentIngestionService.linkSourceFileToTestRun(
                runId, application, filePath, fileHash
        );

        ArgumentCaptor<TestRunSourceFileEntity> captor =
                ArgumentCaptor.forClass(TestRunSourceFileEntity.class);

        verify(testRunSourceFileRepository).save(captor.capture());

        TestRunSourceFileEntity savedFile = captor.getValue();

        assertEquals(runId, savedFile.getRunId());
        assertEquals(application, savedFile.getApplicationEntity());
        assertEquals(filePath, savedFile.getFilePath());
        assertEquals(fileHash, savedFile.getFileHash());
    }
    @Test
    void shouldSkipExistingSourceFileLink() {

        UUID runId = UUID.randomUUID();
        ApplicationEntity application = new ApplicationEntity();
        String filePath = "pages/LoginPage.js";
        String fileHash = "abc123";

        TestRunSourceFileEntity existingLink =
                new TestRunSourceFileEntity();

        existingLink.setFileHash(fileHash);

        when(testRunSourceFileRepository
                .findByRunIdAndApplicationEntityAndFilePath(
                        runId, application, filePath
                )).thenReturn(Optional.of(existingLink));

        documentIngestionService.linkSourceFileToTestRun(
                runId, application, filePath, fileHash
        );

        verify(testRunSourceFileRepository, never()).save(any());
    }
    @Test
    void shouldRejectDifferentFileVersionForSameTestRun() {

        UUID runId = UUID.randomUUID();
        ApplicationEntity application = new ApplicationEntity();
        String filePath = "pages/LoginPage.js";

        TestRunSourceFileEntity existingLink =
                new TestRunSourceFileEntity();

        existingLink.setFileHash("abc123");

        when(testRunSourceFileRepository
                .findByRunIdAndApplicationEntityAndFilePath(
                        runId, application, filePath
                )).thenReturn(Optional.of(existingLink));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> documentIngestionService.linkSourceFileToTestRun(
                        runId, application, filePath, "xyz789"
                )
        );

        assertEquals(
                "A different file version is already linked to this test run",
                exception.getMessage()
        );

        verify(testRunSourceFileRepository, never()).save(any());
    }
    @Test
    void shouldLinkAlreadyProcessedFilesToNewTestRunWithoutGeneratingEmbeddings()
            throws IOException {

        // Arrange
        String applicationName = "ParaBank";
        UUID runId = UUID.randomUUID();

        ApplicationEntity application = mock(ApplicationEntity.class);

        when(application.getId()).thenReturn(4);

        when(applicationRepository.findByName(applicationName))
                .thenReturn(Optional.of(application));

        when(testResultRepository.existsByRunIdAndApplicationId(
                runId, 4
        )).thenReturn(true);

        // Simulate that all file versions already exist in the vector store.
        when(documentIngestionRepository.isFileAlreadyProcessed(
                eq(4L), anyString(), anyString()
        )).thenReturn(true);

        // Simulate that the files are not yet linked to this test run.
        when(testRunSourceFileRepository
                .findByRunIdAndApplicationEntityAndFilePath(
                        eq(runId), eq(application), anyString()
                )).thenReturn(Optional.empty());

        Path zipFilePath = Path.of("src/test/resources/sourcecode.zip");

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "sourcecode.zip",
                "application/zip",
                Files.readAllBytes(zipFilePath)
        );

        // Act
        documentIngestionService.importSourceCode(
                applicationName, file, runId
        );

        // Assert

        // No new embeddings should be generated.
        verifyNoInteractions(vectorStore);

        // All three files should be linked to the new test run.
        ArgumentCaptor<TestRunSourceFileEntity> linkCaptor =
                ArgumentCaptor.forClass(TestRunSourceFileEntity.class);

        verify(testRunSourceFileRepository, times(3))
                .save(linkCaptor.capture());

        for (TestRunSourceFileEntity link : linkCaptor.getAllValues()) {
            assertEquals(runId, link.getRunId());
            assertEquals(application, link.getApplicationEntity());
            assertNotNull(link.getFilePath());
            assertNotNull(link.getFileHash());
        }
    }
}
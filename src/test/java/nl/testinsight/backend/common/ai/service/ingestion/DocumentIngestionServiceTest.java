package nl.testinsight.backend.common.ai.service.ingestion;

import nl.testinsight.backend.common.ai.entity.TestRunSourceFileEntity;
import nl.testinsight.backend.common.ai.repository.DocumentIngestionRepository;
import nl.testinsight.backend.common.ai.repository.TestRunSourceFileRepository;
import nl.testinsight.backend.common.ai.service.TestRunSourceFileService;
import nl.testinsight.backend.common.core.entity.ApplicationEntity;
import nl.testinsight.backend.common.core.repository.ApplicationRepository;
import nl.testinsight.backend.common.core.repository.TestResultRepository;
import nl.testinsight.backend.common.core.service.ApplicationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Exercises the ingestion workflow with real file, ZIP, hashing and chunking
 * services. Repository calls and source file version storage are mocked
 * to keep the tests independent of PostgreSQL.
 */
@ExtendWith(MockitoExtension.class)
class DocumentIngestionServiceTest {

    private static final String APPLICATION_NAME = "ParaBank";
    private static final long APPLICATION_ID = 4L;

    private static final Map<String, String> SOURCES = Map.of(
            "LoginPage.js",
            "class LoginPage { async open() { await this.page.goto('/login'); } }",
            "login.feature",
            "Feature: Login\n  Scenario: Sign in\n    Given I open the login page",
            "stepDefinitions/LoginStepDefinitions.js",
            "Given('I open the login page', async () => loginPage.open());"
    );

    @TempDir
    private Path tempDir;

    private final UUID runId = UUID.randomUUID();

    @Mock
    private DocumentIngestionRepository documentIngestionRepository;

    @Mock
    private ApplicationRepository applicationRepository;

    @Mock
    private TestRunSourceFileRepository testRunSourceFileRepository;

    @Mock
    private TestResultRepository testResultRepository;

    @Mock
    private SourceFileVersionService sourceFileVersionService;

    @Captor
    private ArgumentCaptor<List<Document>> documentCaptor;

    private final SourceFileService sourceFileService =
            new SourceFileService(Set.of(".java", ".js", ".feature"));

    private final FileHashService fileHashService =
            new FileHashService();

    private DocumentIngestionService documentIngestionService;

    @BeforeEach
    void setUp() {
        documentIngestionService = new DocumentIngestionService(
                documentIngestionRepository,
                sourceFileService,
                fileHashService,
                new DocumentChunkingService(sourceFileService),
                new ZipFileService(
                        sourceFileService,
                        1024 * 1024,
                        10 * 1024 * 1024,
                        1000
                ),
                new TestRunSourceFileService(
                        testRunSourceFileRepository,
                        testResultRepository
                ),
                new ApplicationService(applicationRepository),
                sourceFileVersionService
        );
    }

    @Test
    void shouldImportSourceCodeFromUploadedZip() throws IOException {
        // Arrange
        ApplicationEntity application = givenValidTestRun();
        MockMultipartFile file = sourceUpload();

        // Act
        documentIngestionService.importSourceCode(
                APPLICATION_NAME, file, runId
        );

        // Assert
        verify(applicationRepository).findByName(APPLICATION_NAME);

        verify(testResultRepository)
                .existsByRunIdAndApplicationId(runId, 4);

        assertSavedFiles(SOURCES.keySet());
        assertSavedSourceFileVersions(application);
        assertLinkedFiles(application);
    }

    @Test
    void shouldRejectEmptyUploadedFile() {
        // Arrange
        MockMultipartFile file = upload(new byte[0]);

        // Act
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> documentIngestionService.importSourceCode(
                        APPLICATION_NAME, file, runId
                )
        );

        // Assert
        assertEquals(
                "Uploaded file is empty",
                exception.getMessage()
        );

        verifyNoInteractions(
                applicationRepository,
                documentIngestionRepository,
                testResultRepository,
                testRunSourceFileRepository,
                sourceFileVersionService
        );
    }

    @Test
    void shouldRejectInvalidZipFile() {
        // Arrange
        givenValidTestRun();

        MockMultipartFile file = upload(
                "Invalid archive".getBytes(StandardCharsets.UTF_8)
        );

        // Act
        assertThrows(
                ZipException.class,
                () -> documentIngestionService.importSourceCode(
                        APPLICATION_NAME, file, runId
                )
        );

        // Assert
        verify(applicationRepository).findByName(APPLICATION_NAME);

        verify(testResultRepository)
                .existsByRunIdAndApplicationId(runId, 4);

        verifyNoInteractions(
                documentIngestionRepository,
                testRunSourceFileRepository,
                sourceFileVersionService
        );
    }

    @Test
    void shouldLinkAlreadyProcessedFilesToNewTestRunWithoutGeneratingEmbeddings()
            throws IOException {

        // Arrange
        ApplicationEntity application = givenValidTestRun();

        SOURCES.keySet().forEach(this::givenProcessedFile);

        MockMultipartFile file = sourceUpload();

        // Act
        documentIngestionService.importSourceCode(
                APPLICATION_NAME, file, runId
        );

        // Assert
        verify(documentIngestionRepository, never())
                .saveChunks(any());

        assertSavedSourceFileVersions(application);
        assertLinkedFiles(application);
    }

    @Test
    void shouldStopBeforeProcessingFilesWhenTestRunIsInvalid()
            throws IOException {

        // Arrange
        givenApplication();

        MockMultipartFile file = sourceUpload();

        when(testResultRepository.existsByRunIdAndApplicationId(runId, 4))
                .thenReturn(false);

        // Act
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> documentIngestionService.importSourceCode(
                        APPLICATION_NAME, file, runId
                )
        );

        // Assert
        assertEquals(
                "Test run not found for the specified application",
                exception.getMessage()
        );

        verifyNoInteractions(
                documentIngestionRepository,
                testRunSourceFileRepository,
                sourceFileVersionService
        );
    }

    private ApplicationEntity givenApplication() {
        ApplicationEntity application = mock(ApplicationEntity.class);

        when(application.getId()).thenReturn(4);

        when(applicationRepository.findByName(APPLICATION_NAME))
                .thenReturn(Optional.of(application));

        return application;
    }

    private ApplicationEntity givenValidTestRun() {
        ApplicationEntity application = givenApplication();

        when(testResultRepository.existsByRunIdAndApplicationId(runId, 4))
                .thenReturn(true);

        return application;
    }

    private void givenProcessedFile(String path) {
        String hash = fileHashService.generateFileHash(
                SOURCES.get(path)
        );

        when(documentIngestionRepository.isFileAlreadyProcessed(
                APPLICATION_ID, path, hash
        )).thenReturn(true);
    }

    private Path createSourceZip() throws IOException {
        Path archive = tempDir.resolve("sourcecode.zip");

        try (ZipOutputStream zip =
                     new ZipOutputStream(Files.newOutputStream(archive))) {

            for (var entry : SOURCES.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));

                zip.write(
                        entry.getValue().getBytes(StandardCharsets.UTF_8)
                );

                zip.closeEntry();
            }

            zip.putNextEntry(new ZipEntry("README.md"));

            zip.write(
                    "Ignore this file".getBytes(StandardCharsets.UTF_8)
            );

            zip.closeEntry();
        }

        return archive;
    }

    private MockMultipartFile sourceUpload() throws IOException {
        return upload(Files.readAllBytes(createSourceZip()));
    }

    private MockMultipartFile upload(byte[] bytes) {
        return new MockMultipartFile(
                "file",
                "sourcecode.zip",
                "application/zip",
                bytes
        );
    }

    private void assertSavedFiles(Set<String> expectedPaths) {
        verify(documentIngestionRepository, times(expectedPaths.size()))
                .saveChunks(documentCaptor.capture());

        assertBatches(
                documentCaptor.getAllValues(),
                expectedPaths
        );
    }

    private void assertBatches(
            List<List<Document>> batches,
            Set<String> expectedPaths
    ) {
        Set<String> actualPaths = new HashSet<>();

        for (List<Document> chunks : batches) {

            assertFalse(chunks.isEmpty());

            String path = (String) chunks.get(0)
                    .getMetadata().get("filePath");

            assertTrue(
                    expectedPaths.contains(path),
                    "Unexpected file: " + path
            );

            assertTrue(
                    actualPaths.add(path),
                    "Duplicate batch: " + path
            );

            String expectedHash = fileHashService.generateFileHash(
                    SOURCES.get(path)
            );

            for (Document chunk : chunks) {
                assertFalse(chunk.getText().isBlank());

                var metadata = chunk.getMetadata();

                assertEquals(path, metadata.get("filePath"));

                assertEquals(
                        Path.of(path).getFileName().toString(),
                        metadata.get("fileName")
                );

                assertEquals(
                        APPLICATION_ID,
                        metadata.get("applicationId")
                );

                assertEquals(
                        expectedHash,
                        metadata.get("fileHash")
                );

                assertFalse(metadata.containsKey("runId"));
            }
        }

        assertEquals(expectedPaths, actualPaths);
    }

    private void assertSavedSourceFileVersions(
            ApplicationEntity application
    ) {
        for (var entry : SOURCES.entrySet()) {

            String path = entry.getKey();
            String content = entry.getValue();

            String expectedHash =
                    fileHashService.generateFileHash(content);

            verify(sourceFileVersionService).saveSourceFileVersion(
                    application,
                    path,
                    expectedHash,
                    content
            );
        }

        verifyNoMoreInteractions(sourceFileVersionService);
    }

    private void assertLinkedFiles(ApplicationEntity application) {

        ArgumentCaptor<TestRunSourceFileEntity> captor =
                ArgumentCaptor.forClass(TestRunSourceFileEntity.class);

        verify(testRunSourceFileRepository, times(SOURCES.size()))
                .save(captor.capture());

        Set<String> linkedPaths = new HashSet<>();

        for (TestRunSourceFileEntity link : captor.getAllValues()) {

            String path = link.getFilePath();

            assertEquals(runId, link.getRunId());

            assertEquals(
                    application,
                    link.getApplicationEntity()
            );

            assertTrue(
                    SOURCES.containsKey(path),
                    "Unexpected link: " + path
            );

            assertEquals(
                    fileHashService.generateFileHash(SOURCES.get(path)),
                    link.getFileHash()
            );

            linkedPaths.add(path);
        }

        assertEquals(SOURCES.keySet(), linkedPaths);
    }
}
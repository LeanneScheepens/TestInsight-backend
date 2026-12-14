package nl.testinsight.backend.ai.service;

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
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;

import static org.mockito.Mockito.verify;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class DocumentIngestionServiceTest {

    @Mock
    private VectorStore vectorStore;
    @Mock
    private DocumentIngestionRepository documentIngestionRepository;
    @Captor
    private ArgumentCaptor<List<Document>> documentCaptor;

    @InjectMocks
    private DocumentIngestionService documentIngestionService;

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
}
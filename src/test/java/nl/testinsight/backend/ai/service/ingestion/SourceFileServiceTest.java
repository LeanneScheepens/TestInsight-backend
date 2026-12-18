package nl.testinsight.backend.ai.service.ingestion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SourceFileServiceTest {

    private final SourceFileService sourceFileService = new SourceFileService(Set.of(".java", ".js", ".feature"));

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
                sourceFileService.readSourceFile(filePath);

        // Assert
        assertEquals(expectedContent, actualContent);
    }

    @Test
    void shouldNormalizeFilePath() {
        // Arrange
        Path filePath = Path.of("src/main/java/../java/LoginService.java");

        // Act
        String normalizedPath =
                sourceFileService.normalizeFilePath(filePath);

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
                sourceFileService.findSourceFiles(tempDir);

        // Assert
        assertEquals(2, sourceFiles.size());
        assertTrue(sourceFiles.contains(javascriptFile));
        assertTrue(sourceFiles.contains(featureFile));
        assertFalse(sourceFiles.contains(unsupportedFile));
    }
}
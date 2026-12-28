package nl.testinsight.backend.common.ai.service.ingestion;

import nl.testinsight.backend.common.ai.service.ingestion.SourceFileService;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SourceFileServiceTest {

    private final SourceFileService sourceFileService =
            new SourceFileService(Set.of(".java", ".js", ".feature"));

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
    void shouldAcceptSupportedSourceFiles() {
        // Arrange
        Path javascriptFile = Path.of("pages/LoginPage.js");
        Path featureFile = Path.of("features/login.feature");
        Path javaFile = Path.of("LoginService.java");

        // Act & Assert
        assertTrue(sourceFileService.isSupportedSourceFile(javascriptFile));
        assertTrue(sourceFileService.isSupportedSourceFile(featureFile));
        assertTrue(sourceFileService.isSupportedSourceFile(javaFile));
    }

    @Test
    void shouldRejectUnsupportedSourceFiles() {
        // Arrange
        Path unsupportedFile = Path.of("README.md");

        // Act
        boolean supported =
                sourceFileService.isSupportedSourceFile(unsupportedFile);

        // Assert
        assertFalse(supported);
    }

    @Test
    void shouldAcceptUppercaseFileExtensions() {
        // Arrange
        Path filePath = Path.of("pages/LoginPage.JS");

        // Act
        boolean supported =
                sourceFileService.isSupportedSourceFile(filePath);

        // Assert
        assertTrue(supported);
    }
}
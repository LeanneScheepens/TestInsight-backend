package nl.testinsight.backend.ai.service.ingestion;

import nl.testinsight.backend.common.exception.ZipLimitExceededException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZipFileServiceTest {

    private final ZipFileService zipFileService =
            new ZipFileService(new SourceFileService(Set.of(".java", ".js", ".feature")));

    @Test
    void shouldFindSupportedSourceFilesInZip() throws IOException {
        // Arrange
        Path zipFilePath = Path.of("src/test/resources/sourcecode.zip");

        // Act
        List<Path> sourceFiles =
                zipFileService.findSourceFilesInZip(zipFilePath);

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
    void shouldRejectOversizedFileInZip(@TempDir Path tempDir)
            throws IOException {

        // Arrange
        Path zipFilePath = tempDir.resolve("oversized.zip");
        List<Path> processedPaths = new ArrayList<>();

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
                () -> zipFileService.processSourceZip(
                        zipFilePath, (path, content) -> processedPaths.add(path)
                )
        );

        assertTrue(exception.getMessage().contains(
                "File exceeds maximum size"
        ));

        assertTrue(processedPaths.isEmpty());
    }

    @Test
    void shouldRejectZipExceedingMaximumTotalSize(@TempDir Path tempDir)
            throws IOException {

        // Arrange
        Path zipFilePath = tempDir.resolve("oversizedTotal.zip");
        List<Path> processedPaths = new ArrayList<>();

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

        // Act & Assert
        ZipLimitExceededException exception = assertThrows(
                ZipLimitExceededException.class,
                () -> zipFileService.processSourceZip(
                        zipFilePath, (path, content) -> processedPaths.add(path)
                )
        );

        assertTrue(exception.getMessage().contains(
                "ZIP exceeds maximum extracted size"
        ));

        assertEquals(10, processedPaths.size());
        for (int i = 0; i < 10; i++) {
            assertEquals(Path.of("File" + i + ".js"), processedPaths.get(i));
        }
    }

    @Test
    void shouldRejectZipContainingTooManyEntries(@TempDir Path tempDir)
            throws IOException {

        // Arrange
        Path zipFilePath = tempDir.resolve("tooManyEntries.zip");
        List<Path> processedPaths = new ArrayList<>();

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
                () -> zipFileService.processSourceZip(
                        zipFilePath, (path, content) -> processedPaths.add(path)
                )
        );

        assertTrue(exception.getMessage().contains(
                "ZIP contains too many entries"
        ));

        assertTrue(processedPaths.isEmpty());
    }

    @Test
    void shouldRejectZipContainingInvalidFilePath(@TempDir Path tempDir)
            throws IOException {

        // Arrange
        Path zipFilePath = tempDir.resolve("invalidPath.zip");
        List<Path> processedPaths = new ArrayList<>();

        try (ZipOutputStream zipOutputStream =
                     new ZipOutputStream(Files.newOutputStream(zipFilePath))) {

            zipOutputStream.putNextEntry(
                    new ZipEntry("../InvalidFile.js")
            );

            zipOutputStream.closeEntry();
        }

        // Act & Assert
        ZipException exception = assertThrows(ZipException.class, () ->
                zipFileService.processSourceZip(
                        zipFilePath, (path, content) -> processedPaths.add(path)
                )
        );

        assertTrue(exception.getMessage().contains(
                "Invalid ZIP entry"
        ));

        assertTrue(processedPaths.isEmpty());
    }
}

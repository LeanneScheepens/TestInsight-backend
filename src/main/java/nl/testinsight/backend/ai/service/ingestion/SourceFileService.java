package nl.testinsight.backend.ai.service.ingestion;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Handles source file operations, including reading files,
 * finding supported source files and normalizing file paths.
 */
@Service
public class SourceFileService {

    private final Set<String> supportedExtensions;

    public SourceFileService(
            @Value("${testinsight.ingestion.supported-extensions}")
            Set<String> supportedExtensions
    ) {
        this.supportedExtensions = Set.copyOf(supportedExtensions);
    }

    /**
     * Reads the content of a source file.
     */
    public String readSourceFile(Path filePath) throws IOException {
        return Files.readString(filePath);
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
     * Checks whether the file has a supported source file extension.
     */
    public boolean isSupportedSourceFile(Path filePath) {
        String fileName = filePath.getFileName().toString();

        return supportedExtensions.stream()
                .anyMatch(fileName::endsWith);
    }

    /**
     * Uses forward slashes so Windows and Unix paths match the same metadata format.
     */
    public String normalizeFilePath(Path filePath) {
        return filePath.normalize()
                .toString()
                .replace('\\', '/');
    }
}
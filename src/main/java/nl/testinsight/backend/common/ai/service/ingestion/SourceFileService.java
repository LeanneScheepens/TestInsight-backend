package nl.testinsight.backend.common.ai.service.ingestion;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Determines whether source files are supported and normalizes
 * file paths to ensure consistent metadata across platforms.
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
     * Checks whether the file has a supported source file extension.
     */
    public boolean isSupportedSourceFile(Path filePath) {
        String fileName = filePath.getFileName().toString().toLowerCase(Locale.ROOT);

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
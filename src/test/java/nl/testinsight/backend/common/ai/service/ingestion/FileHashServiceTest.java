package nl.testinsight.backend.common.ai.service.ingestion;

import nl.testinsight.backend.common.ai.service.ingestion.FileHashService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class FileHashServiceTest {

    private final FileHashService fileHashService = new FileHashService();

    @Test
    void shouldGenerateSameHashForIdenticalContent() {
        // Arrange
        String content = "public class LoginService {}";

        // Act
        String firstHash = fileHashService.generateFileHash(content);
        String secondHash = fileHashService.generateFileHash(content);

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
        String originalHash = fileHashService.generateFileHash(originalContent);
        String modifiedHash = fileHashService.generateFileHash(modifiedContent);

        // Assert
        assertNotEquals(originalHash, modifiedHash);
    }
}

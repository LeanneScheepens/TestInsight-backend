package nl.testinsight.backend.common.ai.service.ingestion;

import nl.testinsight.backend.common.ai.service.ingestion.DocumentChunkingService;
import nl.testinsight.backend.common.ai.service.ingestion.SourceFileService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentChunkingServiceTest {

    private final DocumentChunkingService documentChunkingService =
            new DocumentChunkingService(
                    new SourceFileService(Set.of(".java", ".js", ".feature"))
            );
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
        String expectedFileHash = "test-file-hash";

        // Act
        List<Document> chunks = documentChunkingService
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
            assertFalse(chunk.getMetadata().containsKey("runId"));
        }
    }
}

package nl.testinsight.backend.common.ai.service.ingestion;

import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Splits source code into smaller chunks and attaches metadata
 * to identify the corresponding source file version.
 */
@Service
public class DocumentChunkingService {

    private final SourceFileService sourceFileService;
    private final TokenTextSplitter splitter;

    public DocumentChunkingService(SourceFileService sourceFileService) {
        this.sourceFileService = sourceFileService;
        this.splitter = TokenTextSplitter.builder().build();
    }

    /**
     * Splits source code into chunks and attaches the file version to each chunk.
     */
    public List<Document> splitSourceFile(
            String content,
            Path filePath,
            Long applicationId,
            String fileHash
    ) {
        // Keep the run ID out of the metadata so other runs can reuse these chunks
        Map<String, Object> metadata = Map.of(
                "fileName", filePath.getFileName().toString(),
                "filePath", sourceFileService.normalizeFilePath(filePath),
                "applicationId", applicationId,
                "fileHash", fileHash
        );

        Document document = new Document(content, metadata);

        return splitter.apply(List.of(document));
    }
}
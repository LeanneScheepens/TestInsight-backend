package nl.testinsight.backend.ai.service;

import org.springframework.stereotype.Service;
import java.util.Map;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.ai.vectorstore.VectorStore;
import nl.testinsight.backend.ai.repository.DocumentIngestionRepository;
import java.util.stream.Stream;



@Service
public class DocumentIngestionService {

    private final VectorStore vectorStore;
    private final DocumentIngestionRepository documentIngestionRepository;

    public DocumentIngestionService(
            VectorStore vectorStore,
            DocumentIngestionRepository documentIngestionRepository) {

        this.vectorStore = vectorStore;
        this.documentIngestionRepository = documentIngestionRepository;
    }

    public String readSourceFile(Path filePath) throws IOException {
        return Files.readString(filePath);
    }
    public List<Document> splitSourceFile(String content, Path filePath,
                                          Long applicationId, String fileHash) {

        Map<String, Object> metadata = Map.of(
                "fileName", filePath.getFileName().toString(),
                "filePath", normalizeFilePath(filePath),
                "applicationId", applicationId,
                "fileHash", fileHash
        );

        Document document = new Document(content, metadata);

        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .build();

        return splitter.apply(List.of(document));
    }
    public String generateFileHash(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    content.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
    public List<Document> processSourceFile(Path filePath, Long applicationId)
            throws IOException {

        String content = readSourceFile(filePath);
        String fileHash = generateFileHash(content);

        return splitSourceFile(content, filePath, applicationId, fileHash);
    }
    public void ingestSourceFile(Path filePath, Long applicationId)
            throws IOException {

        String content = readSourceFile(filePath);
        String fileHash = generateFileHash(content);

        boolean alreadyProcessed =
                documentIngestionRepository.isFileAlreadyProcessed(
                        applicationId,
                        normalizeFilePath(filePath),
                        fileHash
                );

        if (alreadyProcessed) {
            return;
        }

        List<Document> chunks = splitSourceFile(
                content, filePath, applicationId, fileHash
        );

        if (!chunks.isEmpty()) {
            vectorStore.add(chunks);
        }
    }
    public String normalizeFilePath(Path filePath) {
        return filePath.normalize()
                .toString()
                .replace('\\', '/');
    }
    public List<Path> findSourceFiles(Path directoryPath) throws IOException {

        try (Stream<Path> paths = Files.walk(directoryPath)) {

            return paths
                    .filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".js")
                            || path.toString().endsWith(".feature"))
                    .sorted()
                    .toList();
        }
    }
    public void ingestSourceDirectory(Path directoryPath, Long applicationId)
            throws IOException {

        List<Path> sourceFiles = findSourceFiles(directoryPath);

        for (Path filePath : sourceFiles) {
            ingestSourceFile(filePath, applicationId);
        }
    }

}

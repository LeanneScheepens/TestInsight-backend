package nl.testinsight.backend.common.ai.dto;

// Contains a relevant source code chunk retrieved from the vector store.
public record AiSourceCodeDto(

        String fileName,
        String filePath,
        String fileHash,
        Integer chunkIndex,
        String content,
        Double similarityScore,
        String repositoryUrl,
        String commitHash,
        Integer startLine,
        Integer endLine

) {
}
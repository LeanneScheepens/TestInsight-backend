package nl.testinsight.backend.common.ai.repository;

import nl.testinsight.backend.common.ai.dto.AiSourceCodeDto;
import nl.testinsight.backend.common.core.entity.TestResultEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * Retrieves source code linked to a specific test run and application.
 */
public interface SourceCodeRetrievalRepository extends Repository<TestResultEntity, Integer> {

    /**
     * Returns chunks that meet the cosine similarity threshold, best matches first.
     */
    @Query(value = """
            SELECT vs.metadata ->> 'fileName' AS "fileName",
                   tsf.file_path AS "filePath",
                   tsf.file_hash AS "fileHash",
                   CAST(vs.metadata ->> 'chunk_index' AS INTEGER) AS "chunkIndex",
                   vs.content AS "content",
                   1 - (vs.embedding <=> CAST(:embedding AS vector)) AS "similarityScore",
                   a.repository_url AS "repositoryUrl",
                   tsf.commit_hash AS "commitHash",
                   CAST(vs.metadata ->> 'startLine' AS INTEGER) AS "startLine",
                   CAST(vs.metadata ->> 'endLine' AS INTEGER) AS "endLine"
            FROM test_run_source_file tsf
            JOIN application a
              ON a.id = tsf.application_id
            JOIN vector_store vs
              ON vs.metadata ->> 'applicationId' = CAST(tsf.application_id AS TEXT)
             AND vs.metadata ->> 'filePath' = tsf.file_path
             AND vs.metadata ->> 'fileHash' = tsf.file_hash
            WHERE tsf.run_id = :runId
              AND tsf.application_id = :applicationId
              AND vs.embedding IS NOT NULL
              AND 1 - (vs.embedding <=> CAST(:embedding AS vector)) >= :similarityThreshold
            ORDER BY "similarityScore" DESC, tsf.file_path, "chunkIndex"
            LIMIT :resultLimit
            """, nativeQuery = true)
    List<AiSourceCodeDto> findRelevantSourceCode(
            @Param("runId") UUID runId,
            @Param("applicationId") Integer applicationId,
            @Param("embedding") String embedding,
            @Param("resultLimit") Integer resultLimit,
            @Param("similarityThreshold") Double similarityThreshold
    );

    /**
     * Retrieves embedded chunks in source order for a case-insensitive path match.
     * Path matches have no similarity score.
     */
    @Query(value = """
            SELECT vs.metadata ->> 'fileName' AS "fileName",
                   tsf.file_path AS "filePath",
                   tsf.file_hash AS "fileHash",
                   CAST(vs.metadata ->> 'chunk_index' AS INTEGER) AS "chunkIndex",
                   vs.content AS "content",
                   CAST(NULL AS DOUBLE PRECISION) AS "similarityScore",
                   a.repository_url AS "repositoryUrl",
                   tsf.commit_hash AS "commitHash",
                   CAST(vs.metadata ->> 'startLine' AS INTEGER) AS "startLine",
                   CAST(vs.metadata ->> 'endLine' AS INTEGER) AS "endLine"
            FROM test_run_source_file tsf
            JOIN application a
              ON a.id = tsf.application_id
            JOIN vector_store vs
              ON vs.metadata ->> 'applicationId' = CAST(tsf.application_id AS TEXT)
             AND vs.metadata ->> 'filePath' = tsf.file_path
             AND vs.metadata ->> 'fileHash' = tsf.file_hash
            WHERE tsf.run_id = :runId
              AND tsf.application_id = :applicationId
              AND LOWER(tsf.file_path) = LOWER(:filePath)
              AND vs.embedding IS NOT NULL
            ORDER BY CAST(vs.metadata ->> 'chunk_index' AS INTEGER)
            """, nativeQuery = true)
    List<AiSourceCodeDto> findSourceCodeByFilePath(
            @Param("runId") UUID runId,
            @Param("applicationId") Integer applicationId,
            @Param("filePath") String filePath
    );

    /**
     * Lists distinct source file paths linked to the run and application.
     */
    @Query(value = """
            SELECT DISTINCT file_path
            FROM test_run_source_file
            WHERE run_id = :runId
              AND application_id = :applicationId
            """, nativeQuery = true)
    List<String> findSourceFilePathsByRunId(
            @Param("runId") UUID runId,
            @Param("applicationId") Integer applicationId
    );
}

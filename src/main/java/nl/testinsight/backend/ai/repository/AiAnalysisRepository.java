package nl.testinsight.backend.ai.repository;

import nl.testinsight.backend.ai.dto.AiTestContextDto;
import nl.testinsight.backend.common.entity.TestResultEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import nl.testinsight.backend.ai.dto.AiTestHistoryDto;
import java.util.List;
import nl.testinsight.backend.ai.dto.AiSourceCodeDto;
import java.util.UUID;

import java.util.Optional;

// Retrieves test result information needed for AI analysis.
public interface AiAnalysisRepository
        extends Repository<TestResultEntity, Integer> {

    // Retrieves the context of a specific test result.
    @Query(value = """
            SELECT
                tr.id AS "testResultId",
                tc.id AS "testCaseId",
                tr.run_id AS "runId",
                a.id AS "applicationId",
                a.name AS "applicationName",
                tc.name AS "testName",
                tc.source_type AS "sourceType",
                tr.status AS "status",
                tr.failed_step AS "failedStep",
                tr.error_message AS "errorMessage",
                tr.executed_at AS "executedAt"

            FROM test_result tr

            JOIN test_case tc
                ON tr.test_case_id = tc.id

            JOIN application a
                ON tc.application_id = a.id

            WHERE tr.id = :testResultId
            """, nativeQuery = true)
    Optional<AiTestContextDto> findAiTestContextById(
            @Param("testResultId") Integer testResultId
    );

    // Retrieves the five most recent test results before the selected test run.
    @Query(value = """
        SELECT
            previous.id AS "testResultId",
            previous.run_id AS "runId",
            previous.status AS "status",
            previous.failed_step AS "failedStep",
            previous.error_message AS "errorMessage",
            previous.executed_at AS "executedAt"

        FROM test_result previous

        JOIN test_result selected
            ON previous.test_case_id = selected.test_case_id

        WHERE selected.id = :testResultId
            AND previous.run_id <> selected.run_id
            AND previous.executed_at < selected.executed_at

        ORDER BY previous.executed_at DESC, previous.id DESC
        LIMIT 5
        """, nativeQuery = true)
    List<AiTestHistoryDto> findTestHistoryByTestResultId(
            @Param("testResultId") Integer testResultId
    );


    // Retrieves source code chunks that meet the minimum similarity score
    // and belong to the selected application and test run.
    @Query(value = """
        SELECT
            vs.metadata ->> 'fileName' AS "fileName",
            tsf.file_path AS "filePath",
            tsf.file_hash AS "fileHash",
            CAST(vs.metadata ->> 'chunk_index' AS INTEGER)
                AS "chunkIndex",
            vs.content AS "content",

            1 - (vs.embedding <=> CAST(:embedding AS vector))
                AS "similarityScore"

        FROM test_run_source_file tsf

        JOIN vector_store vs
            ON vs.metadata ->> 'applicationId'
                = CAST(tsf.application_id AS TEXT)
            AND vs.metadata ->> 'filePath' = tsf.file_path
            AND vs.metadata ->> 'fileHash' = tsf.file_hash

        WHERE tsf.run_id = :runId
          AND tsf.application_id = :applicationId
          AND vs.embedding IS NOT NULL

          -- Only include chunks that meet the minimum similarity score.
          AND 1 - (vs.embedding <=> CAST(:embedding AS vector))
              >= :similarityThreshold

        ORDER BY "similarityScore" DESC,
                 tsf.file_path,
                 "chunkIndex"

        LIMIT :resultLimit
        """, nativeQuery = true)
    List<AiSourceCodeDto> findRelevantSourceCode(
            @Param("runId") UUID runId,
            @Param("applicationId") Integer applicationId,
            @Param("embedding") String embedding,
            @Param("resultLimit") Integer resultLimit,
            @Param("similarityThreshold") Double similarityThreshold
    );

    // Retrieves source code chunks using the file path extracted from the stack trace and the corresponding test run.
    @Query(value = """
        SELECT
            vs.metadata ->> 'fileName' AS "fileName",
            tsf.file_path AS "filePath",
            tsf.file_hash AS "fileHash",
            CAST(vs.metadata ->> 'chunk_index' AS INTEGER)
                AS "chunkIndex",
            vs.content AS "content",
            CAST(NULL AS DOUBLE PRECISION) AS "similarityScore"

        FROM test_run_source_file tsf

        JOIN vector_store vs
            ON vs.metadata ->> 'applicationId'
                = CAST(tsf.application_id AS TEXT)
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
}
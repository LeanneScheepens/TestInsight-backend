package nl.testinsight.backend.common.ai.repository;

import nl.testinsight.backend.common.ai.dto.AiTestContextDto;
import nl.testinsight.backend.common.ai.dto.AiTestHistoryDto;
import nl.testinsight.backend.common.core.entity.TestResultEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Retrieves test result context and execution history for AI analysis.
 */
public interface AiTestContextRepository extends Repository<TestResultEntity, Integer> {

    /**
     * Retrieves the selected result together with its test case and application.
     */
    @Query(value = """
            SELECT tr.id AS "testResultId",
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
            JOIN test_case tc ON tr.test_case_id = tc.id
            JOIN application a ON tc.application_id = a.id
            WHERE tr.id = :testResultId
            """, nativeQuery = true)
    Optional<AiTestContextDto> findAiTestContextById(
            @Param("testResultId") Integer testResultId
    );

    /**
     * Retrieves up to five earlier results for the same test case,
     * excluding results from the selected run.
     */
    @Query(value = """
            SELECT previous.id AS "testResultId",
                   previous.run_id AS "runId",
                   previous.status AS "status",
                   previous.failed_step AS "failedStep",
                   previous.error_message AS "errorMessage",
                   previous.executed_at AS "executedAt"
            FROM test_result previous
            JOIN test_result selected ON previous.test_case_id = selected.test_case_id
            WHERE selected.id = :testResultId
              AND previous.run_id <> selected.run_id
              AND previous.executed_at < selected.executed_at
            ORDER BY previous.executed_at DESC, previous.id DESC
            LIMIT 5
            """, nativeQuery = true)
    List<AiTestHistoryDto> findTestHistoryByTestResultId(
            @Param("testResultId") Integer testResultId
    );
}

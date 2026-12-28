package nl.testinsight.backend.common.flakytest.repository;

import nl.testinsight.backend.common.core.entity.TestResultEntity;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiTestExecutionDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyTestDto;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import nl.testinsight.backend.common.flakytest.dto.FlakyTestExecutionDto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface FlakyTestRepository
        extends Repository<TestResultEntity, Integer> {

    @Query(value = """
            
            WITH test_executions AS (
                SELECT
                    testCase.id AS "id",
                    testCase.name AS "name",
                    testResult.id AS "testResultId",
                    testResult.executed_at AS "executedAt",
                    testResult.run_id AS "runId",
                    testResult.retry_index AS "retryIndex",
                    testResult.status AS "status"
                FROM test_result testResult
                JOIN test_case testCase
                    ON testResult.test_case_id = testCase.id
                WHERE (CAST(:applicationId AS bigint) IS NULL
                    OR testCase.application_id = :applicationId)
                AND (CAST(:fromDate AS timestamptz) IS NULL
                    OR testResult.executed_at >= (
                        CAST(:fromDate AS timestamptz)
                        AT TIME ZONE 'UTC'
                    ))
                AND (CAST(:toDate AS timestamptz) IS NULL
                    OR testResult.executed_at < (
                        CAST(:toDate AS timestamptz)
                        AT TIME ZONE 'UTC'
                    ))
                AND testResult.status IN ('PASSED', 'FAILED')
                            AND (CAST(:testCaseId AS integer) IS NULL
                                OR testCase.id = :testCaseId)
            ),
            status_changes AS (
                SELECT
                    id,
                    CASE
                        WHEN "status" <> LAG("status") OVER (
                            PARTITION BY id
                            ORDER BY "executedAt", "testResultId"
                        ) THEN 1
                        ELSE 0
                    END AS status_change
                FROM test_executions
            ),
            switch_rates AS (
                SELECT
                    id,
                    SUM(status_change) AS total_switches,
                    COUNT(*) AS total_executions,
                    SUM(status_change)::float
                        / NULLIF(COUNT(*) - 1, 0) * 100 AS switch_rate
                FROM status_changes
                GROUP BY id
            ),
            run_statistics AS (
                SELECT
                    id,
                    "runId",
                    CASE
                        WHEN MIN("retryIndex") FILTER (
                            WHERE "status" = 'FAILED'
                        ) < MAX("retryIndex") FILTER (
                            WHERE "status" = 'PASSED'
                        ) THEN 1
                        ELSE 0
                    END AS recovered
                FROM test_executions
                GROUP BY id, "runId"
            ),
            retry_statistics AS (
                SELECT
                    id,
                    COUNT(*) AS total_runs,
                    SUM(recovered) AS recovered_runs
                FROM run_statistics
                GROUP BY id
            )
            SELECT
                rates.id AS "testCaseId",
                testCase.name AS "testName",
                rates.total_executions AS "totalExecutions",
                rates.total_switches AS "totalSwitches",
                rates.switch_rate AS "switchRate",
                retries.total_runs AS "totalRuns",
                retries.recovered_runs AS "recoveredRuns",
                CAST(0 AS bigint) AS "unchangedCodeSwitches",
                NULL AS "flakinessLevel"
            FROM switch_rates rates
            JOIN test_case testCase
                ON testCase.id = rates.id
            JOIN retry_statistics retries
                ON retries.id = rates.id
            WHERE rates.total_executions >= 2
                AND (
                    rates.total_switches > 0
                    OR retries.recovered_runs > 0
                )
            ORDER BY retries.recovered_runs DESC,
                     rates.switch_rate DESC,
                     rates.total_executions DESC,
                     rates.id ASC
            """, nativeQuery = true)
    List<FlakyTestDto> findPotentialFlakyTests(
            @Param("applicationId") Long applicationId,
            @Param("testCaseId") Integer testCaseId,
            @Param("fromDate") OffsetDateTime from,
            @Param("toDate") OffsetDateTime to
    );

    @Query(value = """
        SELECT
            testCase.id AS "testCaseId",
            testCase.name AS "testName",
            testCase.application_id AS "applicationId",
            testCase.source_type AS "sourceType",
            testResult.run_id AS "runId",
            testResult.retry_index AS "retryIndex",
            testResult.status AS "status",
            testResult.executed_at AS "executedAt"
        FROM test_result testResult
        JOIN test_case testCase
            ON testResult.test_case_id = testCase.id
        WHERE testCase.id = :testCaseId
            AND testResult.status IN ('PASSED', 'FAILED')
            AND (CAST(:fromDate AS timestamptz) IS NULL
                OR testResult.executed_at >= (
                    CAST(:fromDate AS timestamptz)
                    AT TIME ZONE 'UTC'
                ))
            AND (CAST(:toDate AS timestamptz) IS NULL
                OR testResult.executed_at < (
                    CAST(:toDate AS timestamptz)
                    AT TIME ZONE 'UTC'
                ))
        ORDER BY testResult.executed_at ASC,
                 testResult.id ASC
        """, nativeQuery = true)
    List<FlakyTestExecutionDto> findTestExecutions(
            @Param("testCaseId") Integer testCaseId,
            @Param("fromDate") OffsetDateTime fromDate,
            @Param("toDate") OffsetDateTime toDate
    );

    // Retrieves execution history for the selected flaky test analysis period.
    @Query(value = """
        SELECT
            testResult.run_id AS "runId",
            testCase.application_id AS "applicationId",
            testResult.retry_index AS "retryIndex",
            testResult.status AS "status",
            testResult.executed_at AS "executedAt",
            testResult.failed_step AS "failedStep",
            testResult.error_message AS "errorMessage"
        FROM test_result testResult
                JOIN test_case testCase
                    ON testResult.test_case_id = testCase.id
        WHERE testResult.test_case_id = :testCaseId
            AND testResult.status IN ('PASSED', 'FAILED')
            AND (CAST(:fromDate AS timestamptz) IS NULL
                OR testResult.executed_at >= (
                    CAST(:fromDate AS timestamptz)
                    AT TIME ZONE 'UTC'
                ))
            AND (CAST(:toDate AS timestamptz) IS NULL
                OR testResult.executed_at < (
                    CAST(:toDate AS timestamptz)
                    AT TIME ZONE 'UTC'
                ))
        ORDER BY testResult.executed_at ASC,
                 testResult.id ASC
        """, nativeQuery = true)
    List<FlakyAiTestExecutionDto> findExecutionsForAiAnalysis(
            @Param("testCaseId") Integer testCaseId,
            @Param("fromDate") OffsetDateTime fromDate,
            @Param("toDate") OffsetDateTime toDate
    );

    @Query(value = """
        SELECT DISTINCT
               CONCAT(
                   link.run_id, ':',
                   source.file_path, ':',
                   source.file_hash
               )
        FROM test_run_source_file link
        JOIN source_file_version source
            ON source.application_id = link.application_id
            AND source.file_path = link.file_path
            AND source.file_hash = link.file_hash
        WHERE link.run_id IN (:runIds)
          AND link.application_id = :applicationId
        ORDER BY 1
        """, nativeQuery = true)
    List<String> findSourceCodeVersions(
            Integer applicationId,
            List<UUID> runIds
    );
}
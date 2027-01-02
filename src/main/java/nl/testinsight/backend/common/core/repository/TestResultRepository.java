package nl.testinsight.backend.common.core.repository;

import nl.testinsight.backend.common.core.dto.*;
import nl.testinsight.backend.common.core.entity.TestResultEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface TestResultRepository extends JpaRepository<TestResultEntity, Long> {

    @Query(value = """
            SELECT status, COUNT(*) AS count
            FROM (
                SELECT testResult.status,
                       ROW_NUMBER() OVER(
                          PARTITION BY test_case_id
                          ORDER BY executed_at DESC, testResult.id DESC
                       ) AS row_number
                   FROM public.test_result testResult
                       JOIN public.test_case testCase
                       ON testResult.test_case_id = testCase.id
                   WHERE (CAST(:applicationId AS bigint) IS NULL
                       OR testCase.application_id = :applicationId)
                        AND (CAST(:fromDate AS timestamptz) IS NULL
                                    OR testResult.executed_at >= (
                                        CAST(:fromDate AS timestamptz) AT TIME ZONE 'UTC'
                                    ))
                               AND (CAST(:toDate AS timestamptz) IS NULL
                                    OR testResult.executed_at < (
                                        CAST(:toDate AS timestamptz) AT TIME ZONE 'UTC'
                                    ))
                ) AS ranked_test_results
                WHERE row_number = 1
                GROUP BY status;
    """, nativeQuery = true)
    List<TestStatusCountDto> countLatestTestResultsWithStatus(
            @Param("applicationId") Long applicationId,
            @Param("fromDate") OffsetDateTime from,
            @Param("toDate") OffsetDateTime to
    );

    @Query(value = """
    WITH date_filter AS (
        SELECT
            CAST(:fromDate AS timestamptz)
                AT TIME ZONE 'UTC' AS from_timestamp,
            COALESCE(
                CAST(:toDate AS timestamptz),
                CURRENT_TIMESTAMP
            ) AT TIME ZONE 'UTC' AS to_timestamp
    ),
    aggregation_interval AS (
        SELECT
            from_timestamp,
            to_timestamp,
            CASE
                WHEN to_timestamp - from_timestamp <= INTERVAL '1 hour'
                    THEN INTERVAL '1 minute'
                WHEN to_timestamp - from_timestamp <= INTERVAL '6 hours'
                    THEN INTERVAL '5 minutes'
                WHEN to_timestamp - from_timestamp <= INTERVAL '24 hours'
                    THEN INTERVAL '15 minutes'
                ELSE INTERVAL '1 day'
            END AS bucket_interval
        FROM date_filter
    ),
    time_buckets AS (
        SELECT
            series.bucket_start,
            LEAST(
                series.bucket_start + ai.bucket_interval,
                ai.to_timestamp
            ) AS bucket_end,
            ai.from_timestamp
        FROM aggregation_interval ai
        CROSS JOIN LATERAL generate_series(
            COALESCE(
                ai.from_timestamp,
                DATE_TRUNC('day', ai.to_timestamp) - INTERVAL '29 days'
            ),
            ai.to_timestamp,
            ai.bucket_interval
        ) AS series(bucket_start)
        WHERE series.bucket_start < ai.to_timestamp
    ),
    ranked_test_results AS (
        SELECT
            buckets.bucket_end,
            testResult.status,
            ROW_NUMBER() OVER (
                PARTITION BY buckets.bucket_end, testResult.test_case_id
                ORDER BY testResult.executed_at DESC, testResult.id DESC
            ) AS row_number
        FROM time_buckets buckets
        JOIN public.test_result testResult
            ON testResult.executed_at < buckets.bucket_end
            AND (
                buckets.from_timestamp IS NULL
                OR testResult.executed_at >= buckets.from_timestamp
            )
        JOIN public.test_case testCase
            ON testCase.id = testResult.test_case_id
        WHERE (
            CAST(:applicationId AS bigint) IS NULL
            OR testCase.application_id = :applicationId
        )
    )
    SELECT
        status,
        COUNT(*) AS count,
        bucket_end AS "executedAt"
    FROM ranked_test_results
    WHERE row_number = 1
    GROUP BY bucket_end, status
    ORDER BY bucket_end ASC, status ASC
    """, nativeQuery = true)
    List<TestStatusTrendDto> findTestStatusTrend(
            @Param("applicationId") Long applicationId,
            @Param("fromDate") OffsetDateTime from,
            @Param("toDate") OffsetDateTime to
    );

    @Query (value = """
            SELECT 
            CAST(testResult.id AS bigint) AS "testResultId",
            testCase.id AS "testCaseId",   
            testCase.name AS "testName",
            testResult.status AS "status",
            testResult.error_Message AS "errorMessage",
            testResult.failed_step AS "failedStep",
            testResult.executed_at AS "executedAt",
            application.name AS "application",
            testCase.source_type AS "sourceType"
            FROM test_result testResult
            JOIN test_case testCase
                ON testResult.test_case_id = testCase.id
            JOIN application application 
                ON testCase.application_id = application.id
            WHERE testResult.test_case_id = (
                SELECT selectedResult.test_case_id
                FROM test_result selectedResult
                WHERE selectedResult.id = :testResultId
           )
           ORDER BY testResult.executed_at DESC, testResult.id DESC 
            """, nativeQuery = true)
    List<TestDetailDto> findDetailsById(
            @Param("testResultId") Long testResultId
    );

    @Query(value = """
        WITH ranked_results AS (
            SELECT
                testCase.name AS test_name,
                application.name AS application_name,
                testResult.id,
                testCase.id AS test_case_id,
                testResult.status,
                testResult.executed_at,
                testCase.source_type,
                ROW_NUMBER() OVER (
                    PARTITION BY testResult.test_case_id
                    ORDER BY testResult.executed_at DESC, testResult.id DESC
                ) AS row_number,
                COUNT(*) FILTER (
                    WHERE testResult.status <> 'PASSED'
                ) OVER (
                    PARTITION BY testResult.test_case_id
                ) AS not_passed_count,
                COUNT(*) OVER (
                    PARTITION BY testResult.test_case_id
                ) AS total_count
            FROM test_result testResult
            JOIN test_case testCase ON testResult.test_case_id = testCase.id
            JOIN application ON testCase.application_id = application.id
            WHERE (CAST(:applicationId AS bigint) IS NULL
                   OR testCase.application_id = :applicationId)
            AND (CAST(:fromDate AS timestamptz) IS NULL
                                 OR testResult.executed_at >= (
                                     CAST(:fromDate AS timestamptz) AT TIME ZONE 'UTC'
                                 ))
                            AND (CAST(:toDate AS timestamptz) IS NULL
                                 OR testResult.executed_at < (
                                     CAST(:toDate AS timestamptz) AT TIME ZONE 'UTC'
                                 ))
        )
        SELECT
            test_name AS "testName",
            application_name AS "application",
            id AS "testResultId",
            test_case_id AS "testCaseId",
            status AS "status",
            executed_at AS "executedAt",
            source_type AS "sourceType",
            not_passed_count AS "notPassedCount",
            total_count AS "totalCount"
        FROM ranked_results
        WHERE row_number = 1
        ORDER BY executed_at DESC
        """, nativeQuery = true)
    List<TestOverviewDto> findLatestTestResultsWithHistory(
            @Param("applicationId") Long applicationId,
            @Param("fromDate") OffsetDateTime from,
            @Param("toDate") OffsetDateTime to
    );


    @Query
            (value = """
            SELECT DISTINCT application.id, application.name
            FROM application application
            JOIN test_case testCase ON application.id = testCase.application_id
            JOIN test_result testResult ON testCase.id = testResult.test_case_id
            ORDER BY application.name
            """, nativeQuery = true)
    List<ApplicationDisplayerDto> findAllApplications();

    @Query(value = """

            SELECT
                                                  TO_CHAR(MIN(testResult.executed_at)
                                                      AT TIME ZONE 'UTC'
                                                      AT TIME ZONE 'Europe/Amsterdam',
                                                      'YYYY-MM-DD') AS "minDate",
                                                  TO_CHAR(MAX(testResult.executed_at)
                                                      AT TIME ZONE 'UTC'
                                                      AT TIME ZONE 'Europe/Amsterdam',
                                                      'YYYY-MM-DD') AS "maxDate"
        FROM test_result testResult
        JOIN test_case testCase ON testResult.test_case_id = testCase.id
        WHERE CAST(:applicationId AS bigint) IS NULL
           OR testCase.application_id = :applicationId
        """, nativeQuery = true)
    TestResultDateRangeDto findDateRange(@Param("applicationId") Long applicationId);

    @Query(value = """
            WITH test_executions AS (
                SELECT
                    testCase.id AS "id",
                    testCase.name AS "name",
                    testResult.id AS "testResultId",
                    testResult.executed_at AS "executedAt",
                    CASE
                        WHEN testResult.status = 'PASSED' THEN 'PASSED'
                        ELSE 'NOT PASSED'
                    END AS "statusGroup"
                FROM test_result testResult
                JOIN test_case testCase ON testResult.test_case_id = testCase.id
                WHERE (CAST(:applicationId AS bigint) IS NULL
                           OR testCase.application_id = :applicationId)
                     AND (CAST(:fromDate AS timestamptz) IS NULL
                         OR testResult.executed_at >= (
                           CAST(:fromDate AS timestamptz) AT TIME ZONE 'UTC'
                         ))
                     AND (CAST(:toDate AS timestamptz) IS NULL
                        OR testResult.executed_at < (
                          CAST(:toDate AS timestamptz) AT TIME ZONE 'UTC'
                          ))
            ),
            status_changes AS (
                SELECT
                    id,
                    CASE
                        WHEN "statusGroup" <> LAG("statusGroup") OVER (
                            PARTITION BY id
                            ORDER BY "executedAt", "testResultId"
                        ) THEN 1
                        ELSE 0
                    END AS status_change
                FROM test_executions
            ),
            top_tests AS (
                SELECT
                    id,
                    SUM(status_change) AS total_switches,
                    COUNT(*) AS total_executions,
                    SUM(status_change)::float / (COUNT(*) - 1) * 100 AS switch_rate
                FROM status_changes
                GROUP BY id
                HAVING COUNT(*) >= 2
                   AND SUM(status_change) > 0
                ORDER BY switch_rate DESC, total_executions DESC, id ASC
                LIMIT 3
            )
            SELECT
                execution.id AS "id",
                execution.name AS "name",
                execution."executedAt",
                execution."statusGroup",
                execution."testResultId",
                ranked.total_switches AS "totalSwitches",
                ranked.total_executions AS "totalExecutions",
                ranked.switch_rate AS "switchRate",
                DENSE_RANK() OVER (
                    ORDER BY ranked.switch_rate DESC,
                             ranked.total_executions DESC,
                             execution.id ASC
                ) AS "rank"
            FROM test_executions execution
            JOIN top_tests ranked ON ranked.id = execution.id
            ORDER BY ranked.switch_rate DESC,
                     ranked.total_executions DESC,
                     execution.id ASC,
                     execution."executedAt" ASC,
                     execution."testResultId" ASC
            """, nativeQuery = true)
    List<TestStatusChangesDto> testStatusChanges(
            @Param("applicationId") Long applicationId,
            @Param("fromDate") OffsetDateTime from,
            @Param("toDate") OffsetDateTime to
    );

    // Checks whether the test run belongs to the specified application.
    @Query(value = """
        SELECT EXISTS (
            SELECT 1
            FROM test_result tr
            JOIN test_case tc ON tr.test_case_id = tc.id
            WHERE tr.run_id = :runId
              AND tc.application_id = :applicationId
        )
        """, nativeQuery = true)
    boolean existsByRunIdAndApplicationId(
            @Param("runId") UUID runId,
            @Param("applicationId") Integer applicationId
    );

}


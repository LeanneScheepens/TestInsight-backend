package nl.testinsight.backend.common.repository;

import nl.testinsight.backend.common.dto.*;
import nl.testinsight.backend.common.entity.TestResultEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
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
                        AND (CAST(:fromDate AS date) IS NULL
                             OR testResult.executed_at >= (
                             CAST(CAST(:fromDate AS date) AS timestamp)
                             AT TIME ZONE 'Europe/Amsterdam'))
                         AND (CAST(:toDate AS date) IS NULL
                             OR testResult.executed_at < (
                             CAST(CAST(:toDate AS date) + 1 AS timestamp)
                             AT TIME ZONE 'Europe/Amsterdam'))
                ) AS ranked_test_results
                WHERE row_number = 1
                GROUP BY status;
    """, nativeQuery = true)
    List<TestStatusCountDto> countLatestTestResultsWithStatus(@Param("applicationId") Long applicationId,
                                                              @Param("fromDate") java.time.LocalDate from,
                                                              @Param("toDate") java.time.LocalDate to);

    @Query(value = """
        WITH date_filter AS (
            SELECT
                CAST(:fromDate AS date) AS from_date,
                COALESCE(
                    CAST(:toDate AS date),
                    CAST(CURRENT_TIMESTAMP AT TIME ZONE 'Europe/Amsterdam' AS date)
                ) AS to_date
        ),
        days AS (
            SELECT
                CAST(series.day AS date) AS day,
                date_filter.from_date
            FROM date_filter
            CROSS JOIN LATERAL generate_series(
                CAST(COALESCE(date_filter.from_date, date_filter.to_date - 29) AS timestamp),
                CAST(date_filter.to_date AS timestamp),
                INTERVAL '1 day'
            ) AS series(day)
        ),
        ranked_test_results AS (
            SELECT
                days.day,
                testResult.status,
                ROW_NUMBER() OVER (
                    PARTITION BY days.day, testResult.test_case_id
                    ORDER BY testResult.executed_at DESC, testResult.id DESC
                ) AS row_number
            FROM days
            JOIN public.test_result testResult
                ON testResult.executed_at < (
                    CAST(days.day + 1 AS timestamp) AT TIME ZONE 'Europe/Amsterdam'
                )
               AND (days.from_date IS NULL
                    OR testResult.executed_at >= (
                        CAST(days.from_date AS timestamp) AT TIME ZONE 'Europe/Amsterdam'
                    ))
            JOIN public.test_case testCase
                ON testCase.id = testResult.test_case_id
            WHERE (CAST(:applicationId AS bigint) IS NULL
                   OR testCase.application_id = :applicationId)
        )
        SELECT
            status,
            COUNT(*) AS count,
            day AS date
        FROM ranked_test_results
        WHERE row_number = 1
        GROUP BY day, status
        ORDER BY day ASC, status ASC
        """, nativeQuery = true)
    List<TestStatusTrendDto> findTestStatusTrend(
            @Param("applicationId") Long applicationId,
            @Param("fromDate") LocalDate from,
            @Param("toDate") LocalDate to
    );

    @Query (value = """
            SELECT 
            CAST(testResult.id AS bigint) AS "testResultId",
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
              AND (CAST(:fromDate AS date) IS NULL
                   OR testResult.executed_at >= (
                       CAST(CAST(:fromDate AS date) AS timestamp)
                       AT TIME ZONE 'Europe/Amsterdam'
                   ))
              AND (CAST(:toDate AS date) IS NULL
                   OR testResult.executed_at < (
                       CAST(CAST(:toDate AS date) + 1 AS timestamp)
                       AT TIME ZONE 'Europe/Amsterdam'
                   ))
        )
        SELECT
            test_name AS "testName",
            application_name AS "application",
            id AS "testResultId",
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
            @Param("fromDate") LocalDate from,
            @Param("toDate") LocalDate to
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
            TO_CHAR(MIN(testResult.executed_at) AT TIME ZONE 'Europe/Amsterdam',
                    'YYYY-MM-DD') AS "minDate",
            TO_CHAR(MAX(testResult.executed_at) AT TIME ZONE 'Europe/Amsterdam',
                    'YYYY-MM-DD') AS "maxDate"
        FROM test_result testResult
        JOIN test_case testCase ON testResult.test_case_id = testCase.id
        WHERE CAST(:applicationId AS bigint) IS NULL
           OR testCase.application_id = :applicationId
        """, nativeQuery = true)
    TestResultDateRangeDto findDateRange(@Param("applicationId") Long applicationId);

    @Query(value = """
    WITH daily_rates AS(
        SELECT
            testCase.id AS "id",
            testCase.name AS "name",
            (ARRAY_AGG(
                testResult.id
                ORDER BY testResult.executed_at DESC, testResult.id DESC
            ))[1] AS latest_daily_result_id,  
            TO_CHAR(testResult.executed_at AT TIME ZONE 'Europe/Amsterdam', 'YYYY-MM-DD')
            AS "executedAt"               ,
            (COUNT(*) FILTER (WHERE testResult.status <> 'PASSED')::float /
             COUNT(*)::float) * 100 AS "notPassedRate"
        FROM test_result testResult
        JOIN test_case testCase ON testResult.test_case_id = testCase.id
         WHERE (CAST(:applicationId AS bigint) IS NULL
                   OR testCase.application_id = :applicationId)
              AND (CAST(:fromDate AS date) IS NULL
                   OR testResult.executed_at >= (
                       CAST(CAST(:fromDate AS date) AS timestamp)
                       AT TIME ZONE 'Europe/Amsterdam'
                   ))
              AND (CAST(:toDate AS date) IS NULL
                   OR testResult.executed_at < (
                       CAST(CAST(:toDate AS date) + 1 AS timestamp)
                       AT TIME ZONE 'Europe/Amsterdam'
                   ))
        GROUP BY testCase.id, testCase.name, "executedAt"
         ),
          daily_changes AS (
              SELECT
                  id,
                  ABS(
                      "notPassedRate" - LAG("notPassedRate") OVER (
                          PARTITION BY id
                          ORDER BY "executedAt"
                      )
                  ) AS rate_change
              FROM daily_rates
          ),
         top_tests AS (
             SELECT
                 id,
                 AVG("rate_change") AS average_change,
                 COUNT(*) AS days_with_results
             FROM daily_changes
             GROUP BY id
             HAVING COUNT(*) >= 2
             ORDER BY average_change DESC, days_with_results DESC, id ASC
             LIMIT 3
         )
         SELECT
             daily.id AS "id",
             daily.name AS "name",
             daily."executedAt",
             daily."notPassedRate",
             FIRST_VALUE(daily.latest_daily_result_id) OVER (
                 PARTITION BY daily.id
                 ORDER BY daily."executedAt" DESC
             ) AS "testResultId",
             DENSE_RANK() OVER (
                 ORDER BY ranked.average_change DESC, ranked.days_with_results DESC, daily.id ASC
             ) AS "rank"
         FROM daily_rates daily
         JOIN top_tests ranked ON ranked.id = daily.id
         ORDER BY ranked.average_change DESC, ranked.days_with_results DESC,
                  daily.id ASC, daily."executedAt" ASC
    """, nativeQuery = true)
    List<NotPassedRateDto> notPassedRates(@Param("applicationId") Long applicationId,
                                          @Param("fromDate") LocalDate from,
                                          @Param("toDate") LocalDate to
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


package nl.testinsight.backend.common.repository;

import nl.testinsight.backend.common.dto.TestDetailDto;
import nl.testinsight.backend.common.dto.TestOverviewDto;
import nl.testinsight.backend.common.dto.TestStatusCountDto;
import nl.testinsight.backend.common.dto.TestStatusTrendDto;
import nl.testinsight.backend.common.entity.TestResultEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TestResultRepository extends JpaRepository<TestResultEntity, Long> {

    @Query(value = """
            SELECT status, COUNT(*) AS count
            FROM (
                SELECT test_result.*,
                       ROW_NUMBER() OVER(
                          PARTITION BY test_case_id
                          ORDER BY executed_at DESC, id DESC
                       ) AS row_number
                   FROM public.test_result
                ) AS ranked_test_results
                WHERE row_number = 1
                GROUP BY status;
    """, nativeQuery = true)
    List<TestStatusCountDto> countLatestTestResultsWithStatus();

    @Query(value = """
        WITH days AS (
            SELECT generate_series( 
                    CURRENT_DATE - 29, 
                    CURRENT_DATE,
                    interval '1 day'
                    )::date AS day
            ),
                    
        ranked_test_results AS (
            SELECT
                days.day, test_result.status,
                ROW_NUMBER() OVER (
                    PARTITION BY days.day, test_result.test_case_id
                    ORDER BY test_result.executed_at DESC,
                             test_result.id DESC
                ) AS row_number
                    
            FROM days
            JOIN public.test_result
                ON test_result.executed_at < days.day + interval '1 day'
        )
            SELECT
            status,
            COUNT(*) AS
            count,
            day AS date
            FROM ranked_test_results
            WHERE row_number = 1
            GROUP BY day, status
            ORDER BY day ASC, status ASC
                
        """, nativeQuery = true)
    List<TestStatusTrendDto> findTestStatusTrend();

    @Query (value = """
            SELECT 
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
            WHERE testResult.id = :testResultId 
            """, nativeQuery = true)
    Optional<TestDetailDto> findDetailsById(
            @Param("testResultId") Long testResultId
    );

    @Query (value = """
             WITH ranked_results AS(
             SELECT testResult.*,
             ROW_NUMBER() OVER(
             PARTITION BY testResult.test_case_id
             ORDER BY testResult.executed_at DESC, testResult.id DESC
             ) AS rowNumber,
             COUNT(*) FILTER (
                WHERE testResult.status <> 'PASSED'
                ) OVER (
                    PARTITION BY testResult.test_case_id
                    ) AS not_passed_count,
             COUNT(*) OVER (
                PARTITION BY testResult.test_case_id
                ) AS total_count
             FROM test_result testResult)
             SELECT
                testCase.name AS "testName",
                application.name AS "application",
                rankedResults.status AS "status",
                rankedResults.executed_at AS "executedAt",
                testCase.source_type AS "sourceType",
                rankedResults.not_passed_count AS "notPassedCount",
                rankedResults.total_count AS "totalCount"
             FROM ranked_results rankedResults 
             JOIN test_case testCase ON rankedResults.test_case_id = testCase.id
             JOIN application application ON testCase.application_id = application.id
             WHERE rankedResults.rowNumber = 1 ORDER BY rankedResults.executed_at DESC
            """, nativeQuery = true)
              List<TestOverviewDto> findLatestTestResultsWithHistory();

}

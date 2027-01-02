package nl.testinsight.backend.common.core.service;

import jakarta.transaction.Transactional;
import nl.testinsight.backend.common.core.dto.*;
import nl.testinsight.backend.common.core.entity.ApplicationEntity;
import nl.testinsight.backend.common.core.entity.TestCaseEntity;
import nl.testinsight.backend.common.core.entity.TestRawDataEntity;
import nl.testinsight.backend.common.core.entity.TestResultEntity;
import nl.testinsight.backend.common.core.mapper.TestResultMapper;
import nl.testinsight.backend.common.core.repository.TestResultRepository;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class TestResultService {

    public final TestResultRepository testResultRepository;
    public final ApplicationService applicationService;
    public final TestResultMapper testResultMapper;
    public final RawDataService rawDataService;
    public final TestCaseService testCaseService;

    public TestResultService(
            TestResultRepository testResultRepository,
            ApplicationService applicationService,
            TestResultMapper testResultMapper,
            RawDataService rawDataService,
            TestCaseService testCaseService
    ) {
        this.testResultRepository = testResultRepository;
        this.applicationService = applicationService;
        this.testResultMapper = testResultMapper;
        this.rawDataService = rawDataService;
        this.testCaseService = testCaseService;
    }


    @Transactional
    public UUID saveTestResultData(JsonNode jsonReport, List<TestDataDto> testData, String applicationName) {


        UUID runId = UUID.randomUUID();

        ApplicationEntity applicationEntity = applicationService.findOrCreateApplication(applicationName);

        TestRawDataEntity rawData =
                rawDataService.saveRawData(jsonReport);

        List<TestResultEntity> resultEntities = new ArrayList<>();

        for (TestDataDto data : testData) {

            TestCaseEntity testCase =
                    testCaseService.findOrCreateTestCase(
                            data, applicationEntity, rawData
                    );

            TestResultEntity result =
                    testResultMapper.mapTestResult(
                            data, testCase, runId
                    );

            resultEntities.add(result);
        }
        testResultRepository.saveAll(resultEntities);

        return runId;
    }


    public List<TestStatusCountDto> getLatestTestResultsWithStatus(
            Long applicationId, OffsetDateTime from, OffsetDateTime to) {
        return testResultRepository.countLatestTestResultsWithStatus(applicationId, from, to);
    }

    public List<TestStatusTrendDto> getStatusTrendResultsWithExecutionDate(
            Long applicationId, OffsetDateTime from, OffsetDateTime to) {
        return testResultRepository.findTestStatusTrend(applicationId, from, to);
    }

    public List<TestOverviewDto> getLatestTestResultsWithHistory(
            Long applicationId, OffsetDateTime from, OffsetDateTime to) {
        return testResultRepository.findLatestTestResultsWithHistory(applicationId, from, to);
    }
    public List<TestDetailDto> getTestDetailsById(Long testResultId) {
        return testResultRepository.findDetailsById(testResultId);
    }

    public List<ApplicationDisplayerDto> getAllApplications() {
        return testResultRepository.findAllApplications();
    }

    public TestResultDateRangeDto findDateRange(Long applicationId) {
        return testResultRepository.findDateRange(applicationId);
    }

    public List<TestStatusChangesDto> getTestStatusChanges(Long applicationId, OffsetDateTime from, OffsetDateTime to) {
        return testResultRepository.testStatusChanges(applicationId, from, to);
    }
}

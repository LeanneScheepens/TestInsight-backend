package nl.testinsight.backend.common.service;


import nl.testinsight.backend.common.core.dto.*;
import nl.testinsight.backend.common.core.entity.ApplicationEntity;
import nl.testinsight.backend.common.core.entity.TestCaseEntity;
import nl.testinsight.backend.common.core.entity.TestRawDataEntity;
import nl.testinsight.backend.common.core.entity.TestResultEntity;
import nl.testinsight.backend.common.core.mapper.TestResultMapper;
import nl.testinsight.backend.common.core.repository.TestResultRepository;
import nl.testinsight.backend.common.core.service.ApplicationService;
import nl.testinsight.backend.common.core.service.RawDataService;
import nl.testinsight.backend.common.core.service.TestCaseService;
import nl.testinsight.backend.common.core.service.TestResultService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import static org.mockito.ArgumentMatchers.any;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TestResultServiceTest {
    @Mock
    private TestResultRepository testResultRepository;
    @Mock
    private ApplicationService applicationService;
    @Mock
    private TestResultMapper testResultMapper;
    @Mock
    private RawDataService rawDataService;
    @Mock
    private TestCaseService testCaseService;

    @InjectMocks
    private TestResultService testResultService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldSaveTestResultData() {
        // Arrange
        String applicationName = "TestInsight";

        JsonNode report = objectMapper.readTree(
                "{\"name\":\"TestInsight\"}"
        );

        TestDataDto data = mock(TestDataDto.class);

        ApplicationEntity application = new ApplicationEntity(applicationName);
        TestRawDataEntity rawData = new TestRawDataEntity();
        TestCaseEntity testCase = new TestCaseEntity();
        TestResultEntity testResult = new TestResultEntity();

        when(applicationService.findOrCreateApplication(applicationName))
                .thenReturn(application);

        when(rawDataService.saveRawData(report))
                .thenReturn(rawData);

        when(testCaseService.findOrCreateTestCase(
                data, application, rawData
        )).thenReturn(testCase);

        when(testResultMapper.mapTestResult(
                eq(data),
                eq(testCase),
                any(UUID.class)
        )).thenReturn(testResult);

        // Act
        UUID runId = testResultService.saveTestResultData(
                report,
                List.of(data),
                applicationName
        );

        // Assert
        assertNotNull(runId);

        verify(applicationService).findOrCreateApplication(applicationName);
        verify(rawDataService).saveRawData(report);
        verify(testCaseService).findOrCreateTestCase(data, application, rawData);
        verify(testResultMapper).mapTestResult(data, testCase, runId);
        verify(testResultRepository).saveAll(List.of(testResult));
    }

    @Test
    void shouldSaveMultipleTestResultsWithSameRunId() {
        // Arrange
        String applicationName = "TestInsight";

        JsonNode report = objectMapper.readTree("{}");

        TestDataDto data1 = mock(TestDataDto.class);
        TestDataDto data2 = mock(TestDataDto.class);

        ApplicationEntity application = new ApplicationEntity(applicationName);
        TestRawDataEntity rawData = new TestRawDataEntity();

        TestCaseEntity testCase1 = new TestCaseEntity();
        TestCaseEntity testCase2 = new TestCaseEntity();

        TestResultEntity result1 = new TestResultEntity();
        TestResultEntity result2 = new TestResultEntity();

        when(applicationService.findOrCreateApplication(applicationName))
                .thenReturn(application);

        when(rawDataService.saveRawData(report))
                .thenReturn(rawData);

        when(testCaseService.findOrCreateTestCase(
                data1, application, rawData
        )).thenReturn(testCase1);

        when(testCaseService.findOrCreateTestCase(
                data2, application, rawData
        )).thenReturn(testCase2);

        when(testResultMapper.mapTestResult(
                eq(data1), eq(testCase1), any(UUID.class)
        )).thenReturn(result1);

        when(testResultMapper.mapTestResult(
                eq(data2), eq(testCase2), any(UUID.class)
        )).thenReturn(result2);

        // Act
        UUID runId = testResultService.saveTestResultData(
                report,
                List.of(data1, data2),
                applicationName
        );

        // Assert
        assertNotNull(runId);

        verify(testCaseService, times(2))
                .findOrCreateTestCase(
                        any(TestDataDto.class),
                        eq(application),
                        eq(rawData)
                );

        verify(testResultMapper)
                .mapTestResult(data1, testCase1, runId);

        verify(testResultMapper)
                .mapTestResult(data2, testCase2, runId);

        verify(testResultRepository)
                .saveAll(List.of(result1, result2));
    }

    @Test
    void shouldSaveEmptyListWhenNoTestDataExists() {
        // Arrange
        String applicationName = "TestInsight";

        JsonNode report = objectMapper.readTree("{}");

        ApplicationEntity application = new ApplicationEntity(applicationName);
        TestRawDataEntity rawData = new TestRawDataEntity();

        when(applicationService.findOrCreateApplication(applicationName))
                .thenReturn(application);

        when(rawDataService.saveRawData(report))
                .thenReturn(rawData);

        // Act
        UUID runId = testResultService.saveTestResultData(
                report,
                List.of(),
                applicationName
        );

        // Assert
        assertNotNull(runId);

        verify(applicationService)
                .findOrCreateApplication(applicationName);

        verify(rawDataService)
                .saveRawData(report);

        verifyNoInteractions(testCaseService);
        verifyNoInteractions(testResultMapper);

        verify(testResultRepository)
                .saveAll(List.of());
    }

    @Test
    void shouldPropagateExceptionWhenSavingFails() {
        // Arrange
        String applicationName = "TestInsight";

        JsonNode report = objectMapper.readTree("{}");

        TestDataDto data = mock(TestDataDto.class);

        ApplicationEntity application = new ApplicationEntity(applicationName);
        TestRawDataEntity rawData = new TestRawDataEntity();
        TestCaseEntity testCase = new TestCaseEntity();
        TestResultEntity testResult = new TestResultEntity();

        when(applicationService.findOrCreateApplication(applicationName))
                .thenReturn(application);

        when(rawDataService.saveRawData(report))
                .thenReturn(rawData);

        when(testCaseService.findOrCreateTestCase(
                data, application, rawData
        )).thenReturn(testCase);

        when(testResultMapper.mapTestResult(
                eq(data), eq(testCase), any(UUID.class)
        )).thenReturn(testResult);

        when(testResultRepository.saveAll(anyList()))
                .thenThrow(new RuntimeException("Database error"));

        // Act & Assert
        RuntimeException exception = assertThrows(
                RuntimeException.class,
                () -> testResultService.saveTestResultData(
                        report,
                        List.of(data),
                        applicationName
                )
        );

        assertEquals("Database error", exception.getMessage());

        verify(testResultRepository, times(1))
                .saveAll(anyList());
    }

    @Test
    void shouldReturnLatestTestResultsWithStatus(){
        // Arange
        List<TestStatusCountDto> expectedResults = List.of(
                new TestStatusCountDto("PASSED", 15),
                new TestStatusCountDto("FAILED", 5),
                new TestStatusCountDto("SKIPPED", 1)
        );
        when(testResultRepository.countLatestTestResultsWithStatus(null, null, null)).thenReturn(expectedResults);

        // Act
        List<TestStatusCountDto> acttualResults = testResultService.getLatestTestResultsWithStatus(null, null, null);

        // Assert
        assertEquals(expectedResults, acttualResults);
        verify(testResultRepository, times(1)).countLatestTestResultsWithStatus(null, null, null);
    }
    @Test
    void shouldReturnEmptyListWhenNoTestResultsExist() {
        // Arrange
        when(testResultRepository.countLatestTestResultsWithStatus(null, null, null)).thenReturn(List.of());

        // Act
        List<TestStatusCountDto> actualResults = testResultService.getLatestTestResultsWithStatus(null, null, null);

        // Assert
        assertTrue(actualResults.isEmpty());

        verify(testResultRepository, times(1)).countLatestTestResultsWithStatus(null, null  , null);
    }
    @Test
    void shouldPropagateExceptionWhenRepositoryFails() {
        // Arrange
        when(testResultRepository.countLatestTestResultsWithStatus(null, null, null))
                .thenThrow(new DataAccessResourceFailureException(
                        "Database connection failed"
                ));

        // Act & Assert
        assertThrows(
                DataAccessResourceFailureException.class,
                () -> testResultService.getLatestTestResultsWithStatus(null, null, null)
        );

        verify(testResultRepository, times(1))
                .countLatestTestResultsWithStatus(null, null, null);
    }

    @Test
    void shouldReturnStatusTrendResultsWithExecutionDate() {
        // Arrange
        List<TestStatusTrendDto> expectedResults = List.of(
                new TestStatusTrendDto(
                        "PASSED", 15, LocalDate.of(2026, 11, 13)
                ),
                new TestStatusTrendDto(
                        "FAILED", 5, LocalDate.of(2026, 11, 13)
                ),
                new TestStatusTrendDto(
                        "PASSED", 18, LocalDate.of(2026, 11, 14)
                ),
                new TestStatusTrendDto(
                        "FAILED", 2, LocalDate.of(2026, 11, 14)
                ),
                new TestStatusTrendDto(
                        "SKIPPED", 1, LocalDate.of(2026, 11, 14)
                )
        );

        when(testResultRepository.findTestStatusTrend(null, null, null))
                .thenReturn(expectedResults);

        // Act
        List<TestStatusTrendDto> actualResults =
                testResultService.getStatusTrendResultsWithExecutionDate(null, null, null);

        // Assert
        assertEquals(expectedResults, actualResults);

        verify(testResultRepository, times(1))
                .findTestStatusTrend(null,  null, null);
    }
    @Test
    void shouldReturnEmptyListWhenNoStatusTrendResultsExist() {
        // Arrange
        when(testResultRepository.findTestStatusTrend(null, null, null))
                .thenReturn(List.of());

        // Act
        List<TestStatusTrendDto> actualResults =
                testResultService.getStatusTrendResultsWithExecutionDate(null, null, null);

        // Assert
        assertTrue(actualResults.isEmpty());

        verify(testResultRepository, times(1))
                .findTestStatusTrend(null, null, null);
    }
    @Test
    void shouldPropagateExceptionWhenStatusTrendRepositoryFails() {
        // Arrange
        when(testResultRepository.findTestStatusTrend(null, null, null))
                .thenThrow(new DataAccessResourceFailureException(
                        "Database connection failed"
                ));

        // Act & Assert
        assertThrows(
                DataAccessResourceFailureException.class,
                () -> testResultService
                        .getStatusTrendResultsWithExecutionDate(null, null, null)
        );

        verify(testResultRepository, times(1))
                .findTestStatusTrend(null, null, null);
    }
    @Test
    void shouldReturnLatestTestResultsWithHistory() {
        // Arrange
        TestOverviewDto testResult1 = mock(TestOverviewDto.class);
        TestOverviewDto testResult2 = mock(TestOverviewDto.class);
        TestOverviewDto testResult3 = mock(TestOverviewDto.class);

        List<TestOverviewDto> expectedResults = List.of(
                testResult1,
                testResult2,
                testResult3
        );

        when(testResultRepository.findLatestTestResultsWithHistory(null, null, null))
                .thenReturn(expectedResults);

        // Act
        List<TestOverviewDto> actualResults =
                testResultService.getLatestTestResultsWithHistory(null, null, null);

        // Assert
        assertEquals(expectedResults, actualResults);

        verify(testResultRepository, times(1))
                .findLatestTestResultsWithHistory(null, null, null);
    }
    @Test
    void shouldReturnEmptyListWhenNoTestOverviewResultsExist() {
        // Arrange
        when(testResultRepository.findLatestTestResultsWithHistory(null, null, null))
                .thenReturn(List.of());

        // Act
        List<TestOverviewDto> actualResults =
                testResultService.getLatestTestResultsWithHistory(null, null, null);

        // Assert
        assertTrue(actualResults.isEmpty());

        verify(testResultRepository, times(1))
                .findLatestTestResultsWithHistory(null, null, null);
    }
    @Test
    void shouldPropagateExceptionWhenTestOverviewRepositoryFails() {
        // Arrange
        when(testResultRepository.findLatestTestResultsWithHistory(null, null, null))
                .thenThrow(new DataAccessResourceFailureException(
                        "Database connection failed"
                ));

        // Act & Assert
        assertThrows(
                DataAccessResourceFailureException.class,
                () -> testResultService.getLatestTestResultsWithHistory(null, null, null)
        );

        verify(testResultRepository, times(1))
                .findLatestTestResultsWithHistory(null, null, null);
    }
    @Test
    void shouldReturnAllApplications() {
        // Arrange
        ApplicationDisplayerDto application1 = mock(ApplicationDisplayerDto.class);
        ApplicationDisplayerDto application2 = mock(ApplicationDisplayerDto.class);
        List<ApplicationDisplayerDto> expectedApplications = List.of(application1, application2);

        when(testResultRepository.findAllApplications())
                .thenReturn(expectedApplications);

        // Act
        List<ApplicationDisplayerDto> actualApplications = testResultService.getAllApplications();

        // Assert
        assertEquals(expectedApplications, actualApplications);
        verify(testResultRepository).findAllApplications();
    }

    @Test
    void shouldReturnEmptyListWhenNoApplicationsAreFound() {
        // Arrange
        when(testResultRepository.findAllApplications())
                .thenReturn(List.of());

        // Act
        List<ApplicationDisplayerDto> actualApplications = testResultService.getAllApplications();

        // Assert
        assertTrue(actualApplications.isEmpty());
        verify(testResultRepository).findAllApplications();
    }

    @Test
    void shouldPropagateExceptionWhenApplicationQueryFails() {
        // Arrange
        when(testResultRepository.findAllApplications())
                .thenThrow(new DataAccessResourceFailureException(
                        "Database connection failed"
                ));

        // Act & Assert
        assertThrows(
                DataAccessResourceFailureException.class,
                () -> testResultService.getAllApplications()
        );
        verify(testResultRepository).findAllApplications();
    }

    @Test
    void shouldReturnDateRangeForSelectedApplication() {
        // Arrange
        Long applicationId = 42L;
        TestResultDateRangeDto expectedDateRange = mock(TestResultDateRangeDto.class);

        when(testResultRepository.findDateRange(applicationId))
                .thenReturn(expectedDateRange);

        // Act
        TestResultDateRangeDto actualDateRange =
                testResultService.findDateRange(applicationId);

        // Assert
        assertSame(expectedDateRange, actualDateRange);
        verify(testResultRepository).findDateRange(applicationId);
    }

    @Test
    void shouldReturnDateRangeForAllApplicationsWhenNoIdIsProvided() {
        // Arrange
        TestResultDateRangeDto expectedDateRange = mock(TestResultDateRangeDto.class);

        when(testResultRepository.findDateRange(null))
                .thenReturn(expectedDateRange);

        // Act
        TestResultDateRangeDto actualDateRange = testResultService.findDateRange(null);

        // Assert
        assertSame(expectedDateRange, actualDateRange);
        verify(testResultRepository).findDateRange(null);
    }

    @Test
    void shouldPropagateExceptionWhenDateRangeQueryFails() {
        // Arrange
        Long applicationId = 42L;

        when(testResultRepository.findDateRange(applicationId))
                .thenThrow(new DataAccessResourceFailureException(
                        "Database connection failed"
                ));

        // Act & Assert
        assertThrows(
                DataAccessResourceFailureException.class,
                () -> testResultService.findDateRange(applicationId)
        );

        verify(testResultRepository).findDateRange(applicationId);
    }
    @Test
    void shouldReturnTestStatusChangesForSelectedApplicationAndDateRange() {
        // Arrange
        Long applicationId = 42L;
        OffsetDateTime from = OffsetDateTime.parse("2026-12-01T00:00:00Z");
        OffsetDateTime to = OffsetDateTime.parse("2026-12-06T00:00:00Z");

        List<TestStatusChangesDto> expectedResults =
                List.of(mock(TestStatusChangesDto.class));

        when(testResultRepository.testStatusChanges(applicationId, from, to))
                .thenReturn(expectedResults);

        // Act
        List<TestStatusChangesDto> actualResults =
                testResultService.getTestStatusChanges(applicationId, from, to);

        // Assert
        assertEquals(expectedResults, actualResults);
        verify(testResultRepository).testStatusChanges(applicationId, from, to);
    }

    @Test
    void shouldReturnTestStatusChangesWhenNoFiltersAreProvided() {
        // Arrange
        List<TestStatusChangesDto> expectedResults =
                List.of(mock(TestStatusChangesDto.class));

        when(testResultRepository.testStatusChanges(null, null, null))
                .thenReturn(expectedResults);

        // Act
        List<TestStatusChangesDto> actualResults =
                testResultService.getTestStatusChanges(null, null, null);

        // Assert
        assertEquals(expectedResults, actualResults);
        verify(testResultRepository).testStatusChanges(null, null, null);
    }

    @Test
    void shouldReturnEmptyListWhenNoTestStatusChangesAreFound() {
        // Arrange
        Long applicationId = 42L;
        OffsetDateTime from = OffsetDateTime.parse("2026-12-01T00:00:00Z");
        OffsetDateTime to = OffsetDateTime.parse("2026-12-06T00:00:00Z");

        when(testResultRepository.testStatusChanges(applicationId, from, to))
                .thenReturn(List.of());

        // Act
        List<TestStatusChangesDto> actualResults =
                testResultService.getTestStatusChanges(applicationId, from, to);

        // Assert
        assertTrue(actualResults.isEmpty());
        verify(testResultRepository).testStatusChanges(applicationId, from, to);
    }

    @Test
    void shouldPropagateExceptionWhenTestStatusChangesQueryFails() {
        // Arrange
        when(testResultRepository.testStatusChanges(null, null, null))
                .thenThrow(new DataAccessResourceFailureException(
                        "Database connection failed"
                ));

        // Act & Assert
        assertThrows(
                DataAccessResourceFailureException.class,
                () -> testResultService.getTestStatusChanges(null, null, null)
        );

        verify(testResultRepository).testStatusChanges(null, null, null);
    }

    @Test
    void shouldReturnTestDetailsAndExecutionHistoryForSelectedResult() {
        // Arrange
        Long testResultId = 197L;
        TestDetailDto latestExecution = mock(TestDetailDto.class);
        TestDetailDto selectedExecution = mock(TestDetailDto.class);
        List<TestDetailDto> expectedDetails = List.of(
                latestExecution,
                selectedExecution
        );

        when(testResultRepository.findDetailsById(testResultId))
                .thenReturn(expectedDetails);

        // Act
        List<TestDetailDto> actualDetails =
                testResultService.getTestDetailsById(testResultId);

        // Assert
        assertEquals(expectedDetails, actualDetails);
        verify(testResultRepository).findDetailsById(testResultId);
    }

    @Test
    void shouldReturnEmptyListWhenNoTestDetailsAreFound() {
        // Arrange
        Long testResultId = 999L;

        when(testResultRepository.findDetailsById(testResultId))
                .thenReturn(List.of());

        // Act
        List<TestDetailDto> actualDetails =
                testResultService.getTestDetailsById(testResultId);

        // Assert
        assertTrue(actualDetails.isEmpty());
        verify(testResultRepository).findDetailsById(testResultId);
    }

    @Test
    void shouldPropagateExceptionWhenTestDetailsQueryFails() {
        // Arrange
        Long testResultId = 197L;

        when(testResultRepository.findDetailsById(testResultId))
                .thenThrow(new DataAccessResourceFailureException(
                        "Database connection failed"
                ));

        // Act & Assert
        assertThrows(
                DataAccessResourceFailureException.class,
                () -> testResultService.getTestDetailsById(testResultId)
        );

        verify(testResultRepository).findDetailsById(testResultId);
    }
}
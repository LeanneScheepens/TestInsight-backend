package nl.testinsight.backend.common.ai.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import nl.testinsight.backend.common.ai.dto.AiTestContextDto;
import nl.testinsight.backend.common.ai.dto.AiTestHistoryDto;
import nl.testinsight.backend.common.ai.repository.AiTestContextRepository;
import nl.testinsight.backend.common.ai.service.AiTestContextService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiTestContextServiceTest {

    @Mock
    private AiTestContextRepository aiTestContextRepository;

    private AiTestContextService aiTestContextService;

    @BeforeEach
    void setUp() {
        aiTestContextService = new AiTestContextService(aiTestContextRepository);
    }

    @Test
    void shouldReturnContextWhenTestHasFailed() {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("FAILED");

        when(aiTestContextRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.of(testContext));

        // Act
        AiTestContextDto result =
                aiTestContextService.getFailedTestContext(testResultId);

        // Assert
        assertEquals(testContext, result);

        verify(aiTestContextRepository)
                .findAiTestContextById(testResultId);
    }

    @Test
    void shouldThrowExceptionWhenTestResultDoesNotExist() {

        // Arrange
        Integer testResultId = 999;

        when(aiTestContextRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.empty());

        // Act
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> aiTestContextService.getFailedTestContext(testResultId)
        );

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Test result not found", exception.getReason());
    }

    @Test
    void shouldRejectPassedTestResult() {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("PASSED");

        when(aiTestContextRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.of(testContext));

        // Act
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> aiTestContextService.getFailedTestContext(testResultId)
        );

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());

        assertEquals(
                "AI analysis is only available for failed tests",
                exception.getReason()
        );
    }

    // Creates reusable test data for different test statuses.
    private AiTestContextDto createTestContext(String status) {

        return new AiTestContextDto(
                248,
                1,
                UUID.randomUUID(),
                4,
                "ParaBank",
                "Verify bill payment successfully",
                "CUCUMBER",
                status,
                "FAILED".equals(status)
                        ? "Bill payment should be completed successfully"
                        : null,
                "FAILED".equals(status)
                        ? "Intentional Bill Payment failure"
                        : null,
                LocalDateTime.of(2026, 12, 15, 10, 36)
        );
    }

    @Test
    void shouldReturnPreviousTestResults() {

        // Arrange
        Integer testResultId = 248;

        List<AiTestHistoryDto> history = List.of(
                new AiTestHistoryDto(
                        243,
                        UUID.randomUUID(),
                        "FAILED",
                        "Bill payment should be completed successfully",
                        "Intentional Bill Payment failure",
                        LocalDateTime.of(2026, 12, 15, 9, 50)
                ),
                new AiTestHistoryDto(
                        238,
                        UUID.randomUUID(),
                        "PASSED",
                        null,
                        null,
                        LocalDateTime.of(2026, 12, 15, 9, 31)
                )
        );

        when(aiTestContextRepository.findTestHistoryByTestResultId(testResultId))
                .thenReturn(history);

        // Act
        List<AiTestHistoryDto> result =
                aiTestContextService.getTestHistory(testResultId);

        // Assert
        assertEquals(2, result.size());
        assertEquals(history, result);
        assertEquals("FAILED", result.get(0).status());
        assertEquals("PASSED", result.get(1).status());

        verify(aiTestContextRepository)
                .findTestHistoryByTestResultId(testResultId);
    }

    @Test
    void shouldReturnEmptyListWhenNoTestHistoryExists() {

        // Arrange
        Integer testResultId = 248;

        when(aiTestContextRepository.findTestHistoryByTestResultId(testResultId))
                .thenReturn(List.of());

        // Act
        List<AiTestHistoryDto> result =
                aiTestContextService.getTestHistory(testResultId);

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());

        verify(aiTestContextRepository)
                .findTestHistoryByTestResultId(testResultId);
    }
}

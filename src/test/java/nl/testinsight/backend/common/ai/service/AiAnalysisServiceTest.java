package nl.testinsight.backend.common.ai.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import nl.testinsight.backend.common.ai.dto.AiAnalysisResponseDto;
import nl.testinsight.backend.common.ai.dto.AiGeneratedAnalysisDto;
import nl.testinsight.backend.common.ai.dto.AiSourceCodeDto;
import nl.testinsight.backend.common.ai.dto.AiTestContextDto;
import nl.testinsight.backend.common.ai.dto.AiTestHistoryDto;
import nl.testinsight.backend.common.ai.service.*;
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
class AiAnalysisServiceTest {

    private static final String MODEL_NAME = "fontys-deepseek-v4.1-flash";
    private static final LocalDateTime CREATED_AT =
            LocalDateTime.of(2026, 12, 16, 9, 15);

    @Mock
    private AiTestContextService aiTestContextService;
    @Mock
    private SourceCodeRetrievalService sourceCodeRetrievalService;
    @Mock
    private AiAnalysisStorageService aiAnalysisStorageService;
    @Mock
    private AiPromptService aiPromptService;
    @Mock
    private AiGenerationService aiGenerationService;

    private AiAnalysisService aiAnalysisService;

    @BeforeEach
    void setUp() {

        aiAnalysisService = new AiAnalysisService(
                aiTestContextService,
                sourceCodeRetrievalService,
                aiAnalysisStorageService,
                aiPromptService,
                aiGenerationService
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

    // The AI service returns structured data without database fields.
    private AiGeneratedAnalysisDto createGeneratedAnalysis() {
        return new AiGeneratedAnalysisDto(
                "The bill payment test failed.",
                List.of("The test deliberately throws an error."),
                List.of("BillPayStepDefinition.js contains a throw statement."),
                "The previous execution failed at the same step.",
                null
        );
    }

    // Include the fields that the database adds to the analysis.
    private AiAnalysisResponseDto expectedResponse(
            Integer testResultId, AiGeneratedAnalysisDto analysis) {
        return new AiAnalysisResponseDto(
                testResultId,
                analysis.failureSummary(),
                analysis.possibleCauses(),
                analysis.supportingEvidence(),
                analysis.relevantTestHistory(),
                analysis.uncertainty(),
                MODEL_NAME,
                CREATED_AT
        );
    }

    @Test
    void shouldGenerateFailureAnalysisUsingRetrievedContext() {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("FAILED");

        List<AiTestHistoryDto> history = List.of(
                new AiTestHistoryDto(
                        243,
                        UUID.randomUUID(),
                        "FAILED",
                        "Bill payment should be completed successfully",
                        "Intentional Bill Payment failure",
                        LocalDateTime.of(2026, 12, 15, 9, 50)
                )
        );

        List<AiSourceCodeDto> sourceCode = List.of(
                new AiSourceCodeDto(
                        "BillPayStepDefinition.js",
                        "features/stepdefinitions/BillPayStepDefinition.js",
                        "abc123",
                        0,
                        "throw new Error('Intentional failure');",
                        0.75
                )
        );

        String systemPrompt = "You are a software testing assistant.";
        String userPrompt = "Explain the failed bill payment test.";

        AiGeneratedAnalysisDto expectedAnalysis = createGeneratedAnalysis();

        when(aiTestContextService.getFailedTestContext(testResultId))
                .thenReturn(testContext);

        when(aiAnalysisStorageService.findExistingAnalysis(testResultId))
                .thenReturn(Optional.empty());

        when(aiTestContextService.getTestHistory(testResultId))
                .thenReturn(history);

        when(sourceCodeRetrievalService.getRelevantSourceCode(testContext))
                .thenReturn(sourceCode);

        // Mock the generated prompts.
        when(aiPromptService.buildSystemPrompt())
                .thenReturn(systemPrompt);

        when(aiPromptService.buildUserPrompt(
                testContext, history, sourceCode
        )).thenReturn(userPrompt);

        // Mock the AI response.
        when(aiGenerationService.generateAnalysis(
                systemPrompt, userPrompt
        )).thenReturn(expectedAnalysis);

        when(aiAnalysisStorageService.saveAnalysis(testResultId, expectedAnalysis))
                .thenReturn(expectedResponse(testResultId, expectedAnalysis));

        // Act
        AiAnalysisResponseDto result =
                aiAnalysisService.analyseTestFailure(testResultId, true);

        // Assert
        assertEquals(expectedResponse(testResultId, expectedAnalysis), result);

        verify(aiTestContextService).getFailedTestContext(testResultId);
        verify(aiTestContextService).getTestHistory(testResultId);
        verify(sourceCodeRetrievalService).getRelevantSourceCode(testContext);

        verify(aiPromptService)
                .buildUserPrompt(testContext, history, sourceCode);

        verify(aiGenerationService)
                .generateAnalysis(systemPrompt, userPrompt);

        verify(aiAnalysisStorageService)
                .saveAnalysis(testResultId, expectedAnalysis);
    }

    @Test
    void shouldNotGenerateAnalysisForPassedTest() {

        // Arrange
        Integer testResultId = 248;

        when(aiTestContextService.getFailedTestContext(testResultId))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST));

        // Act & Assert
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> aiAnalysisService.analyseTestFailure(testResultId, true)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());

        verifyNoInteractions(aiAnalysisStorageService, sourceCodeRetrievalService,
                aiPromptService, aiGenerationService);
    }

    @Test
    void shouldNotGenerateAnalysisWhenTestResultDoesNotExist() {

        // Arrange
        Integer testResultId = 999;

        when(aiTestContextService.getFailedTestContext(testResultId))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));

        // Act & Assert
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> aiAnalysisService.analyseTestFailure(testResultId, true)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());

        verifyNoInteractions(aiAnalysisStorageService, sourceCodeRetrievalService,
                aiPromptService, aiGenerationService);
    }

    @Test
    void shouldReturnStoredAnalysisWithoutCallingAiModel() {

        // Arrange
        Integer testResultId = 248;

        AiAnalysisResponseDto expectedAnalysis =
                expectedResponse(testResultId, createGeneratedAnalysis());

        when(aiAnalysisStorageService.findExistingAnalysis(testResultId))
                .thenReturn(Optional.of(expectedAnalysis));

        // Act
        AiAnalysisResponseDto result =
                aiAnalysisService.analyseTestFailure(testResultId, true);

        // Assert
        assertEquals(expectedAnalysis, result);

        verify(aiTestContextService).getFailedTestContext(testResultId);
        verify(aiTestContextService, never()).getTestHistory(testResultId);
        verify(aiAnalysisStorageService).findExistingAnalysis(testResultId);
        verify(aiAnalysisStorageService, never()).saveAnalysis(any(), any());
        verifyNoInteractions(sourceCodeRetrievalService, aiPromptService, aiGenerationService);
    }

    @Test
    void shouldGenerateOnlyOneAnalysisForSimultaneousRequests()
            throws Exception {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("FAILED");

        AiGeneratedAnalysisDto expectedAnalysis = new AiGeneratedAnalysisDto(
                "The bill payment test failed.",
                List.of(),
                List.of(),
                null,
                "No source code or history is available."
        );

        CountDownLatch analysisStarted = new CountDownLatch(1);
        CountDownLatch finishAnalysis = new CountDownLatch(1);

        when(aiTestContextService.getFailedTestContext(testResultId))
                .thenReturn(testContext);

        when(aiAnalysisStorageService.findExistingAnalysis(testResultId))
                .thenReturn(Optional.empty());

        when(aiTestContextService.getTestHistory(testResultId))
                .thenReturn(List.of());

        when(sourceCodeRetrievalService.getRelevantSourceCode(testContext))
                .thenReturn(List.of());

        when(aiPromptService.buildSystemPrompt())
                .thenReturn("System prompt");

        when(aiPromptService.buildUserPrompt(
                testContext, List.of(), List.of()
        )).thenReturn("User prompt");

        when(aiAnalysisStorageService.saveAnalysis(testResultId, expectedAnalysis))
                .thenReturn(expectedResponse(testResultId, expectedAnalysis));

        // Simulate an AI request that is still being processed.
        when(aiGenerationService.generateAnalysis(
                "System prompt", "User prompt"
        )).thenAnswer(invocation -> {

            analysisStarted.countDown();

            if (!finishAnalysis.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Test timeout");
            }

            return expectedAnalysis;
        });

        // Create two requests for the same test result.
        FutureTask<AiAnalysisResponseDto> firstRequest = new FutureTask<>(
                () -> aiAnalysisService.analyseTestFailure(testResultId, true)
        );

        FutureTask<AiAnalysisResponseDto> secondRequest = new FutureTask<>(
                () -> aiAnalysisService.analyseTestFailure(testResultId, true)
        );

        Thread firstThread = new Thread(firstRequest);
        Thread secondThread = new Thread(secondRequest);

        try {
            // Start the first request.
            firstThread.start();

            assertTrue(analysisStarted.await(5, TimeUnit.SECONDS));

            // Start the second request while the first is still running.
            secondThread.start();

            long deadline = System.nanoTime()
                    + TimeUnit.SECONDS.toNanos(5);

            // Wait until the second request is waiting for the first.
            while (secondThread.getState() != Thread.State.WAITING
                    && !secondRequest.isDone()
                    && System.nanoTime() < deadline) {

                Thread.sleep(10);
            }

            assertEquals(Thread.State.WAITING, secondThread.getState());

        } finally {
            // Allow the simulated AI request to finish.
            finishAnalysis.countDown();
        }

        // Assert that both requests receive the same analysis.
        assertEquals(
                expectedResponse(testResultId, expectedAnalysis),
                firstRequest.get(5, TimeUnit.SECONDS)
        );

        assertEquals(
                expectedResponse(testResultId, expectedAnalysis),
                secondRequest.get(5, TimeUnit.SECONDS)
        );

        // Verify that the AI model is called only once.
        verify(aiGenerationService, times(1))
                .generateAnalysis("System prompt", "User prompt");

        // Verify that the analysis is stored only once.
        verify(aiAnalysisStorageService, times(1))
                .saveAnalysis(testResultId, expectedAnalysis);
    }

    @Test
    void shouldReturnExistingAnalysisWithoutCallingAi() {

        // Arrange
        Integer testResultId = 248;

        AiAnalysisResponseDto expectedAnalysis =
                expectedResponse(testResultId, createGeneratedAnalysis());

        when(aiAnalysisStorageService.findExistingAnalysis(testResultId))
                .thenReturn(Optional.of(expectedAnalysis));

        // Act
        Optional<AiAnalysisResponseDto> result =
                aiAnalysisService.getExistingAnalysis(testResultId);

        // Assert
        assertEquals(Optional.of(expectedAnalysis), result);

        verify(aiTestContextService).getFailedTestContext(testResultId);
        verify(aiTestContextService, never()).getTestHistory(testResultId);
        verify(aiAnalysisStorageService).findExistingAnalysis(testResultId);
        verify(aiAnalysisStorageService, never()).saveAnalysis(any(), any());
        verifyNoInteractions(sourceCodeRetrievalService, aiPromptService, aiGenerationService);
    }

    @Test
    void shouldReturnEmptyWhenNoAnalysisExistsWithoutCallingAi() {

        // Arrange
        Integer testResultId = 248;

        when(aiAnalysisStorageService.findExistingAnalysis(testResultId))
                .thenReturn(Optional.empty());

        // Act
        Optional<AiAnalysisResponseDto> result =
                aiAnalysisService.getExistingAnalysis(testResultId);

        // Assert
        assertTrue(result.isEmpty());

        verify(aiTestContextService).getFailedTestContext(testResultId);
        verify(aiTestContextService, never()).getTestHistory(testResultId);
        verify(aiAnalysisStorageService).findExistingAnalysis(testResultId);
        verify(aiAnalysisStorageService, never()).saveAnalysis(any(), any());
        verifyNoInteractions(sourceCodeRetrievalService, aiPromptService, aiGenerationService);
    }

    @Test
    void shouldRequireConfirmationBeforeCheckingForStoredAnalysis() {

        // Arrange
        Integer testResultId = 248;

        // Act
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> aiAnalysisService.analyseTestFailure(testResultId, false)
        );

        // Assert
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());

        assertEquals(
                "Generating a new AI analysis requires confirmation "
                        + "because it consumes AI credits.",
                exception.getReason()
        );

        verifyNoInteractions(aiTestContextService, aiAnalysisStorageService,
                sourceCodeRetrievalService, aiPromptService, aiGenerationService);
    }
}

package nl.testinsight.backend.ai.service;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import nl.testinsight.backend.ai.dto.AiAnalysisResponseDto;
import nl.testinsight.backend.ai.dto.AiGeneratedAnalysisDto;
import nl.testinsight.backend.ai.dto.AiSourceCodeDto;
import nl.testinsight.backend.ai.dto.AiTestContextDto;
import nl.testinsight.backend.ai.dto.AiTestHistoryDto;
import nl.testinsight.backend.ai.entity.AiAnalysisEntity;
import nl.testinsight.backend.ai.mapper.AiAnalysisMapper;
import nl.testinsight.backend.ai.repository.AiAnalysisRepository;
import nl.testinsight.backend.ai.repository.AiAnalysisStorageRepository;
import nl.testinsight.backend.common.entity.TestResultEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiAnalysisServiceTest {

    private static final String MODEL_NAME = "fontys-deepseek-v4.1-flash";
    private static final LocalDateTime CREATED_AT =
            LocalDateTime.of(2026, 12, 16, 9, 15);

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private AiAnalysisRepository aiAnalysisRepository;
    @Mock
    private EmbeddingModel embeddingModel;
    @Mock
    private AiPromptService aiPromptService;
    @Mock
    private AiGenerationService aiGenerationService;
    @Mock
    private AiAnalysisStorageRepository aiAnalysisStorageRepository;
    @Mock
    private EntityManager entityManager;

    private AiAnalysisService aiAnalysisService;

    @BeforeEach
    void setUp() {

        // Initialise the service with mocked dependencies
        // and fixed configuration values.
        aiAnalysisService = new AiAnalysisService(
                aiAnalysisRepository,
                embeddingModel,
                aiPromptService,
                aiGenerationService,
                aiAnalysisStorageRepository,
                entityManager,
                0.32,
                5,
                MODEL_NAME,
                new AiAnalysisMapper(objectMapper)
        );
    }

    @Test
    void shouldReturnContextWhenTestHasFailed() {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("FAILED");

        when(aiAnalysisRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.of(testContext));

        // Act
        AiTestContextDto result =
                aiAnalysisService.getFailedTestContext(testResultId);

        // Assert
        assertEquals(testContext, result);

        verify(aiAnalysisRepository)
                .findAiTestContextById(testResultId);
    }

    @Test
    void shouldThrowExceptionWhenTestResultDoesNotExist() {

        // Arrange
        Integer testResultId = 999;

        when(aiAnalysisRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.empty());

        // Act & Assert
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> aiAnalysisService.getFailedTestContext(testResultId)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Test result not found", exception.getReason());
    }

    @Test
    void shouldRejectPassedTestResult() {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("PASSED");

        when(aiAnalysisRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.of(testContext));

        // Act & Assert
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> aiAnalysisService.getFailedTestContext(testResultId)
        );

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

        when(aiAnalysisRepository.findTestHistoryByTestResultId(testResultId))
                .thenReturn(history);

        // Act
        List<AiTestHistoryDto> result =
                aiAnalysisService.getTestHistory(testResultId);

        // Assert
        assertEquals(2, result.size());
        assertEquals(history, result);
        assertEquals("FAILED", result.get(0).status());
        assertEquals("PASSED", result.get(1).status());

        verify(aiAnalysisRepository)
                .findTestHistoryByTestResultId(testResultId);
    }

    @Test
    void shouldReturnEmptyListWhenNoTestHistoryExists() {

        // Arrange
        Integer testResultId = 248;

        when(aiAnalysisRepository.findTestHistoryByTestResultId(testResultId))
                .thenReturn(List.of());

        // Act
        List<AiTestHistoryDto> result =
                aiAnalysisService.getTestHistory(testResultId);

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());

        verify(aiAnalysisRepository)
                .findTestHistoryByTestResultId(testResultId);
    }

    @Test
    void shouldBuildSearchQueryWithAllAvailableInformation() {

        // Arrange
        AiTestContextDto testContext = createTestContext("FAILED");

        // Act
        String result = aiAnalysisService.buildSearchQuery(testContext);

        // Assert
        String expected = """
            Test name: Verify bill payment successfully
            Failed step: Bill payment should be completed successfully
            Error message: Intentional Bill Payment failure
            """.trim();

        assertEquals(expected, result);
    }

    @Test
    void shouldExcludeStackTraceFromSearchQuery() {

        // Arrange
        AiTestContextDto testContext = new AiTestContextDto(
                248,
                1,
                UUID.randomUUID(),
                4,
                "ParaBank",
                "Verify bill payment successfully",
                "CUCUMBER",
                "FAILED",
                "Bill payment should be completed successfully",
                """
                Error: Intentional Bill Payment failure
                    at BillPayStepDefinition.js:57:11
                """,
                LocalDateTime.now()
        );

        // Act
        String result = aiAnalysisService.buildSearchQuery(testContext);

        // Assert
        assertTrue(result.contains("Error: Intentional Bill Payment failure"));
        assertFalse(result.contains("BillPayStepDefinition.js"));
        assertFalse(result.contains("57:11"));
    }

    @Test
    void shouldBuildSearchQueryWhenFailureDetailsAreMissing() {

        // Arrange
        AiTestContextDto testContext = new AiTestContextDto(
                248,
                1,
                UUID.randomUUID(),
                4,
                "ParaBank",
                "Verify bill payment successfully",
                "CUCUMBER",
                "FAILED",
                null,
                null,
                LocalDateTime.now()
        );

        // Act
        String result = aiAnalysisService.buildSearchQuery(testContext);

        // Assert
        assertEquals(
                "Test name: Verify bill payment successfully",
                result
        );
    }

    @Test
    void shouldGenerateEmbeddingFromSearchQuery() {

        // Arrange
        AiTestContextDto testContext = createTestContext("FAILED");

        String expectedQuery = """
            Test name: Verify bill payment successfully
            Failed step: Bill payment should be completed successfully
            Error message: Intentional Bill Payment failure
            """.trim();

        float[] expectedEmbedding = new float[384];
        expectedEmbedding[0] = 0.35f;
        expectedEmbedding[1] = -0.14f;

        when(embeddingModel.embed(expectedQuery))
                .thenReturn(expectedEmbedding);

        // Act
        float[] result =
                aiAnalysisService.generateSearchEmbedding(testContext);

        // Assert
        assertNotNull(result);
        assertEquals(384, result.length);
        assertArrayEquals(expectedEmbedding, result);

        verify(embeddingModel).embed(expectedQuery);
    }

    @Test
    void shouldRetrieveRelevantSourceCodeForSelectedTestRun() {

        // Arrange
        AiTestContextDto testContext = createTestContext("FAILED");

        float[] embedding = new float[384];
        embedding[0] = 0.35f;
        embedding[1] = -0.14f;

        String embeddingString = Arrays.toString(embedding);

        List<AiSourceCodeDto> sourceCode = List.of(
                new AiSourceCodeDto(
                        "BillPayStepDefinition.js",
                        "features/stepdefinitions/BillPayStepDefinition.js",
                        "abc123",
                        0,
                        "throw new Error('Intentional failure');",
                        0.89
                ),
                new AiSourceCodeDto(
                        "BillPayPage.js",
                        "pages/BillPayPage.js",
                        "def456",
                        0,
                        "await this.sendPaymentButton.click();",
                        0.76
                )
        );

        when(embeddingModel.embed(anyString()))
                .thenReturn(embedding);

        when(aiAnalysisRepository.findRelevantSourceCode(
                testContext.runId(),
                testContext.applicationId(),
                embeddingString,
                5,
                0.32
        )).thenReturn(sourceCode);

        // Act
        List<AiSourceCodeDto> result =
                aiAnalysisService.getRelevantSourceCode(testContext);

        // Assert
        assertEquals(2, result.size());
        assertEquals(sourceCode, result);

        assertEquals("BillPayStepDefinition.js", result.get(0).fileName());
        assertEquals(0.89, result.get(0).similarityScore());

        verify(embeddingModel).embed(anyString());

        verify(aiAnalysisRepository).findRelevantSourceCode(
                testContext.runId(),
                testContext.applicationId(),
                embeddingString,
                5,
                0.32
        );
    }

    @Test
    void shouldReturnEmptyListWhenNoSourceCodeIsAvailable() {

        // Arrange
        AiTestContextDto testContext = createTestContext("FAILED");

        float[] embedding = new float[384];
        embedding[0] = 0.35f;

        String embeddingString = Arrays.toString(embedding);

        when(embeddingModel.embed(anyString()))
                .thenReturn(embedding);

        when(aiAnalysisRepository.findRelevantSourceCode(
                eq(testContext.runId()),
                eq(testContext.applicationId()),
                anyString(),
                eq(5),
                eq(0.32)
        )).thenReturn(List.of());

        // Act
        List<AiSourceCodeDto> result =
                aiAnalysisService.getRelevantSourceCode(testContext);

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());

        verify(aiAnalysisRepository).findRelevantSourceCode(
                testContext.runId(),
                testContext.applicationId(),
                embeddingString,
                5,
                0.32
        );
    }

    @Test
    void shouldExtractSourceFilePathFromWindowsStackTrace() {

        // Arrange
        String errorMessage = """
            Error: Intentional Bill Payment failure
            at AllureCucumberWorld.<anonymous>
            (C:\\Users\\test\\playwright-parabank\\features\\stepDefinitions\\BillPayStepDefinition.js:57:11)
            """;

        // Act
        List<String> result =
                aiAnalysisService.extractSourceFilePaths(errorMessage);

        // Assert
        assertEquals(1, result.size());

        assertEquals(
                "features/stepDefinitions/BillPayStepDefinition.js",
                result.get(0)
        );
    }

    @Test
    void shouldExtractSourceFilePathFromLinuxStackTrace() {

        // Arrange
        String errorMessage = """
            Error: Payment failed
            at /home/project/pages/BillPayPage.js:25:10
            """;

        // Act
        List<String> result =
                aiAnalysisService.extractSourceFilePaths(errorMessage);

        // Assert
        assertEquals(1, result.size());
        assertEquals("pages/BillPayPage.js", result.get(0));
    }

    @Test
    void shouldRemoveDuplicateSourceFilePaths() {

        // Arrange
        String errorMessage = """
            Error: Payment failed
            at /project/pages/BillPayPage.js:25:10
            at /project/pages/BillPayPage.js:30:15
            at /project/utils/WaitUtils.js:12:5
            """;

        // Act
        List<String> result =
                aiAnalysisService.extractSourceFilePaths(errorMessage);

        // Assert
        assertEquals(2, result.size());
        assertEquals("pages/BillPayPage.js", result.get(0));
        assertEquals("utils/WaitUtils.js", result.get(1));
    }

    @Test
    void shouldReturnEmptyListWhenNoSourceFilePathExists() {

        // Arrange
        String errorMessage = "Error: Payment failed";

        // Act
        List<String> result =
                aiAnalysisService.extractSourceFilePaths(errorMessage);

        // Assert
        assertTrue(result.isEmpty());
    }

    @Test
    void shouldReturnEmptyListWhenErrorMessageIsMissing() {

        // Act & Assert
        assertTrue(aiAnalysisService.extractSourceFilePaths(null).isEmpty());
        assertTrue(aiAnalysisService.extractSourceFilePaths("").isEmpty());
        assertTrue(aiAnalysisService.extractSourceFilePaths("   ").isEmpty());
    }

    // Creates a failed test result containing a stack trace.
    private AiTestContextDto createTestContextWithStackTrace() {

        return new AiTestContextDto(
                248,
                1,
                UUID.randomUUID(),
                4,
                "ParaBank",
                "Verify bill payment successfully",
                "CUCUMBER",
                "FAILED",
                "Bill payment should be completed successfully",
                """
                Error: Intentional Bill Payment failure
                    at /project/features/stepDefinitions/BillPayStepDefinition.js:57:11
                """,
                LocalDateTime.now()
        );
    }

    @Test
    void shouldPrioritizeSourceCodeFromStackTrace() {

        // Arrange
        AiTestContextDto testContext = createTestContextWithStackTrace();

        AiSourceCodeDto exactMatch = new AiSourceCodeDto(
                "BillPayStepDefinition.js",
                "features/stepdefinitions/BillPayStepDefinition.js",
                "abc123",
                0,
                "throw new Error('Intentional failure');",
                null
        );

        AiSourceCodeDto similarMatch = new AiSourceCodeDto(
                "billpay.feature",
                "features/billpay.feature",
                "def456",
                0,
                "Feature: Bill Payment",
                0.89
        );

        when(aiAnalysisRepository.findSourceCodeByFilePath(
                testContext.runId(),
                testContext.applicationId(),
                "features/stepDefinitions/BillPayStepDefinition.js"
        )).thenReturn(List.of(exactMatch));

        when(embeddingModel.embed(anyString()))
                .thenReturn(new float[384]);

        when(aiAnalysisRepository.findRelevantSourceCode(
                eq(testContext.runId()),
                eq(testContext.applicationId()),
                anyString(),
                eq(5),
                eq(0.32)
        )).thenReturn(List.of(similarMatch));

        // Act
        List<AiSourceCodeDto> result =
                aiAnalysisService.getRelevantSourceCode(testContext);

        // Assert
        assertEquals(2, result.size());
        assertEquals(exactMatch, result.get(0));
        assertEquals(similarMatch, result.get(1));
    }

    @Test
    void shouldPreventDuplicateSourceCodeChunks() {

        // Arrange
        AiTestContextDto testContext = createTestContextWithStackTrace();

        AiSourceCodeDto exactMatch = new AiSourceCodeDto(
                "BillPayStepDefinition.js",
                "features/stepdefinitions/BillPayStepDefinition.js",
                "abc123",
                0,
                "throw new Error('Intentional failure');",
                null
        );

        AiSourceCodeDto similarMatch = new AiSourceCodeDto(
                "BillPayStepDefinition.js",
                "features/stepdefinitions/BillPayStepDefinition.js",
                "abc123",
                0,
                "throw new Error('Intentional failure');",
                0.85
        );

        when(aiAnalysisRepository.findSourceCodeByFilePath(
                testContext.runId(),
                testContext.applicationId(),
                "features/stepDefinitions/BillPayStepDefinition.js"
        )).thenReturn(List.of(exactMatch));

        when(embeddingModel.embed(anyString()))
                .thenReturn(new float[384]);

        when(aiAnalysisRepository.findRelevantSourceCode(
                eq(testContext.runId()),
                eq(testContext.applicationId()),
                anyString(),
                eq(5),
                eq(0.32)
        )).thenReturn(List.of(similarMatch));

        // Act
        List<AiSourceCodeDto> result =
                aiAnalysisService.getRelevantSourceCode(testContext);

        // Assert
        assertEquals(1, result.size());
        assertEquals(exactMatch, result.get(0));
    }

    @Test
    void shouldLimitSourceCodeToFiveChunks() {

        // Arrange
        AiTestContextDto testContext = createTestContextWithStackTrace();

        List<AiSourceCodeDto> chunks = new java.util.ArrayList<>();

        for (int i = 0; i < 7; i++) {

            chunks.add(new AiSourceCodeDto(
                    "BillPayStepDefinition.js",
                    "features/stepdefinitions/BillPayStepDefinition.js",
                    "abc123",
                    i,
                    "Source code chunk " + i,
                    null
            ));
        }

        when(aiAnalysisRepository.findSourceCodeByFilePath(
                testContext.runId(),
                testContext.applicationId(),
                "features/stepDefinitions/BillPayStepDefinition.js"
        )).thenReturn(chunks);

        // Act
        List<AiSourceCodeDto> result =
                aiAnalysisService.getRelevantSourceCode(testContext);

        // Assert
        assertEquals(5, result.size());
        assertEquals(chunks.subList(0, 5), result);

        // No embedding is needed when enough exact matches are available.
        verifyNoInteractions(embeddingModel);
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

    // JPA normally assigns the test result ID.
    private TestResultEntity testResultReference(Integer testResultId) {
        TestResultEntity reference = mock(TestResultEntity.class);
        when(reference.getId()).thenReturn(testResultId);
        return reference;
    }

    // Simulate the timestamp assigned when the entity is saved.
    private AiAnalysisEntity withTimestamp(AiAnalysisEntity entity) {
        AiAnalysisEntity saved = spy(entity);
        doReturn(CREATED_AT).when(saved).getCreatedAt();
        return saved;
    }

    private AiAnalysisEntity createStoredAnalysis(Integer testResultId) {
        AiAnalysisEntity entity = new AiAnalysisEntity();
        entity.setTestResultEntity(testResultReference(testResultId));
        entity.setModelName(MODEL_NAME);
        entity.setAnalysis(objectMapper.writeValueAsString(createGeneratedAnalysis()));
        return withTimestamp(entity);
    }

    // Return the submitted data so the real mapper can read the stored JSON.
    private void mockSave() {
        when(aiAnalysisStorageRepository.save(any(AiAnalysisEntity.class)))
                .thenAnswer(invocation -> {
                    AiAnalysisEntity entity = invocation.getArgument(0);
                    return withTimestamp(entity);
                });
    }

    @Test
    void shouldGenerateFailureAnalysisUsingRetrievedContext() {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("FAILED");

        // Simulate that no previous analysis exists.
        when(aiAnalysisStorageRepository.findByTestResultEntity_Id(
                testResultId
        )).thenReturn(Optional.empty());

        // Mock the reference to the existing test result.
        TestResultEntity testResultEntity = testResultReference(testResultId);
        mockSave();

        when(entityManager.getReference(
                TestResultEntity.class,
                testResultId
        )).thenReturn(testResultEntity);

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

        float[] embedding = new float[384];
        embedding[0] = 0.35f;

        String systemPrompt = "You are a software testing assistant.";
        String userPrompt = "Explain the failed bill payment test.";

        AiGeneratedAnalysisDto expectedAnalysis = createGeneratedAnalysis();

        // Mock the selected test result.
        when(aiAnalysisRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.of(testContext));

        // Mock the historical test results.
        when(aiAnalysisRepository.findTestHistoryByTestResultId(testResultId))
                .thenReturn(history);

        // Mock the embedding generation.
        when(embeddingModel.embed(anyString()))
                .thenReturn(embedding);

        // Mock the similarity search.
        when(aiAnalysisRepository.findRelevantSourceCode(
                testContext.runId(),
                testContext.applicationId(),
                Arrays.toString(embedding),
                5,
                0.32
        )).thenReturn(sourceCode);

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

        // Act
        AiAnalysisResponseDto result =
                aiAnalysisService.analyseTestFailure(testResultId, true);

        // Assert
        assertEquals(expectedResponse(testResultId, expectedAnalysis), result);

        verify(aiAnalysisRepository)
                .findAiTestContextById(testResultId);

        verify(aiAnalysisRepository)
                .findTestHistoryByTestResultId(testResultId);

        verify(aiPromptService)
                .buildUserPrompt(testContext, history, sourceCode);

        verify(aiGenerationService)
                .generateAnalysis(systemPrompt, userPrompt);
        // Verify that the generated analysis is stored correctly.
        ArgumentCaptor<AiAnalysisEntity> analysisCaptor =
                ArgumentCaptor.forClass(AiAnalysisEntity.class);

        verify(aiAnalysisStorageRepository)
                .save(analysisCaptor.capture());

        AiAnalysisEntity savedAnalysis = analysisCaptor.getValue();

        // Compare JSON fields independently of their order and formatting.
        assertEquals(
                objectMapper.readTree(objectMapper.writeValueAsString(expectedAnalysis)),
                objectMapper.readTree(savedAnalysis.getAnalysis())
        );

        assertEquals(
                testResultEntity,
                savedAnalysis.getTestResultEntity()
        );

        assertEquals(
                "fontys-deepseek-v4.1-flash",
                savedAnalysis.getModelName()
        );
    }

    @Test
    void shouldNotGenerateAnalysisForPassedTest() {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("PASSED");

        when(aiAnalysisRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.of(testContext));

        // Act & Assert
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> aiAnalysisService.analyseTestFailure(testResultId, true)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());

        verifyNoInteractions(embeddingModel);
        verifyNoInteractions(aiPromptService);
        verifyNoInteractions(aiGenerationService);
    }

    @Test
    void shouldNotGenerateAnalysisWhenTestResultDoesNotExist() {

        // Arrange
        Integer testResultId = 999;

        when(aiAnalysisRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.empty());

        // Act & Assert
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> aiAnalysisService.analyseTestFailure(testResultId, true)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());

        verifyNoInteractions(embeddingModel);
        verifyNoInteractions(aiPromptService);
        verifyNoInteractions(aiGenerationService);
    }

    @Test
    void shouldReturnStoredAnalysisWithoutCallingAiModel() {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("FAILED");

        AiAnalysisEntity storedAnalysis = createStoredAnalysis(testResultId);

        when(aiAnalysisRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.of(testContext));

        when(aiAnalysisStorageRepository.findByTestResultEntity_Id(
                testResultId
        )).thenReturn(Optional.of(storedAnalysis));

        // Act
        AiAnalysisResponseDto result =
                aiAnalysisService.analyseTestFailure(testResultId, true);

        // Assert
        assertEquals(expectedResponse(testResultId, createGeneratedAnalysis()), result);

        // Verify that no unnecessary processing takes place.
        verifyNoInteractions(embeddingModel);
        verifyNoInteractions(aiPromptService);
        verifyNoInteractions(aiGenerationService);
        verifyNoInteractions(entityManager);

        verify(aiAnalysisRepository, never())
                .findTestHistoryByTestResultId(testResultId);

        verify(aiAnalysisStorageRepository, never())
                .save(any(AiAnalysisEntity.class));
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

        float[] embedding = new float[384];
        embedding[0] = 0.35f;

        CountDownLatch analysisStarted = new CountDownLatch(1);
        CountDownLatch finishAnalysis = new CountDownLatch(1);

        when(aiAnalysisRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.of(testContext));

        when(aiAnalysisStorageRepository.findByTestResultEntity_Id(
                testResultId
        )).thenReturn(Optional.empty());

        when(aiAnalysisRepository.findTestHistoryByTestResultId(testResultId))
                .thenReturn(List.of());

        when(embeddingModel.embed(anyString()))
                .thenReturn(embedding);

        when(aiAnalysisRepository.findRelevantSourceCode(
                testContext.runId(),
                testContext.applicationId(),
                Arrays.toString(embedding),
                5,
                0.32
        )).thenReturn(List.of());

        when(aiPromptService.buildSystemPrompt())
                .thenReturn("System prompt");

        when(aiPromptService.buildUserPrompt(
                testContext, List.of(), List.of()
        )).thenReturn("User prompt");

        TestResultEntity reference = testResultReference(testResultId);
        when(entityManager.getReference(
                TestResultEntity.class, testResultId
        )).thenReturn(reference);
        mockSave();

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
        verify(aiAnalysisStorageRepository, times(1))
                .save(any(AiAnalysisEntity.class));
    }

    @Test
    void shouldReturnExistingAnalysisWithoutCallingAi() {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("FAILED");

        AiAnalysisResponseDto expectedAnalysis =
                expectedResponse(testResultId, createGeneratedAnalysis());
        AiAnalysisEntity existingAnalysis = createStoredAnalysis(testResultId);

        when(aiAnalysisRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.of(testContext));

        when(aiAnalysisStorageRepository.findByTestResultEntity_Id(testResultId))
                .thenReturn(Optional.of(existingAnalysis));

        // Act
        Optional<AiAnalysisResponseDto> result =
                aiAnalysisService.getExistingAnalysis(testResultId);

        // Assert
        assertEquals(Optional.of(expectedAnalysis), result);

        // Verify that no AI processing takes place.
        verifyNoInteractions(
                embeddingModel,
                aiPromptService,
                aiGenerationService
        );
    }

    @Test
    void shouldReturnEmptyWhenNoAnalysisExistsWithoutCallingAi() {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("FAILED");

        when(aiAnalysisRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.of(testContext));

        when(aiAnalysisStorageRepository.findByTestResultEntity_Id(testResultId))
                .thenReturn(Optional.empty());

        // Act
        Optional<AiAnalysisResponseDto> result =
                aiAnalysisService.getExistingAnalysis(testResultId);

        // Assert
        assertTrue(result.isEmpty());

        // Verify that no AI processing takes place.
        verifyNoInteractions(
                embeddingModel,
                aiPromptService,
                aiGenerationService
        );
    }

    @Test
    void shouldRequireConfirmationWhenNoAnalysisExists() {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("FAILED");

        when(aiAnalysisRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.of(testContext));

        when(aiAnalysisStorageRepository.findByTestResultEntity_Id(testResultId))
                .thenReturn(Optional.empty());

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

        // Verify that no AI credits are consumed.
        verifyNoInteractions(
                embeddingModel,
                aiPromptService,
                aiGenerationService
        );

        verify(aiAnalysisStorageRepository, never())
                .save(any(AiAnalysisEntity.class));
    }

    @Test
    void shouldReturnStoredAnalysisWithoutConfirmation() {

        // Arrange
        Integer testResultId = 248;

        AiTestContextDto testContext = createTestContext("FAILED");

        AiAnalysisResponseDto expectedAnalysis =
                expectedResponse(testResultId, createGeneratedAnalysis());
        AiAnalysisEntity existingAnalysis = createStoredAnalysis(testResultId);

        when(aiAnalysisRepository.findAiTestContextById(testResultId))
                .thenReturn(Optional.of(testContext));

        when(aiAnalysisStorageRepository.findByTestResultEntity_Id(testResultId))
                .thenReturn(Optional.of(existingAnalysis));

        // Act
        AiAnalysisResponseDto result =
                aiAnalysisService.analyseTestFailure(testResultId, false);

        // Assert
        assertEquals(expectedAnalysis, result);

        // Verify that the existing analysis is reused.
        verifyNoInteractions(
                embeddingModel,
                aiPromptService,
                aiGenerationService
        );

        verify(aiAnalysisStorageRepository, never())
                .save(any(AiAnalysisEntity.class));
    }

}

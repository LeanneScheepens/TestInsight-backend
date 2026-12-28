package nl.testinsight.backend.common.ai.service;

import nl.testinsight.backend.common.ai.dto.AiSourceCodeDto;
import nl.testinsight.backend.common.ai.dto.AiTestContextDto;
import nl.testinsight.backend.common.ai.repository.SourceCodeRetrievalRepository;
import nl.testinsight.backend.common.ai.service.SourceCodeRetrievalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.embedding.EmbeddingModel;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SourceCodeRetrievalServiceTest {

    @Mock
    private SourceCodeRetrievalRepository sourceCodeRetrievalRepository;
    @Mock
    private EmbeddingModel embeddingModel;

    private SourceCodeRetrievalService sourceCodeRetrievalService;

    @BeforeEach
    void setUp() {
        sourceCodeRetrievalService = new SourceCodeRetrievalService(
                sourceCodeRetrievalRepository,
                embeddingModel,
                0.32,
                5
        );
    }

    private AiTestContextDto createTestContext(String failedStep, String errorMessage) {
        return new AiTestContextDto(
                248, 1, UUID.randomUUID(), 4, "ParaBank",
                "Verify bill payment successfully",
                "CUCUMBER", "FAILED", failedStep, errorMessage,
                LocalDateTime.of(2026, 12, 15, 10, 36)
        );
    }

    private AiTestContextDto createTestContextWithStackTrace() {
        return createTestContext(
                "Bill payment should be completed successfully",
                """
                Error: Intentional Bill Payment failure
                    at /project/features/stepDefinitions/BillPayStepDefinition.js:57:11
                """
        );
    }

    private void mockStoredFilePaths(AiTestContextDto testContext, String... paths) {
        when(sourceCodeRetrievalRepository.findSourceFilePathsByRunId(
                testContext.runId(), testContext.applicationId()
        )).thenReturn(List.of(paths));
    }

    @Test
    void shouldBuildSearchQueryWhenFailureDetailsAreMissing() {

        // Arrange
        AiTestContextDto testContext = createTestContext(null, null);
        String expectedQuery = "Test name: Verify bill payment successfully";

        when(embeddingModel.embed(expectedQuery)).thenReturn(new float[384]);

        // Act
        sourceCodeRetrievalService.getRelevantSourceCode(testContext);

        // Assert
        verify(embeddingModel).embed(expectedQuery);
        verify(sourceCodeRetrievalRepository, never())
                .findSourceFilePathsByRunId(any(), anyInt());
    }

    @Test
    void shouldRetrieveRelevantSourceCodeForSelectedTestRun() {

        // Arrange
        AiTestContextDto testContext = createTestContextWithStackTrace();
        mockStoredFilePaths(testContext, "pages/Unrelated.js");

        String expectedQuery = """
                Test name: Verify bill payment successfully
                Failed step: Bill payment should be completed successfully
                Error message: Error: Intentional Bill Payment failure
                """.trim();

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

        when(embeddingModel.embed(expectedQuery))
                .thenReturn(embedding);

        when(sourceCodeRetrievalRepository.findRelevantSourceCode(
                testContext.runId(),
                testContext.applicationId(),
                embeddingString,
                5,
                0.32
        )).thenReturn(sourceCode);

        // Act
        List<AiSourceCodeDto> result =
                sourceCodeRetrievalService.getRelevantSourceCode(testContext);

        // Assert
        assertEquals(2, result.size());
        assertEquals(sourceCode, result);

        assertEquals("BillPayStepDefinition.js", result.get(0).fileName());
        assertEquals(0.89, result.get(0).similarityScore());

        verify(embeddingModel).embed(expectedQuery);
        verify(sourceCodeRetrievalRepository, never())
                .findSourceCodeByFilePath(any(), anyInt(), any());

        verify(sourceCodeRetrievalRepository).findRelevantSourceCode(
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
        AiTestContextDto testContext = createTestContext(null, "Payment failed");

        float[] embedding = new float[384];
        embedding[0] = 0.35f;

        String embeddingString = Arrays.toString(embedding);

        when(embeddingModel.embed(anyString()))
                .thenReturn(embedding);

        when(sourceCodeRetrievalRepository.findRelevantSourceCode(
                eq(testContext.runId()),
                eq(testContext.applicationId()),
                anyString(),
                eq(5),
                eq(0.32)
        )).thenReturn(List.of());

        // Act
        List<AiSourceCodeDto> result =
                sourceCodeRetrievalService.getRelevantSourceCode(testContext);

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());

        verify(sourceCodeRetrievalRepository).findRelevantSourceCode(
                testContext.runId(),
                testContext.applicationId(),
                embeddingString,
                5,
                0.32
        );
    }

    @Test
    void shouldMatchLongestStoredPathsOnceInStackTraceOrder() {

        // Arrange
        AiTestContextDto testContext = createTestContext(null, """
                Error: Payment failed
                    at pay (C:\\project\\pages\\BillPayPage.js:25:10)
                    at C:\\project\\pages\\BillPayPage.js:30:15
                    at /project/utils/WaitUtils.js:12:5
                """);

        mockStoredFilePaths(testContext,
                "utils/WaitUtils.js", "BillPayPage.js", "pages/BillPayPage.js");

        when(embeddingModel.embed(anyString())).thenReturn(new float[384]);

        // Act
        sourceCodeRetrievalService.getRelevantSourceCode(testContext);

        // Assert
        InOrder order = inOrder(sourceCodeRetrievalRepository);
        order.verify(sourceCodeRetrievalRepository).findSourceCodeByFilePath(
                testContext.runId(), testContext.applicationId(), "pages/BillPayPage.js"
        );
        order.verify(sourceCodeRetrievalRepository).findSourceCodeByFilePath(
                testContext.runId(), testContext.applicationId(), "utils/WaitUtils.js"
        );
        verify(sourceCodeRetrievalRepository, times(2))
                .findSourceCodeByFilePath(any(), anyInt(), any());
    }

    @Test
    void shouldPrioritizeSourceCodeFromStackTrace() {

        // Arrange
        AiTestContextDto testContext = createTestContextWithStackTrace();
        mockStoredFilePaths(testContext, "features/stepDefinitions/BillPayStepDefinition.js");

        AiSourceCodeDto exactMatch = new AiSourceCodeDto(
                "BillPayStepDefinition.js",
                "features/stepDefinitions/BillPayStepDefinition.js",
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

        when(sourceCodeRetrievalRepository.findSourceCodeByFilePath(
                testContext.runId(),
                testContext.applicationId(),
                "features/stepDefinitions/BillPayStepDefinition.js"
        )).thenReturn(List.of(exactMatch));

        when(embeddingModel.embed(anyString()))
                .thenReturn(new float[384]);

        when(sourceCodeRetrievalRepository.findRelevantSourceCode(
                eq(testContext.runId()),
                eq(testContext.applicationId()),
                anyString(),
                eq(5),
                eq(0.32)
        )).thenReturn(List.of(similarMatch));

        // Act
        List<AiSourceCodeDto> result =
                sourceCodeRetrievalService.getRelevantSourceCode(testContext);

        // Assert
        assertEquals(2, result.size());
        assertEquals(exactMatch, result.get(0));
        assertEquals(similarMatch, result.get(1));
    }

    @Test
    void shouldPreventDuplicateSourceCodeChunks() {

        // Arrange
        AiTestContextDto testContext = createTestContextWithStackTrace();
        mockStoredFilePaths(testContext, "features/stepDefinitions/BillPayStepDefinition.js");

        AiSourceCodeDto exactMatch = new AiSourceCodeDto(
                "BillPayStepDefinition.js",
                "features/stepDefinitions/BillPayStepDefinition.js",
                "abc123",
                0,
                "throw new Error('Intentional failure');",
                null
        );

        AiSourceCodeDto similarMatch = new AiSourceCodeDto(
                "BillPayStepDefinition.js",
                "features/stepDefinitions/BillPayStepDefinition.js",
                "abc123",
                0,
                "throw new Error('Intentional failure');",
                0.85
        );

        when(sourceCodeRetrievalRepository.findSourceCodeByFilePath(
                testContext.runId(),
                testContext.applicationId(),
                "features/stepDefinitions/BillPayStepDefinition.js"
        )).thenReturn(List.of(exactMatch));

        when(embeddingModel.embed(anyString()))
                .thenReturn(new float[384]);

        when(sourceCodeRetrievalRepository.findRelevantSourceCode(
                eq(testContext.runId()),
                eq(testContext.applicationId()),
                anyString(),
                eq(5),
                eq(0.32)
        )).thenReturn(List.of(similarMatch));

        // Act
        List<AiSourceCodeDto> result =
                sourceCodeRetrievalService.getRelevantSourceCode(testContext);

        // Assert
        assertEquals(1, result.size());
        assertEquals(exactMatch, result.get(0));
    }

    @Test
    void shouldLimitSourceCodeToFiveChunks() {

        // Arrange
        AiTestContextDto testContext = createTestContextWithStackTrace();
        mockStoredFilePaths(testContext, "features/stepDefinitions/BillPayStepDefinition.js");

        List<AiSourceCodeDto> chunks = new java.util.ArrayList<>();

        for (int i = 0; i < 7; i++) {

            chunks.add(new AiSourceCodeDto(
                    "BillPayStepDefinition.js",
                    "features/stepDefinitions/BillPayStepDefinition.js",
                    "abc123",
                    i,
                    "Source code chunk " + i,
                    null
            ));
        }

        when(sourceCodeRetrievalRepository.findSourceCodeByFilePath(
                testContext.runId(),
                testContext.applicationId(),
                "features/stepDefinitions/BillPayStepDefinition.js"
        )).thenReturn(chunks);

        // Act
        List<AiSourceCodeDto> result =
                sourceCodeRetrievalService.getRelevantSourceCode(testContext);

        // Assert
        assertEquals(5, result.size());
        assertEquals(chunks.subList(0, 5), result);

        // No embedding is needed when enough exact matches are available.
        verifyNoInteractions(embeddingModel);
    }

}

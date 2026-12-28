package nl.testinsight.backend.common.ai.service;

import nl.testinsight.backend.common.ai.dto.AiGeneratedAnalysisDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiGeneratedAnalysisDto;
import nl.testinsight.backend.common.core.exception.AiGenerationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiGenerationServiceTest {

    @Mock
    private ChatModel chatModel;

    private AiGenerationService aiGenerationService;

    @BeforeEach
    void setUp() {

        // Use a real ObjectMapper to test JSON processing.
        aiGenerationService = new AiGenerationService(
                chatModel,
                new ObjectMapper()
        );
    }

    // Creates a valid JSON response for multiple tests.
    private String createValidAnalysis() {

        return """
                {
                    "failureSummary": "The bill payment test failed.",
                    "possibleCauses": [
                        "An intentional error was thrown."
                    ],
                    "supportingEvidence": [
                        "The step definition contains a throw statement."
                    ],
                    "relevantTestHistory": "The previous five tests failed.",
                    "uncertainty": null
                }
                """;
    }

    // Creates a valid JSON response for a flaky test analysis.
    private String createValidFlakyAnalysis() {

        return """
                {
                    "flakinessSummary": "The test shows inconsistent behaviour.",
                    "possibleCauses": [
                        "The test may depend on unstable timing."
                    ],
                    "supportingEvidence": [
                        "The test switched between passed and failed without source code changes."
                    ],
                    "relevantTestHistory": "The test switched status four times.",
                    "uncertainty": "The exact cause could not be confirmed."
                }
                """;
    }

    // Simulates a response from the AI model.
    private ChatResponse createChatResponse(String content) {

        return new ChatResponse(
                List.of(
                        new Generation(
                                new AssistantMessage(content)
                        )
                )
        );
    }

    @Test
    void shouldReturnGeneratedAnalysis() {

        // Arrange
        String systemPrompt = "You are a software testing assistant.";
        String userPrompt = "Explain why the bill payment test failed.";

        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse(createValidAnalysis()));

        // Act
        AiGeneratedAnalysisDto result =
                aiGenerationService.generateAnalysis(
                        systemPrompt,
                        userPrompt
                );

        // Assert
        assertNotNull(result);

        assertEquals(
                "The bill payment test failed.",
                result.failureSummary()
        );

        assertEquals(
                List.of("An intentional error was thrown."),
                result.possibleCauses()
        );

        assertEquals(
                List.of("The step definition contains a throw statement."),
                result.supportingEvidence()
        );

        assertEquals(
                "The previous five tests failed.",
                result.relevantTestHistory()
        );

        assertNull(result.uncertainty());

        verify(chatModel).call(any(Prompt.class));
    }

    @Test
    void shouldReturnGeneratedFlakyAnalysis() {

        // Arrange
        String systemPrompt = "You are a software testing assistant.";
        String userPrompt = "Explain why the test behaves inconsistently.";

        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse(createValidFlakyAnalysis()));

        // Act
        FlakyAiGeneratedAnalysisDto result =
                aiGenerationService.generateFlakyAnalysis(
                        systemPrompt,
                        userPrompt
                );

        // Assert
        assertNotNull(result);

        assertEquals(
                "The test shows inconsistent behaviour.",
                result.flakinessSummary()
        );

        assertEquals(
                List.of("The test may depend on unstable timing."),
                result.possibleCauses()
        );

        assertEquals(
                List.of("The test switched between passed and failed without source code changes."),
                result.supportingEvidence()
        );

        assertEquals(
                "The test switched status four times.",
                result.relevantTestHistory()
        );

        assertEquals(
                "The exact cause could not be confirmed.",
                result.uncertainty()
        );

        verify(chatModel).call(any(Prompt.class));
    }

    @Test
    void shouldSendCorrectSystemAndUserPrompt() {

        // Arrange
        String systemPrompt = "You are a software testing assistant.";
        String userPrompt = "Explain why the test failed.";

        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse(createValidAnalysis()));

        // Act
        aiGenerationService.generateAnalysis(systemPrompt, userPrompt);

        // Assert
        ArgumentCaptor<Prompt> promptCaptor =
                ArgumentCaptor.forClass(Prompt.class);

        verify(chatModel).call(promptCaptor.capture());

        Prompt capturedPrompt = promptCaptor.getValue();

        assertEquals(2, capturedPrompt.getInstructions().size());

        assertInstanceOf(
                SystemMessage.class,
                capturedPrompt.getInstructions().get(0)
        );

        assertInstanceOf(
                UserMessage.class,
                capturedPrompt.getInstructions().get(1)
        );

        assertEquals(
                systemPrompt,
                capturedPrompt.getInstructions().get(0).getText()
        );

        assertEquals(
                userPrompt,
                capturedPrompt.getInstructions().get(1).getText()
        );
    }

    @Test
    void shouldThrowExceptionWhenResponseIsNull() {

        // Arrange
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(null);

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "AI model returned no response",
                exception.getMessage()
        );
    }

    @Test
    void shouldThrowExceptionWhenResponseHasNoResults() {

        // Arrange
        ChatResponse response = new ChatResponse(List.of());

        when(chatModel.call(any(Prompt.class)))
                .thenReturn(response);

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "AI model returned no response",
                exception.getMessage()
        );
    }

    @Test
    void shouldThrowExceptionWhenAnalysisIsBlank() {

        // Arrange
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse("   "));

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "AI model returned an empty analysis",
                exception.getMessage()
        );
    }

    @Test
    void shouldThrowExceptionWhenAiServiceIsUnavailable() {

        // Arrange
        RuntimeException originalException =
                new RuntimeException("Connection to AI provider failed");

        when(chatModel.call(any(Prompt.class)))
                .thenThrow(originalException);

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "Failed to communicate with the AI service",
                exception.getMessage()
        );

        // Verify that the original exception is preserved.
        assertSame(originalException, exception.getCause());

        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void shouldThrowExceptionWhenJsonIsInvalid() {

        // Arrange
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse("This is not valid JSON"));

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "AI model returned invalid JSON",
                exception.getMessage()
        );
    }

    @Test
    void shouldThrowExceptionWhenRequiredFieldsAreMissing() {

        // Arrange
        String invalidAnalysis = """
                {
                    "failureSummary": "The test failed."
                }
                """;

        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse(invalidAnalysis));

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "AI model returned an invalid analysis structure",
                exception.getMessage()
        );
    }

    @Test
    void shouldThrowExceptionWhenFailureSummaryIsBlank() {

        // Arrange
        String invalidAnalysis = createValidAnalysis()
                .replace("The bill payment test failed.", "   ");

        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse(invalidAnalysis));

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "AI model returned an invalid failure summary",
                exception.getMessage()
        );
    }

    @Test
    void shouldThrowExceptionWhenFlakinessSummaryIsBlank() {

        // Arrange
        String invalidAnalysis = createValidFlakyAnalysis()
                .replace("The test shows inconsistent behaviour.", "   ");

        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse(invalidAnalysis));

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateFlakyAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "AI model returned an invalid flakiness summary",
                exception.getMessage()
        );
    }

    @Test
    void shouldRejectFailureAnalysisForFlakyAnalysis() {

        // Arrange
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse(createValidAnalysis()));

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateFlakyAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "AI model returned an invalid analysis structure",
                exception.getMessage()
        );
    }

    @Test
    void shouldThrowExceptionWhenPossibleCausesIsNotAnArray() {

        // Arrange
        String invalidAnalysis = """
                {
                    "failureSummary": "The test failed.",
                    "possibleCauses": "A timeout occurred.",
                    "supportingEvidence": [],
                    "relevantTestHistory": null,
                    "uncertainty": null
                }
                """;

        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse(invalidAnalysis));

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "AI model returned an invalid list",
                exception.getMessage()
        );
    }

    @Test
    void shouldThrowExceptionWhenListContainsInvalidEntry() {

        // Arrange
        String invalidAnalysis = """
                {
                    "failureSummary": "The test failed.",
                    "possibleCauses": [123],
                    "supportingEvidence": [],
                    "relevantTestHistory": null,
                    "uncertainty": null
                }
                """;

        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse(invalidAnalysis));

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "AI model returned an invalid list entry",
                exception.getMessage()
        );
    }

    @Test
    void shouldThrowExceptionWhenOptionalInformationIsInvalid() {

        // Arrange
        String invalidAnalysis = """
                {
                    "failureSummary": "The test failed.",
                    "possibleCauses": ["A timeout occurred."],
                    "supportingEvidence": [],
                    "relevantTestHistory": 123,
                    "uncertainty": null
                }
                """;

        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse(invalidAnalysis));

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "AI model returned invalid optional information",
                exception.getMessage()
        );
    }

    @Test
    void shouldThrowExceptionWhenNoCauseOrUncertaintyIsProvided() {

        // Arrange
        String invalidAnalysis = """
                {
                    "failureSummary": "The test failed.",
                    "possibleCauses": [],
                    "supportingEvidence": [],
                    "relevantTestHistory": null,
                    "uncertainty": null
                }
                """;

        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse(invalidAnalysis));

        // Act & Assert
        AiGenerationException exception = assertThrows(
                AiGenerationException.class,
                () -> aiGenerationService.generateAnalysis(
                        "System prompt", "User prompt"
                )
        );

        assertEquals(
                "AI model did not explain the missing cause",
                exception.getMessage()
        );
    }

    @Test
    void shouldAcceptAnalysisWhenEvidenceIsInsufficient() {

        // Arrange
        String analysis = """
                {
                    "failureSummary": "The test failed.",
                    "possibleCauses": [],
                    "supportingEvidence": [],
                    "relevantTestHistory": null,
                    "uncertainty": "Insufficient evidence to determine a cause."
                }
                """;

        when(chatModel.call(any(Prompt.class)))
                .thenReturn(createChatResponse(analysis));

        // Act
        AiGeneratedAnalysisDto result =
                aiGenerationService.generateAnalysis(
                        "System prompt", "User prompt"
                );

        // Assert
        assertTrue(result.possibleCauses().isEmpty());
        assertTrue(result.supportingEvidence().isEmpty());
        assertNull(result.relevantTestHistory());

        assertEquals(
                "Insufficient evidence to determine a cause.",
                result.uncertainty()
        );
    }
}
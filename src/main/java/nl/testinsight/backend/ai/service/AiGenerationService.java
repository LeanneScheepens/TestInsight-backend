package nl.testinsight.backend.ai.service;

import nl.testinsight.backend.ai.dto.AiGeneratedAnalysisDto;
import nl.testinsight.backend.common.exception.AiGenerationException;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

// Handles communication with the configured generative AI model.
@Service
public class AiGenerationService {

    private final ChatModel chatModel;
    private final ObjectMapper objectMapper;

    public AiGenerationService(
            ChatModel chatModel,
            ObjectMapper objectMapper) {

        this.chatModel = chatModel;
        this.objectMapper = objectMapper;
    }

    // Sends the prompts to the AI model and returns a structured analysis.
    public AiGeneratedAnalysisDto generateAnalysis(
            String systemPrompt,
            String userPrompt) {

        SystemMessage systemMessage = new SystemMessage(systemPrompt);
        UserMessage userMessage = new UserMessage(userPrompt);

        Prompt prompt = new Prompt(List.of(systemMessage, userMessage));

        ChatResponse response;

        try {
            // Send the request to the configured AI model.
            response = chatModel.call(prompt);

        } catch (RuntimeException exception) {

            // Preserve the original exception for debugging.
            throw new AiGenerationException(
                    "Failed to communicate with the AI service",
                    exception
            );
        }

        // Check whether the AI model returned a valid response.
        if (response == null
                || response.getResults() == null
                || response.getResults().isEmpty()
                || response.getResult() == null
                || response.getResult().getOutput() == null) {

            throw new AiGenerationException(
                    "AI model returned no response"
            );
        }

        String analysis = response.getResult().getOutput().getText();

        // Prevent empty analyses from being returned or stored.
        if (analysis == null || analysis.isBlank()) {

            throw new AiGenerationException(
                    "AI model returned an empty analysis"
            );
        }

        return parseAnalysis(analysis);
    }

    // Converts the JSON response into a Java object.
    private AiGeneratedAnalysisDto parseAnalysis(String analysis) {

        try {
            JsonNode json = objectMapper.readerFor(JsonNode.class)
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                    .readValue(analysis);

            validateAnalysis(json);

            return objectMapper.treeToValue(
                    json,
                    AiGeneratedAnalysisDto.class
            );

        } catch (JacksonException exception) {

            throw new AiGenerationException(
                    "AI model returned invalid JSON",
                    exception
            );
        }
    }

    // Checks whether the response contains all required fields.
    private void validateAnalysis(JsonNode json) {

        if (json == null
                || !json.isObject()
                || json.size() != 5
                || !json.has("failureSummary")
                || !json.has("possibleCauses")
                || !json.has("supportingEvidence")
                || !json.has("relevantTestHistory")
                || !json.has("uncertainty")) {

            throw new AiGenerationException(
                    "AI model returned an invalid analysis structure"
            );
        }

        // The failure summary is required.
        if (!isValidText(json.get("failureSummary"))) {

            throw new AiGenerationException(
                    "AI model returned an invalid failure summary"
            );
        }

        // Check whether both lists contain valid text.
        validateTextArray(json.get("possibleCauses"));
        validateTextArray(json.get("supportingEvidence"));

        // These fields may contain text or null.
        validateOptionalText(json.get("relevantTestHistory"));
        validateOptionalText(json.get("uncertainty"));

        // Explain why no possible cause could be determined.
        if (json.get("possibleCauses").isEmpty()
                && json.get("uncertainty").isNull()) {

            throw new AiGenerationException(
                    "AI model did not explain the missing cause"
            );
        }
    }

    // Checks whether a value contains non-empty text.
    private boolean isValidText(JsonNode value) {

        return value != null
                && value.isString()
                && !value.stringValue().isBlank();
    }

    // Allows empty arrays, but rejects invalid entries.
    private void validateTextArray(JsonNode array) {

        if (!array.isArray()) {
            throw new AiGenerationException(
                    "AI model returned an invalid list"
            );
        }

        for (JsonNode item : array) {

            if (!isValidText(item)) {
                throw new AiGenerationException(
                        "AI model returned an invalid list entry"
                );
            }
        }
    }

    // Allows missing information to be represented by null.
    private void validateOptionalText(JsonNode value) {

        if (!value.isNull() && !isValidText(value)) {

            throw new AiGenerationException(
                    "AI model returned invalid optional information"
            );
        }
    }
}
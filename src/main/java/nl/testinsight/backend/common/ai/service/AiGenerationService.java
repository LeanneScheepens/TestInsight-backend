package nl.testinsight.backend.common.ai.service;

import nl.testinsight.backend.common.ai.dto.AiGeneratedAnalysisDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiGeneratedAnalysisDto;
import nl.testinsight.backend.common.core.exception.AiGenerationException;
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

    // Generates an analysis for a failed test.
    public AiGeneratedAnalysisDto generateAnalysis(
            String systemPrompt,
            String userPrompt) {

        return generateAnalysis(
                systemPrompt,
                userPrompt,
                AiGeneratedAnalysisDto.class,
                "failureSummary"
        );
    }

    // Generates an analysis for a potentially flaky test.
    public FlakyAiGeneratedAnalysisDto generateFlakyAnalysis(
            String systemPrompt,
            String userPrompt) {

        return generateAnalysis(
                systemPrompt,
                userPrompt,
                FlakyAiGeneratedAnalysisDto.class,
                "flakinessSummary"
        );
    }

    // Sends prompts to the AI model and returns a structured analysis.
    private <T> T generateAnalysis(
            String systemPrompt,
            String userPrompt,
            Class<T> responseType,
            String summaryField) {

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

        return parseAnalysis(analysis, responseType, summaryField);
    }

    // Converts the JSON response into the requested Java object.
    private <T> T parseAnalysis(
            String analysis,
            Class<T> responseType,
            String summaryField) {

        try {
            JsonNode json = objectMapper.readerFor(JsonNode.class)
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                    .readValue(analysis);

            validateAnalysis(json, summaryField);

            return objectMapper.treeToValue(json, responseType);

        } catch (JacksonException exception) {

            throw new AiGenerationException(
                    "AI model returned invalid JSON",
                    exception
            );
        }
    }

    // Checks whether the response contains all required fields.
    private void validateAnalysis(
            JsonNode json,
            String summaryField) {
        if (json == null
                || !json.isObject()
                || json.size() != 5
                || !json.has(summaryField)
                || !json.has("possibleCauses")
                || !json.has("supportingEvidence")
                || !json.has("relevantTestHistory")
                || !json.has("uncertainty")) {

            throw new AiGenerationException(
                    "AI model returned an invalid analysis structure"
            );
        }

        // The analysis summary is required.
        if (!isValidText(json.get(summaryField))) {

            throw new AiGenerationException(
                    "AI model returned an invalid "
                            + ("failureSummary".equals(summaryField)
                            ? "failure summary"
                            : "flakiness summary")
            );
        }

        // Check whether both lists contain valid text.
        validateTextArray(json.get("possibleCauses"));

        if ("failureSummary".equals(summaryField)) {
            validateEvidenceArray(json.get("supportingEvidence"));
        } else {
            validateTextArray(json.get("supportingEvidence"));
        }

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

    private void validateEvidenceArray(JsonNode array) {

        if (!array.isArray()) {
            throw new AiGenerationException(
                    "AI model returned an invalid evidence list"
            );
        }

        for (JsonNode item : array) {

            if (!item.isObject()
                    || item.size() != 4
                    || !item.has("description")
                    || !item.has("sourceReference")
                    || !item.has("startLine")
                    || !item.has("endLine")
                    || !isValidText(item.get("description"))) {

                throw new AiGenerationException(
                        "AI model returned invalid supporting evidence"
                );
            }

            JsonNode reference = item.get("sourceReference");

            if (!reference.isNull()
                    && (!reference.isString()
                    || !reference.stringValue().matches("SOURCE_[1-9][0-9]*"))) {

                throw new AiGenerationException(
                        "AI model returned an invalid source reference"
                );
            }
            JsonNode startLine = item.get("startLine");
            JsonNode endLine = item.get("endLine");

            if (!startLine.isNull() || !endLine.isNull()) {

                if (reference.isNull()
                        || !startLine.isIntegralNumber()
                        || !endLine.isIntegralNumber()
                        || !startLine.canConvertToInt()
                        || !endLine.canConvertToInt()
                        || startLine.intValue() < 1
                        || endLine.intValue() < startLine.intValue()) {

                    throw new AiGenerationException(
                            "AI model returned an invalid source line range"
                    );
                }
            }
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
package nl.testinsight.backend.common.core.exception;

// Thrown when the AI model fails to generate a valid analysis.
public class AiGenerationException extends RuntimeException {

    public AiGenerationException(String message) {
        super(message);
    }

    public AiGenerationException(String message, Throwable cause) {
        super(message, cause);
    }
}
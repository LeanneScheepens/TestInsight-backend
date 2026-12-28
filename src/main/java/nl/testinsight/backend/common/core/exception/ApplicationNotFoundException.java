package nl.testinsight.backend.common.core.exception;

public class ApplicationNotFoundException extends RuntimeException {

    public ApplicationNotFoundException(String applicationName) {
        super("Application not found: " + applicationName);
    }
}
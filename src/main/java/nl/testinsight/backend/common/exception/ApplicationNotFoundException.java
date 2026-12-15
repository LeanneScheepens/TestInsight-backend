package nl.testinsight.backend.common.exception;

public class ApplicationNotFoundException extends RuntimeException {

    public ApplicationNotFoundException(String applicationName) {
        super("Application not found: " + applicationName);
    }
}
package nl.testinsight.backend.common.core.exception;

import java.io.IOException;

public class ZipLimitExceededException extends IOException {

    public ZipLimitExceededException(String message) {
        super(message);
    }
}
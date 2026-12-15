package nl.testinsight.backend.common.exception;

import java.io.IOException;

public class ZipLimitExceededException extends IOException {

    public ZipLimitExceededException(String message) {
        super(message);
    }
}
package nl.testinsight.backend.common.dto;

import java.time.LocalDate;

public record TestResultDateRangeDto (
        String minDate,
        String maxDate
) {
}

package nl.testinsight.backend.common.flakytest.dto;

import java.time.OffsetDateTime;

// Contains the resolved date range for flakiness analysis.
public record FlakyTestDateRangeDto(

        OffsetDateTime fromDate,
        OffsetDateTime toDate

) {
}
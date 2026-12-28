package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.flakytest.dto.FlakyTestDateRangeDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;

@Service
public class FlakyTestDateRangeService {

    private final int defaultPeriodDays;

    public FlakyTestDateRangeService(
            @Value("${testinsight.flakytest.default-period-days}")
            int defaultPeriodDays
    ) {
        if (defaultPeriodDays <= 0) {
            throw new IllegalArgumentException(
                    "The default flakiness period must be positive"
            );
        }

        this.defaultPeriodDays = defaultPeriodDays;
    }

    // Resolves the selected or default flakiness analysis period.
    public FlakyTestDateRangeDto resolveDateRange(
            OffsetDateTime fromDate,
            OffsetDateTime toDate
    ) {
        // Use the configured default period when no filters are provided.
        if (fromDate == null && toDate == null) {

            toDate = OffsetDateTime.now();
            fromDate = toDate.minusDays(defaultPeriodDays);
        }

        // Validate the selected date range.
        if (fromDate != null
                && toDate != null
                && !fromDate.isBefore(toDate)) {

            throw new IllegalArgumentException(
                    "The start date must be before the end date"
            );
        }

        return new FlakyTestDateRangeDto(
                fromDate,
                toDate
        );
    }
}
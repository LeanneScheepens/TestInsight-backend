package nl.testinsight.backend.common.core.dto;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;

public record TestStatusTrendDto (
        String status,
        long count,
        LocalDateTime executedAt

){

}

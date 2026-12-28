package nl.testinsight.backend.common.core.dto;

import java.time.LocalDateTime;

public record TestStatusChangesDto(
        Integer id,
        String name,
        LocalDateTime executedAt,
        String statusGroup,
        Integer testResultId,
        Long totalSwitches,
        Long totalExecutions,
        Double switchRate,
        Long rank
) {
}

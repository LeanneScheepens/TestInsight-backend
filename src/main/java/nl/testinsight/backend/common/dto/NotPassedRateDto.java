package nl.testinsight.backend.common.dto;

public record NotPassedRateDto(
        Integer id,
        String name,
        String executedAt,
        Double notPassedRate,
        Integer testResultId,
        Long rank
) {
}

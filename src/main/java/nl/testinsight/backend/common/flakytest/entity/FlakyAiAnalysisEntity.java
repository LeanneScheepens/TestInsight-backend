package nl.testinsight.backend.common.flakytest.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;

@Entity
@Table(
        name = "flaky_ai_analysis",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_flaky_ai_analysis_context",
                columnNames = {"test_case_id", "context_hash"}
        )
)
public class FlakyAiAnalysisEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "test_case_id", nullable = false)
    private Integer testCaseId;

    @Column(name = "context_hash", nullable = false, length = 64)
    private String contextHash;

    @Column(name = "flakiness_summary", nullable = false, columnDefinition = "TEXT")
    private String flakinessSummary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "possible_causes", nullable = false, columnDefinition = "jsonb")
    private List<String> possibleCauses;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "supporting_evidence", nullable = false, columnDefinition = "jsonb")
    private List<String> supportingEvidence;

    @Column(name = "relevant_test_history", columnDefinition = "TEXT")
    private String relevantTestHistory;

    @Column(name = "uncertainty", columnDefinition = "TEXT")
    private String uncertainty;

    @Column(name = "model_name", nullable = false)
    private String modelName;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "from_date")
    private OffsetDateTime fromDate;

    @Column(name = "to_date")
    private OffsetDateTime toDate;

    protected FlakyAiAnalysisEntity() {
    }

    public FlakyAiAnalysisEntity(
            Integer testCaseId,
            String contextHash,
            String flakinessSummary,
            List<String> possibleCauses,
            List<String> supportingEvidence,
            String relevantTestHistory,
            String uncertainty,
            String modelName,
            OffsetDateTime createdAt,
            OffsetDateTime fromDate,
            OffsetDateTime toDate
    ) {
        this.testCaseId = testCaseId;
        this.contextHash = contextHash;
        this.flakinessSummary = flakinessSummary;
        this.possibleCauses = List.copyOf(possibleCauses);
        this.supportingEvidence = List.copyOf(supportingEvidence);
        this.relevantTestHistory = relevantTestHistory;
        this.uncertainty = uncertainty;
        this.modelName = modelName;
        this.createdAt = createdAt;
        this.fromDate = fromDate;
        this.toDate = toDate;
    }

    public Long getId() {
        return id;
    }

    public Integer getTestCaseId() {
        return testCaseId;
    }

    public String getContextHash() {
        return contextHash;
    }

    public String getFlakinessSummary() {
        return flakinessSummary;
    }

    public List<String> getPossibleCauses() {
        return possibleCauses;
    }

    public List<String> getSupportingEvidence() {
        return supportingEvidence;
    }

    public String getRelevantTestHistory() {
        return relevantTestHistory;
    }

    public String getUncertainty() {
        return uncertainty;
    }

    public String getModelName() {
        return modelName;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getFromDate() {
        return fromDate;
    }

    public OffsetDateTime getToDate() {
        return toDate;
    }
}
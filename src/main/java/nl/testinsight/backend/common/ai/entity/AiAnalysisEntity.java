package nl.testinsight.backend.common.ai.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import nl.testinsight.backend.common.core.entity.TestResultEntity;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "ai_analysis")
public class AiAnalysisEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    // Each test result can have one stored AI analysis.
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "test_result_id",
            nullable = false,
            unique = true
    )
    private TestResultEntity testResultEntity;

    // Stores the generated AI response.
    @Column(name = "analysis", nullable = false, columnDefinition = "TEXT")
    private String analysis;

    // Stores the name of the AI model used for the analysis.
    @Column(name = "model_name", nullable = false, length = 100)
    private String modelName;

    // Stores when the analysis was created.
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // Automatically sets the creation date before saving.
    @PrePersist
    private void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public AiAnalysisEntity() {
    }
}
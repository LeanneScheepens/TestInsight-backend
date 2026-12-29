package nl.testinsight.backend.common.ai.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import nl.testinsight.backend.common.core.entity.ApplicationEntity;

import java.util.UUID;

// Stores the source file versions associated with each test run
@Getter
@Setter
@Entity
@Table(
        name = "test_run_source_file",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_run_application_file",
                columnNames = {"run_id", "application_id", "file_path"}
        )
)
public class TestRunSourceFileEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(name = "run_id", nullable = false)
    private UUID runId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private ApplicationEntity applicationEntity;

    @Column(name = "file_path", nullable = false, columnDefinition = "TEXT")
    private String filePath;

    @Column(name = "file_hash", nullable = false, length = 64)
    private String fileHash;

    @Column(name = "commit_hash", length = 64)
    private String commitHash;

    public TestRunSourceFileEntity() {
    }
}
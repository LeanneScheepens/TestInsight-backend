package nl.testinsight.backend.common.ai.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import nl.testinsight.backend.common.core.entity.ApplicationEntity;

@Getter
@Setter
@Entity
@Table(
        name = "source_file_version",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_application_file_version",
                columnNames = {
                        "application_id",
                        "file_path",
                        "file_hash"
                }
        )
)
public class SourceFileVersionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private ApplicationEntity applicationEntity;

    @Column(name = "file_path", nullable = false, columnDefinition = "TEXT")
    private String filePath;

    @Column(name = "file_hash", nullable = false, length = 64)
    private String fileHash;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    public SourceFileVersionEntity() {
    }
}
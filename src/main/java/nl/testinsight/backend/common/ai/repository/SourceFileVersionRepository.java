package nl.testinsight.backend.common.ai.repository;

import nl.testinsight.backend.common.ai.entity.SourceFileVersionEntity;
import nl.testinsight.backend.common.core.entity.ApplicationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SourceFileVersionRepository
        extends JpaRepository<SourceFileVersionEntity, Long> {

    Optional<SourceFileVersionEntity>
    findByApplicationEntityAndFilePathAndFileHash(
            ApplicationEntity applicationEntity,
            String filePath,
            String fileHash
    );
}
package nl.testinsight.backend.ai.repository;

import nl.testinsight.backend.ai.entity.TestRunSourceFileEntity;
import nl.testinsight.backend.common.entity.ApplicationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TestRunSourceFileRepository
        extends JpaRepository<TestRunSourceFileEntity, Long> {

    // Retrieves the source file version linked to a specific test run.
    Optional<TestRunSourceFileEntity> findByRunIdAndApplicationEntityAndFilePath(
            UUID runId,
            ApplicationEntity applicationEntity,
            String filePath
    );
}
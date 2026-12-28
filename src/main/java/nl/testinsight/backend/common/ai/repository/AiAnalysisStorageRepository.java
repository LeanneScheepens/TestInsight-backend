package nl.testinsight.backend.common.ai.repository;

import nl.testinsight.backend.common.ai.entity.AiAnalysisEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

// Manages stored AI analyses for individual test results.
@Repository
public interface AiAnalysisStorageRepository
        extends JpaRepository<AiAnalysisEntity, Long> {

    // Retrieves an existing analysis to prevent unnecessary AI requests.
    Optional<AiAnalysisEntity> findByTestResultEntity_Id(
            Integer testResultId
    );
}
package nl.testinsight.backend.common.flakytest.repository;

import nl.testinsight.backend.common.flakytest.entity.FlakyAiAnalysisEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface FlakyAiAnalysisRepository
        extends JpaRepository<FlakyAiAnalysisEntity, Long> {

    // Retrieves an existing analysis for the same test case and context.
    Optional<FlakyAiAnalysisEntity> findByTestCaseIdAndContextHash(
            Integer testCaseId,
            String contextHash
    );
}
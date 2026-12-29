package nl.testinsight.backend.common.ai.service;

import nl.testinsight.backend.common.ai.entity.TestRunSourceFileEntity;
import nl.testinsight.backend.common.ai.repository.TestRunSourceFileRepository;
import nl.testinsight.backend.common.core.entity.ApplicationEntity;
import nl.testinsight.backend.common.core.repository.TestResultRepository;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Validates test runs and manages the relationship between
 * test runs and specific source file versions.
 */
@Service
public class TestRunSourceFileService {

    private final TestRunSourceFileRepository testRunSourceFileRepository;
    private final TestResultRepository testResultRepository;

    public TestRunSourceFileService(
            TestRunSourceFileRepository testRunSourceFileRepository,
            TestResultRepository testResultRepository
    ) {
        this.testRunSourceFileRepository = testRunSourceFileRepository;
        this.testResultRepository = testResultRepository;
    }

    /**
     * Validates that the test run exists and belongs to the specified application.
     */
    public void validateTestRun(UUID runId, Integer applicationId) {

        if (runId == null) {
            throw new IllegalArgumentException("Run ID is required");
        }

        if (!testResultRepository.existsByRunIdAndApplicationId(
                runId, applicationId)) {

            throw new IllegalArgumentException(
                    "Test run not found for the specified application"
            );
        }
    }

    /**
     * Links a specific source file version to a test run.
     * Prevents duplicate links and changes to existing file versions.
     */
    public void linkSourceFileToTestRun(
            UUID runId,
            ApplicationEntity application,
            String filePath,
            String fileHash,
            String commitHash
    ) {
        Optional<TestRunSourceFileEntity> existingLink =
                testRunSourceFileRepository
                        .findByRunIdAndApplicationEntityAndFilePath(
                                runId, application, filePath
                        );

        if (existingLink.isPresent()) {
            validateFileVersion(existingLink.get(), fileHash, commitHash);
            return;
        }

        TestRunSourceFileEntity sourceFile = new TestRunSourceFileEntity();

        sourceFile.setRunId(runId);
        sourceFile.setApplicationEntity(application);
        sourceFile.setFilePath(filePath);
        sourceFile.setFileHash(fileHash);
        sourceFile.setCommitHash(commitHash);

        testRunSourceFileRepository.save(sourceFile);
    }

    /**
     * Validates that an existing source file link references
     * the same file version.
     */
    private void validateFileVersion(
            TestRunSourceFileEntity existingLink,
            String fileHash,
            String commitHash
    ) {
        if (!existingLink.getFileHash().equals(fileHash)) {
            throw new IllegalArgumentException(
                    "A different file version is already linked to this test run"
            );
        }
        if (!Objects.equals(existingLink.getCommitHash(), commitHash)) {
            throw new IllegalArgumentException(
                    "A different commit is already linked to this test run"
            );
        }
    }
}
package nl.testinsight.backend.common.ai.service;

import nl.testinsight.backend.common.ai.entity.TestRunSourceFileEntity;
import nl.testinsight.backend.common.ai.repository.TestRunSourceFileRepository;
import nl.testinsight.backend.common.core.entity.ApplicationEntity;
import nl.testinsight.backend.common.core.repository.TestResultRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TestRunSourceFileServiceTest {

    @Mock
    private TestRunSourceFileRepository testRunSourceFileRepository;

    @Mock
    private TestResultRepository testResultRepository;

    @InjectMocks
    private TestRunSourceFileService testRunSourceFileService;

    @Test
    void shouldAcceptTestRunBelongingToApplication() {

        UUID runId = UUID.randomUUID();
        Integer applicationId = 4;

        when(testResultRepository.existsByRunIdAndApplicationId(
                runId, applicationId
        )).thenReturn(true);

        assertDoesNotThrow(() ->
                testRunSourceFileService.validateTestRun(runId, applicationId)
        );

        verify(testResultRepository)
                .existsByRunIdAndApplicationId(runId, applicationId);
    }

    @Test
    void shouldRejectTestRunNotBelongingToApplication() {

        UUID runId = UUID.randomUUID();
        Integer applicationId = 4;

        when(testResultRepository.existsByRunIdAndApplicationId(
                runId, applicationId
        )).thenReturn(false);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> testRunSourceFileService.validateTestRun(
                        runId, applicationId
                )
        );

        assertEquals(
                "Test run not found for the specified application",
                exception.getMessage()
        );
    }

    @Test
    void shouldRejectMissingRunId() {

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> testRunSourceFileService.validateTestRun(null, 4)
        );

        assertEquals("Run ID is required", exception.getMessage());

        verifyNoInteractions(testResultRepository);
    }

    @Test
    void shouldLinkSourceFileToTestRun() {

        UUID runId = UUID.randomUUID();
        ApplicationEntity application = new ApplicationEntity();
        String filePath = "pages/LoginPage.js";
        String fileHash = "abc123";

        when(testRunSourceFileRepository
                .findByRunIdAndApplicationEntityAndFilePath(
                        runId, application, filePath
                )).thenReturn(Optional.empty());

        testRunSourceFileService.linkSourceFileToTestRun(
                runId, application, filePath, fileHash
        );

        ArgumentCaptor<TestRunSourceFileEntity> captor =
                ArgumentCaptor.forClass(TestRunSourceFileEntity.class);

        verify(testRunSourceFileRepository).save(captor.capture());

        TestRunSourceFileEntity savedFile = captor.getValue();

        assertEquals(runId, savedFile.getRunId());
        assertEquals(application, savedFile.getApplicationEntity());
        assertEquals(filePath, savedFile.getFilePath());
        assertEquals(fileHash, savedFile.getFileHash());
    }

    @Test
    void shouldSkipExistingSourceFileLink() {

        UUID runId = UUID.randomUUID();
        ApplicationEntity application = new ApplicationEntity();
        String filePath = "pages/LoginPage.js";
        String fileHash = "abc123";

        TestRunSourceFileEntity existingLink =
                new TestRunSourceFileEntity();

        existingLink.setFileHash(fileHash);

        when(testRunSourceFileRepository
                .findByRunIdAndApplicationEntityAndFilePath(
                        runId, application, filePath
                )).thenReturn(Optional.of(existingLink));

        testRunSourceFileService.linkSourceFileToTestRun(
                runId, application, filePath, fileHash
        );

        verify(testRunSourceFileRepository, never()).save(any());
    }

    @Test
    void shouldRejectDifferentFileVersionForSameTestRun() {

        UUID runId = UUID.randomUUID();
        ApplicationEntity application = new ApplicationEntity();
        String filePath = "pages/LoginPage.js";

        TestRunSourceFileEntity existingLink =
                new TestRunSourceFileEntity();

        existingLink.setFileHash("abc123");

        when(testRunSourceFileRepository
                .findByRunIdAndApplicationEntityAndFilePath(
                        runId, application, filePath
                )).thenReturn(Optional.of(existingLink));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> testRunSourceFileService.linkSourceFileToTestRun(
                        runId, application, filePath, "xyz789"
                )
        );

        assertEquals(
                "A different file version is already linked to this test run",
                exception.getMessage()
        );

        verify(testRunSourceFileRepository, never()).save(any());
    }
}

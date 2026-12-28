package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.ai.service.ingestion.FileHashService;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiTestExecutionDto;
import nl.testinsight.backend.common.flakytest.repository.FlakyTestRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class FlakyAiSourceCodeFingerprintService {

    private final FlakyTestRepository flakyTestRepository;
    private final FileHashService fileHashService;

    public FlakyAiSourceCodeFingerprintService(
            FlakyTestRepository flakyTestRepository,
            FileHashService fileHashService
    ) {
        this.flakyTestRepository = flakyTestRepository;
        this.fileHashService = fileHashService;
    }

    // Generates a fingerprint of the available source code versions.
    public String generateFingerprint(
            Integer applicationId,
            List<FlakyAiTestExecutionDto> executions
    ) {
        List<UUID> runIds = executions.stream()
                .map(FlakyAiTestExecutionDto::runId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (runIds.isEmpty()) {
            return fileHashService.calculateHash("");
        }

        List<String> sourceCodeVersions =
                flakyTestRepository.findSourceCodeVersions(
                        applicationId,
                        runIds
                );

        String content = String.join("\n", sourceCodeVersions);

        return fileHashService.calculateHash(content);
    }
}
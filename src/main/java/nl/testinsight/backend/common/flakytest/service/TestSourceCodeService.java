package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.ai.entity.TestRunSourceFileEntity;
import nl.testinsight.backend.common.ai.repository.TestRunSourceFileRepository;
import nl.testinsight.backend.common.ai.service.ingestion.SourceFileVersionService;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TestSourceCodeService {

    private final TestRunSourceFileRepository testRunSourceFileRepository;
    private final SourceFileVersionService sourceFileVersionService;

    public TestSourceCodeService(
            TestRunSourceFileRepository testRunSourceFileRepository,
            SourceFileVersionService sourceFileVersionService
    ) {
        this.testRunSourceFileRepository = testRunSourceFileRepository;
        this.sourceFileVersionService = sourceFileVersionService;
    }

    public Map<String, String> getSourceFiles(
            UUID runId,
            Integer applicationId
    ) {
        Map<String, String> sourceFiles = new HashMap<>();

        var files = testRunSourceFileRepository
                .findAllByRunIdAndApplicationEntity_Id(
                        runId, applicationId
                );

        for (var file : files) {
            var version = sourceFileVersionService.findSourceFileVersion(
                    file.getApplicationEntity(),
                    file.getFilePath(),
                    file.getFileHash()
            );

            if (version.isEmpty()) {
                return Map.of();
            }

            sourceFiles.put(
                    file.getFilePath(),
                    version.get().getContent()
            );
        }

        return sourceFiles;
    }
}
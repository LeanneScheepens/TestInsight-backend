package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.ai.service.ingestion.FileHashService;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class TestSourceHashService {

    private final FileHashService fileHashService;

    public TestSourceHashService(FileHashService fileHashService) {
        this.fileHashService = fileHashService;
    }

    public Optional<String> generateTestSourceHash(
            Set<String> dependencies,
            Map<String, String> sourceFiles
    ) {
        if (dependencies.isEmpty()
                || !sourceFiles.keySet().containsAll(dependencies)) {
            return Optional.empty();
        }

        String combinedHashes = dependencies.stream()
                .sorted()
                .map(filePath -> filePath + ":" +
                        fileHashService.generateFileHash(
                                sourceFiles.get(filePath)
                        ))
                .collect(Collectors.joining("\n"));

        return Optional.of(
                fileHashService.generateFileHash(combinedHashes)
        );
    }
}
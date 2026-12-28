package nl.testinsight.backend.common.ai.service.ingestion;

import nl.testinsight.backend.common.ai.entity.SourceFileVersionEntity;
import nl.testinsight.backend.common.ai.repository.SourceFileVersionRepository;
import nl.testinsight.backend.common.core.entity.ApplicationEntity;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class SourceFileVersionService {

    private final SourceFileVersionRepository repository;

    public SourceFileVersionService(
            SourceFileVersionRepository repository
    ) {
        this.repository = repository;
    }

    public void saveSourceFileVersion(
            ApplicationEntity application,
            String filePath,
            String fileHash,
            String content
    ) {
        if (repository.findByApplicationEntityAndFilePathAndFileHash(
                application, filePath, fileHash
        ).isPresent()) {
            return;
        }

        SourceFileVersionEntity sourceFile = new SourceFileVersionEntity();

        sourceFile.setApplicationEntity(application);
        sourceFile.setFilePath(filePath);
        sourceFile.setFileHash(fileHash);
        sourceFile.setContent(content);

        repository.save(sourceFile);
    }

    public Optional<SourceFileVersionEntity> findSourceFileVersion(
            ApplicationEntity application,
            String filePath,
            String fileHash
    ) {
        return repository.findByApplicationEntityAndFilePathAndFileHash(
                application,
                filePath,
                fileHash
        );
    }
}
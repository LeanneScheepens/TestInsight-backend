package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.flakytest.dto.FlakyAiAnalysisResponseDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiAnalysisSnapshotDto;
import nl.testinsight.backend.common.flakytest.dto.FlakyAiGeneratedAnalysisDto;
import nl.testinsight.backend.common.flakytest.entity.FlakyAiAnalysisEntity;
import nl.testinsight.backend.common.flakytest.mapper.FlakyAiAnalysisMapper;
import nl.testinsight.backend.common.flakytest.repository.FlakyAiAnalysisRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

@Service
public class FlakyAiAnalysisStorageService {

    private final FlakyAiAnalysisRepository repository;
    private final FlakyAiAnalysisMapper mapper;

    public FlakyAiAnalysisStorageService(
            FlakyAiAnalysisRepository repository,
            FlakyAiAnalysisMapper mapper
    ) {
        this.repository = repository;
        this.mapper = mapper;
    }

    // Retrieves an existing analysis for the same analysis context.
    @Transactional(readOnly = true)
    public Optional<FlakyAiAnalysisResponseDto> getExistingAnalysis(
            Integer testCaseId,
            String contextHash
    ) {
        return repository.findByTestCaseIdAndContextHash(
                        testCaseId,
                        contextHash
                )
                .map(mapper::toResponseDto);
    }

    // Stores a generated AI flakiness analysis.
    @Transactional
    public FlakyAiAnalysisResponseDto storeAnalysis(
            FlakyAiAnalysisSnapshotDto snapshot,
            FlakyAiGeneratedAnalysisDto generatedAnalysis,
            String modelName
    ) {
        FlakyAiAnalysisEntity entity =
                new FlakyAiAnalysisEntity(
                        snapshot.statistics().testCaseId(),
                        snapshot.contextHash(),
                        generatedAnalysis.flakinessSummary(),
                        generatedAnalysis.possibleCauses(),
                        generatedAnalysis.supportingEvidence(),
                        generatedAnalysis.relevantTestHistory(),
                        generatedAnalysis.uncertainty(),
                        modelName,
                        OffsetDateTime.now(ZoneOffset.UTC),
                        snapshot.dateRange().fromDate(),
                        snapshot.dateRange().toDate()
                );

        FlakyAiAnalysisEntity savedEntity =
                repository.save(entity);

        return mapper.toResponseDto(savedEntity);
    }
}
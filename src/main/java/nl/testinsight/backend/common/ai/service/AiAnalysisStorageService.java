package nl.testinsight.backend.common.ai.service;

import jakarta.persistence.EntityManager;
import nl.testinsight.backend.common.ai.dto.AiAnalysisResponseDto;
import nl.testinsight.backend.common.ai.dto.AiEvidenceDto;
import nl.testinsight.backend.common.ai.dto.AiGeneratedAnalysisDto;
import nl.testinsight.backend.common.ai.entity.AiAnalysisEntity;
import nl.testinsight.backend.common.ai.mapper.AiAnalysisMapper;
import nl.testinsight.backend.common.ai.repository.AiAnalysisStorageRepository;
import nl.testinsight.backend.common.core.entity.TestResultEntity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Manages the storage and retrieval of AI analyses
 * and links them to the corresponding test results.
 */
@Service
public class AiAnalysisStorageService {

    private final AiAnalysisStorageRepository aiAnalysisStorageRepository;
    private final EntityManager entityManager;
    private final AiAnalysisMapper aiAnalysisMapper;
    private final String modelName;

    public AiAnalysisStorageService(
            AiAnalysisStorageRepository aiAnalysisStorageRepository,
            EntityManager entityManager,
            AiAnalysisMapper aiAnalysisMapper,
            @Value("${spring.ai.openai.chat.model}") String modelName
    ) {
        this.aiAnalysisStorageRepository = aiAnalysisStorageRepository;
        this.entityManager = entityManager;
        this.aiAnalysisMapper = aiAnalysisMapper;
        this.modelName = modelName;
    }

    /**
     * Retrieves a stored AI analysis for the specified test result.
     */
    @Transactional(readOnly = true)
    public Optional<AiAnalysisResponseDto> findExistingAnalysis(
            Integer testResultId
    ) {
        return aiAnalysisStorageRepository
                .findByTestResultEntity_Id(testResultId)
                .map(aiAnalysisMapper::toResponseDto);
    }

    /**
     * Stores the generated AI analysis, links it to the corresponding
     * test result and returns the saved analysis as a response DTO.
     */
    @Transactional
    public AiAnalysisResponseDto saveAnalysis(
            Integer testResultId,
            AiGeneratedAnalysisDto analysis,
            List<AiEvidenceDto> resolveEvidence
    ) {
        // Get a reference to the existing test result.
        TestResultEntity testResult = entityManager.getReference(
                TestResultEntity.class,
                testResultId
        );

        AiAnalysisEntity aiAnalysis = new AiAnalysisEntity();

        aiAnalysis.setTestResultEntity(testResult);
        aiAnalysis.setAnalysis(
                aiAnalysisMapper.toJson(analysis, resolveEvidence)
        );
        aiAnalysis.setModelName(modelName);

        AiAnalysisEntity savedAnalysis =
                aiAnalysisStorageRepository.save(aiAnalysis);

        return aiAnalysisMapper.toResponseDto(savedAnalysis);
    }
}
package nl.testinsight.backend.common.ai.service;

import jakarta.persistence.EntityManager;
import nl.testinsight.backend.common.ai.dto.AiAnalysisResponseDto;
import nl.testinsight.backend.common.ai.dto.AiGeneratedAnalysisDto;
import nl.testinsight.backend.common.ai.entity.AiAnalysisEntity;
import nl.testinsight.backend.common.ai.mapper.AiAnalysisMapper;
import nl.testinsight.backend.common.ai.repository.AiAnalysisStorageRepository;
import nl.testinsight.backend.common.core.entity.TestResultEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiAnalysisStorageServiceTest {

    private static final String MODEL_NAME = "fontys-deepseek-v4.1-flash";

    @Mock
    private AiAnalysisStorageRepository aiAnalysisStorageRepository;
    @Mock
    private EntityManager entityManager;
    @Mock
    private AiAnalysisMapper aiAnalysisMapper;

    private AiAnalysisStorageService aiAnalysisStorageService;

    @BeforeEach
    void setUp() {

        aiAnalysisStorageService = new AiAnalysisStorageService(
                aiAnalysisStorageRepository,
                entityManager,
                aiAnalysisMapper,
                MODEL_NAME
        );
    }

    @Test
    void shouldReturnExistingAnalysis() {

        // Arrange
        Integer testResultId = 248;
        AiAnalysisEntity storedAnalysis = new AiAnalysisEntity();
        AiAnalysisResponseDto expectedResponse = mock(AiAnalysisResponseDto.class);

        when(aiAnalysisStorageRepository.findByTestResultEntity_Id(testResultId))
                .thenReturn(Optional.of(storedAnalysis));

        when(aiAnalysisMapper.toResponseDto(storedAnalysis))
                .thenReturn(expectedResponse);

        // Act
        Optional<AiAnalysisResponseDto> result =
                aiAnalysisStorageService.findExistingAnalysis(testResultId);

        // Assert
        assertEquals(Optional.of(expectedResponse), result);

        verify(aiAnalysisStorageRepository).findByTestResultEntity_Id(testResultId);
        verify(aiAnalysisMapper).toResponseDto(storedAnalysis);
    }

    @Test
    void shouldReturnEmptyWhenNoAnalysisExists() {

        // Arrange
        Integer testResultId = 248;

        when(aiAnalysisStorageRepository.findByTestResultEntity_Id(testResultId))
                .thenReturn(Optional.empty());

        // Act
        Optional<AiAnalysisResponseDto> result =
                aiAnalysisStorageService.findExistingAnalysis(testResultId);

        // Assert
        assertTrue(result.isEmpty());

        verify(aiAnalysisStorageRepository).findByTestResultEntity_Id(testResultId);
        verifyNoInteractions(aiAnalysisMapper);
    }

    @Test
    void shouldSaveAnalysisAndLinkItToTestResult() {

        // Arrange
        Integer testResultId = 248;
        TestResultEntity testResult = mock(TestResultEntity.class);
        AiGeneratedAnalysisDto analysis = mock(AiGeneratedAnalysisDto.class);
        String analysisJson = "{\"failureSummary\":\"The bill payment test failed.\"}";
        AiAnalysisEntity savedAnalysis = new AiAnalysisEntity();
        AiAnalysisResponseDto expectedResponse = mock(AiAnalysisResponseDto.class);

        when(entityManager.getReference(TestResultEntity.class, testResultId))
                .thenReturn(testResult);

        when(aiAnalysisMapper.toJson(analysis))
                .thenReturn(analysisJson);

        when(aiAnalysisStorageRepository.save(any(AiAnalysisEntity.class)))
                .thenReturn(savedAnalysis);

        when(aiAnalysisMapper.toResponseDto(same(savedAnalysis)))
                .thenReturn(expectedResponse);

        // Act
        AiAnalysisResponseDto result =
                aiAnalysisStorageService.saveAnalysis(testResultId, analysis);

        // Assert
        assertSame(expectedResponse, result);

        ArgumentCaptor<AiAnalysisEntity> analysisCaptor =
                ArgumentCaptor.forClass(AiAnalysisEntity.class);

        verify(aiAnalysisStorageRepository).save(analysisCaptor.capture());

        AiAnalysisEntity submittedAnalysis = analysisCaptor.getValue();

        assertSame(testResult, submittedAnalysis.getTestResultEntity());
        assertEquals(analysisJson, submittedAnalysis.getAnalysis());
        assertEquals(MODEL_NAME, submittedAnalysis.getModelName());

        verify(aiAnalysisMapper).toResponseDto(same(savedAnalysis));
    }
}

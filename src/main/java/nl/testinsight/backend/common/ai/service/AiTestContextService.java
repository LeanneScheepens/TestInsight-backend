package nl.testinsight.backend.common.ai.service;

import nl.testinsight.backend.common.ai.dto.AiTestContextDto;
import nl.testinsight.backend.common.ai.dto.AiTestHistoryDto;
import nl.testinsight.backend.common.ai.repository.AiTestContextRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Retrieves and validates test result information and execution
 * history to provide context for AI failure analysis.
 */
@Service
@Transactional(readOnly = true)
public class AiTestContextService {

    private final AiTestContextRepository aiTestContextRepository;

    public AiTestContextService(AiTestContextRepository aiTestContextRepository) {
        this.aiTestContextRepository = aiTestContextRepository;
    }

    /**
     * Retrieves the selected test result and validates
     * that the test exists and has failed.
     */
    public AiTestContextDto getFailedTestContext(Integer testResultId) {

        AiTestContextDto testContext = aiTestContextRepository
                .findAiTestContextById(testResultId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Test result not found"
                ));

        if (!"FAILED".equals(testContext.status())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "AI analysis is only available for failed tests"
            );
        }

        return testContext;
    }

    /**
     * Retrieves previous executions of the same test
     * to provide historical context for the AI analysis.
     */
    public List<AiTestHistoryDto> getTestHistory(Integer testResultId) {

        return aiTestContextRepository
                .findTestHistoryByTestResultId(testResultId);
    }
}
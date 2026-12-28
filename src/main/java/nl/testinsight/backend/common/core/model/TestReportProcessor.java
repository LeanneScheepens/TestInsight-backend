package nl.testinsight.backend.common.core.model;

import nl.testinsight.backend.common.core.dto.TestDataDto;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public interface TestReportProcessor<T> {
    /**
     * Processes the test result report into the generic {@link TestDataDto}
     * @param report test result report
     * @return the collection of {@link TestDataDto}
     */
    List<TestDataDto> process(T report);
}

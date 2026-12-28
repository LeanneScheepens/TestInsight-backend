package nl.testinsight.backend.common.flakytest.service;

import nl.testinsight.backend.common.flakytest.dto.FlakyTestDto;
import nl.testinsight.backend.common.flakytest.enums.FlakinessLevel;
import org.springframework.stereotype.Service;

@Service
public class FlakinessClassificationService {

    private static final int MIN_EXECUTIONS = 5;
    private static final double MIN_SWITCH_RATE = 30.0;

    public FlakinessLevel classify(FlakyTestDto test) {

        if (test.recoveredRuns() >= 2
                || test.unchangedCodeSwitches() >= 2
                || (test.recoveredRuns() > 0
                && test.unchangedCodeSwitches() > 0)) {

            return FlakinessLevel.MOST_LIKELY_FLAKY;
        }

        if (test.recoveredRuns() > 0
                || test.unchangedCodeSwitches() > 0) {

            return FlakinessLevel.LIKELY_FLAKY;
        }

        if (test.totalExecutions() >= MIN_EXECUTIONS
                && test.switchRate() >= MIN_SWITCH_RATE) {

            return FlakinessLevel.POTENTIALLY_FLAKY;
        }

        return FlakinessLevel.POTENTIALLY_NOT_FLAKY;
    }
}
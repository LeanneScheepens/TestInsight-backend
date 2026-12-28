package nl.testinsight.backend.common.flakytest.service;

import java.util.Map;
import java.util.Set;

public interface TestSourceDependencyResolver {

    Set<String> resolveDependencies(
            String testName,
            Map<String, String> sourceFiles

    );
}
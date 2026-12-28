package nl.testinsight.backend.source.cucumber;

import nl.testinsight.backend.common.flakytest.service.TestSourceDependencyResolver;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class CucumberSourceDependencyResolver
        implements TestSourceDependencyResolver {

    private static final Pattern STEP_PATTERN = Pattern.compile(
            "^(Given|When|Then|And|But)\\s+(.+)$"
    );

    private static final Pattern REQUIRE_PATTERN = Pattern.compile(
            "require\\s*\\(\\s*['\"](\\.[^'\"]+)['\"]\\s*\\)"
    );

    @Override
    public Set<String> resolveDependencies(
            String testName,
            Map<String, String> sourceFiles
    ) {
        Set<String> dependencies = new HashSet<>();

        Set<String> featureFiles = findFeatureFiles(
                testName, sourceFiles
        );

        // A scenario must be uniquely identifiable.
        if (featureFiles.size() != 1) {
            return Set.of();
        }

        String featureFile = featureFiles.iterator().next();
        dependencies.add(featureFile);

        Set<String> steps = extractScenarioSteps(
                testName,
                sourceFiles.get(featureFile)
        );

        if (steps.isEmpty()) {
            return Set.of();
        }

        for (String step : steps) {
            Set<String> stepDefinitionFiles =
                    findStepDefinitionFiles(step, sourceFiles);

            // Every step must have an identifiable definition.
            if (stepDefinitionFiles.size() != 1) {
                return Set.of();
            }

            for (String stepDefinitionFile : stepDefinitionFiles) {
                if (!collectDependencies(
                        stepDefinitionFile,
                        sourceFiles,
                        dependencies
                )) {
                    return Set.of();
                }
            }
        }

        return dependencies;
    }

    private Set<String> findFeatureFiles(
            String testName,
            Map<String, String> sourceFiles
    ) {
        return sourceFiles.entrySet().stream()
                .filter(entry -> entry.getKey().endsWith(".feature"))
                .filter(entry -> entry.getValue().lines()
                        .map(String::strip)
                        .anyMatch(line ->
                                line.equals("Scenario: " + testName)))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    private Set<String> extractScenarioSteps(
            String testName,
            String featureContent
    ) {
        Set<String> steps = new HashSet<>();

        boolean inBackground = false;
        boolean inTargetScenario = false;
        int matchingScenarios = 0;

        for (String line : featureContent.lines().toList()) {
            line = line.strip();

            // Unsupported Gherkin structures.
            if (line.startsWith("Rule:")
                    || line.startsWith("Scenario Outline:")
                    || line.startsWith("Scenario Template:")) {
                return Set.of();
            }

            if (line.startsWith("Background:")) {
                inBackground = true;
                inTargetScenario = false;

            } else if (line.startsWith("Scenario:")) {
                inBackground = false;
                inTargetScenario =
                        line.equals("Scenario: " + testName);

                if (inTargetScenario) {
                    matchingScenarios++;
                }

            } else if (inBackground || inTargetScenario) {
                Matcher matcher = STEP_PATTERN.matcher(line);

                if (matcher.matches()) {
                    steps.add(matcher.group(2));
                }
            }
        }

        return matchingScenarios == 1 ? steps : Set.of();
    }

    private Set<String> findStepDefinitionFiles(
            String step,
            Map<String, String> sourceFiles
    ) {
        Pattern stepDefinitionPattern = Pattern.compile(
                "\\b(?:Given|When|Then|defineStep)\\s*\\(\\s*"
                        + "(?:'" + Pattern.quote(step) + "'"
                        + "|\"" + Pattern.quote(step) + "\")"
                        + "\\s*,"
        );

        return sourceFiles.entrySet().stream()
                .filter(entry -> entry.getKey().endsWith(".js"))
                .filter(entry -> stepDefinitionPattern
                        .matcher(entry.getValue()).find())
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    private Optional<Set<String>> findImportedFiles(
            String filePath,
            Map<String, String> sourceFiles
    ) {
        Set<String> importedFiles = new HashSet<>();

        Matcher matcher = REQUIRE_PATTERN.matcher(
                sourceFiles.get(filePath)
        );

        while (matcher.find()) {
            Path importedPath = Path.of(filePath)
                    .resolveSibling(matcher.group(1))
                    .normalize();

            String normalizedPath = importedPath.toString()
                    .replace('\\', '/');

            if (sourceFiles.containsKey(normalizedPath)) {
                importedFiles.add(normalizedPath);

            } else if (sourceFiles.containsKey(normalizedPath + ".js")) {
                importedFiles.add(normalizedPath + ".js");

            } else if (sourceFiles.containsKey(normalizedPath + "/index.js")) {
                importedFiles.add(normalizedPath + "/index.js");

            } else {
                // A required local source file is missing.
                return Optional.empty();
            }
        }

        return Optional.of(importedFiles);
    }

    private boolean collectDependencies(
            String filePath,
            Map<String, String> sourceFiles,
            Set<String> dependencies
    ) {
        // Prevent duplicate processing and circular dependencies.
        if (!dependencies.add(filePath)) {
            return true;
        }

        Optional<Set<String>> importedFiles =
                findImportedFiles(filePath, sourceFiles);

        if (importedFiles.isEmpty()) {
            return false;
        }

        for (String importedFile : importedFiles.get()) {
            if (!collectDependencies(
                    importedFile,
                    sourceFiles,
                    dependencies
            )) {
                return false;
            }
        }

        return true;
    }
}
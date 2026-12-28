package nl.testinsight.backend.common.ai.service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Coordinates simultaneous AI analysis requests and prevents
 * duplicate generation for the same analysis key.
 */
public class AiAnalysisRequestCoordinator<K, T> {

    private final ConcurrentHashMap<K, CompletableFuture<T>>
            runningAnalyses = new ConcurrentHashMap<>();

    /**
     * Executes an analysis or waits for an existing request
     * with the same analysis key.
     */
    public T execute(K analysisKey, Supplier<T> analysisTask) {

        CompletableFuture<T> newAnalysis =
                new CompletableFuture<>();

        CompletableFuture<T> runningAnalysis =
                runningAnalyses.putIfAbsent(
                        analysisKey,
                        newAnalysis
                );

        if (runningAnalysis != null) {
            return waitForRunningAnalysis(runningAnalysis);
        }

        try {
            T analysis = analysisTask.get();

            newAnalysis.complete(analysis);

            return analysis;

        } catch (RuntimeException | Error exception) {

            newAnalysis.completeExceptionally(exception);

            throw exception;

        } finally {

            runningAnalyses.remove(
                    analysisKey,
                    newAnalysis
            );
        }
    }

    /**
     * Waits for an ongoing analysis and propagates
     * its result or underlying exception.
     */
    private T waitForRunningAnalysis(
            CompletableFuture<T> runningAnalysis
    ) {
        try {
            return runningAnalysis.join();

        } catch (CompletionException exception) {

            if (exception.getCause()
                    instanceof RuntimeException cause) {
                throw cause;
            }

            if (exception.getCause() instanceof Error cause) {
                throw cause;
            }

            throw exception;
        }
    }
}
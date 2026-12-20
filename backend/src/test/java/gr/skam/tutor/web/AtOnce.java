package gr.skam.tutor.web;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Runs requests at the same moment, as a double tap or two devices do. */
final class AtOnce {

    private AtOnce() {
        // Static helper only.
    }

    /** Starts every call on its own thread and returns the results in the order given. */
    static List<Integer> run(List<Callable<Integer>> calls)
            throws InterruptedException, ExecutionException {
        try (ExecutorService threads = Executors.newFixedThreadPool(calls.size())) {
            List<Integer> results = new ArrayList<>();
            for (Future<Integer> result : threads.invokeAll(calls)) {
                results.add(result.get());
            }
            return results;
        }
    }
}

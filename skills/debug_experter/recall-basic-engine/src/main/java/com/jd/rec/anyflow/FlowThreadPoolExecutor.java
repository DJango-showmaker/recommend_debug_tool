package com.jd.rec.anyflow;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

public class FlowThreadPoolExecutor implements GraphExecutor {

    private ExecutorService executor;

    public FlowThreadPoolExecutor(ExecutorService service) {
        this.executor = service;
    }

    /**
     * Stop the executor
     */
    public void stop() {
        if (executor != null) {
            executor.shutdown();
            try {
                if (!executor.awaitTermination(60, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            }
            catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public Closure createClosure() {
        return Closure.create(this);
    }

    @Override
    public int run(GraphVertex vertex, GraphVertexClosure closure) {
        if (executor == null) {
            return -1;
        }

        try {
            CompletableFuture.runAsync(() -> {
                try {
                    vertex.run(closure);
                }
                catch (Exception e) {
                    // Handle exception
                }
            }, executor);
            return 0;
        }
        catch (Exception e) {
            return -1;
        }
    }

    @Override
    public int run(ClosureContext closure, java.util.function.Consumer<Closure> callback) {
        if (executor == null) {
            return -1;
        }

        try {
            CompletableFuture.runAsync(() -> {
                try {
                    closure.run(callback);
                }
                catch (Exception e) {
                    // Handle exception
                }
            }, executor);
            return 0;
        }
        catch (Exception e) {
            return -1;
        }
    }

}

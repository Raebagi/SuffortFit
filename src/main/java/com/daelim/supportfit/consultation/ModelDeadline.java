package com.daelim.supportfit.consultation;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class ModelDeadline implements AutoCloseable {
    private static final ThreadLocal<ModelDeadline> DEADLINE = new ThreadLocal<>();
    private final ModelDeadline previous = DEADLINE.get();
    private final long expiresAt;
    private boolean unavailable;

    static void markUnavailable() {
        var current = DEADLINE.get();
        if (current != null) current.unavailable = true;
    }

    boolean unavailable() { return unavailable; }

    ModelDeadline(Duration budget) {
        expiresAt = System.nanoTime() + budget.toNanos();
        DEADLINE.set(this);
    }

    static Duration remaining(Duration maximum) {
        var deadline = DEADLINE.get();
        if (deadline == null) return maximum;
        long nanos = deadline.expiresAt - System.nanoTime();
        if (nanos <= 0) throw new ProcessingTimeout();
        return Duration.ofNanos(Math.min(nanos, maximum.toNanos()));
    }

    // Bound the entire response, including a stalled body after headers arrive.
    static HttpResponse<String> send(HttpClient client, HttpRequest request) throws IOException, InterruptedException {
        long nanos = remaining(request.timeout().orElseThrow()).toNanos();
        var pending = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        try {
            var response = pending.get(nanos, TimeUnit.NANOSECONDS);
            if (response.statusCode() != 200) markUnavailable();
            return response;
        } catch (TimeoutException timeout) {
            throw new ProcessingTimeout();
        } catch (ExecutionException failure) {
            if (failure.getCause() instanceof java.net.http.HttpTimeoutException) throw new ProcessingTimeout();
            markUnavailable();
            throw new IOException(failure.getCause());
        } finally {
            if (!pending.isDone()) pending.cancel(true);
        }
    }

    @Override public void close() {
        if (previous == null) DEADLINE.remove();
        else DEADLINE.set(previous);
    }
}
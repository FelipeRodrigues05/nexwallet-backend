package dev.labs.nexwallet.common.observability;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Publishes the fastest request per endpoint, {@code nexwallet_http_server_requests_min_seconds},
 * next to Micrometer's {@code http_server_requests_seconds_max}, which has no minimum.
 *
 * <p>Like that max, the value covers a sliding window (the last one to two minutes) and is NaN
 * when the endpoint had no request in it. Endpoints are tagged by route template, as Micrometer
 * does ({@code /accounts/{id}}, not {@code /accounts/42}), and the number of series is capped.
 * Without a {@link MeterRegistry} (web slice tests) it only passes requests through.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RequestMinLatencyFilter extends OncePerRequestFilter {

    static final String METRIC = "nexwallet.http.server.requests.min";
    static final long WINDOW_NANOS = 60_000_000_000L;
    private static final int MAX_SERIES = 500;

    private final MeterRegistry registry;
    private final LongSupplier clock;
    private final Map<Key, WindowMin> windows = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public RequestMinLatencyFilter(ObjectProvider<MeterRegistry> registry) {
        this(registry.getIfAvailable(), System::nanoTime);
    }

    RequestMinLatencyFilter(MeterRegistry registry, LongSupplier clock) {
        this.registry = registry;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return registry == null || request.getRequestURI().startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long started = clock.getAsLong();
        try {
            chain.doFilter(request, response);
        } finally {
            long now = clock.getAsLong();
            Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            Key key = new Key(request.getMethod(), pattern != null ? pattern.toString() : "UNKNOWN",
                    outcome(response.getStatus()));
            WindowMin window = windows.get(key);
            if (window == null && windows.size() < MAX_SERIES) {
                window = windows.computeIfAbsent(key, this::register);
            }
            if (window != null) {
                window.record((now - started) / 1e9, now);
            }
        }
    }

    private WindowMin register(Key key) {
        WindowMin window = new WindowMin(clock.getAsLong());
        Gauge.builder(METRIC, window, w -> w.value(clock.getAsLong()))
                .description("Fastest request in the last one to two minutes, by endpoint")
                .baseUnit("seconds")
                .tags("method", key.method(), "uri", key.uri(), "outcome", key.outcome())
                .strongReference(true)
                .register(registry);
        return window;
    }

    private static String outcome(int status) {
        if (status >= 500) return "SERVER_ERROR";
        if (status >= 400) return "CLIENT_ERROR";
        return "SUCCESS";
    }

    private record Key(String method, String uri, String outcome) {
    }

    /** Minimum over the current and the previous window, so the value never drops to empty at a rotation. */
    static final class WindowMin {
        private long windowStart;
        private double current = Double.NaN;
        private double previous = Double.NaN;

        WindowMin(long now) {
            this.windowStart = now;
        }

        synchronized void record(double seconds, long now) {
            rotate(now);
            if (Double.isNaN(current) || seconds < current) current = seconds;
        }

        synchronized double value(long now) {
            rotate(now);
            if (Double.isNaN(previous)) return current;
            if (Double.isNaN(current)) return previous;
            return Math.min(previous, current);
        }

        private void rotate(long now) {
            long elapsed = now - windowStart;
            if (elapsed < WINDOW_NANOS) return;
            previous = elapsed < 2 * WINDOW_NANOS ? current : Double.NaN;
            current = Double.NaN;
            windowStart = now;
        }
    }
}

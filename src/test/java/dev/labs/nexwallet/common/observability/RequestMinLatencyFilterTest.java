package dev.labs.nexwallet.common.observability;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class RequestMinLatencyFilterTest {

    private static final long MS = 1_000_000L;

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final AtomicLong clock = new AtomicLong(0);
    private final RequestMinLatencyFilter filter = new RequestMinLatencyFilter(registry, clock::get);

    @Test
    void reportsTheFastestRequestPerRouteTemplate() throws Exception {
        request("/accounts/{id}", 200, 80);
        request("/accounts/{id}", 200, 30);
        request("/accounts/{id}", 200, 50);

        assertThat(min("/accounts/{id}", "SUCCESS")).isEqualTo(0.030);
    }

    @Test
    void separatesOutcomesAndForgetsOldWindows() throws Exception {
        request("/pix/transfer", 200, 40);
        request("/pix/transfer", 503, 2000);
        assertThat(min("/pix/transfer", "SERVER_ERROR")).isEqualTo(2.0);

        clock.addAndGet(RequestMinLatencyFilter.WINDOW_NANOS); // next window: the old minimum still shows
        assertThat(min("/pix/transfer", "SUCCESS")).isEqualTo(0.040);

        clock.addAndGet(2 * RequestMinLatencyFilter.WINDOW_NANOS); // two quiet windows later: no data
        assertThat(min("/pix/transfer", "SUCCESS")).isNaN();
    }

    @Test
    void ignoresActuatorEndpoints() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/prometheus");
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> clock.addAndGet(5 * MS));

        assertThat(registry.find(RequestMinLatencyFilter.METRIC).gauges()).isEmpty();
    }

    private void request(String pattern, int status, long millis) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/x");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> {
            clock.addAndGet(millis * MS);
            req.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, pattern);
            ((MockHttpServletResponse) res).setStatus(status);
        });
    }

    private double min(String uri, String outcome) {
        Gauge gauge = registry.get(RequestMinLatencyFilter.METRIC).tag("uri", uri).tag("outcome", outcome).gauge();
        return gauge.value();
    }
}

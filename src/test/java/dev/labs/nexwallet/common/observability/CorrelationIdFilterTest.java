package dev.labs.nexwallet.common.observability;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void keepsAPlainIdSuppliedByTheCaller() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/accounts");
        request.addHeader(CorrelationId.HEADER, "front-abc_123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> during = new AtomicReference<>();

        filter.doFilter(request, response, (req, res) -> during.set(MDC.get(CorrelationId.MDC_KEY)));

        assertThat(during.get()).isEqualTo("front-abc_123");
        assertThat(response.getHeader(CorrelationId.HEADER)).isEqualTo("front-abc_123");
        assertThat(MDC.get(CorrelationId.MDC_KEY)).isNull();
    }

    @Test
    void replacesAMissingOrUnsafeIdWithAGeneratedOne() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/accounts");
        request.addHeader(CorrelationId.HEADER, "bad\nheader injected");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> during = new AtomicReference<>();

        filter.doFilter(request, response, (req, res) -> during.set(MDC.get(CorrelationId.MDC_KEY)));

        assertThat(during.get()).matches("[0-9a-f-]{36}");
        assertThat(response.getHeader(CorrelationId.HEADER)).isEqualTo(during.get());
    }
}

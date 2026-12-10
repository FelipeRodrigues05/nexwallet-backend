package dev.labs.nexwallet.benchmark;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.labs.nexwallet.auth.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:benchmark;MODE=PostgreSQL;NON_KEYWORDS=MONTH,YEAR;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.hikari.maximum-pool-size=10",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true",
        "spring.jpa.open-in-view=false",
        "spring.flyway.enabled=false",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.mail.host=localhost",
        "management.endpoint.health.probes.enabled=true",
        "app.outbox.relay.enabled=false",
        "app.investment.scheduler.cron=-",
        "app.card.bill.close.cron=-",
        "app.boleto.expire.cron=-",
        "app.scheduling.cron=-"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@EnabledIfSystemProperty(named = "nexwallet.benchmark.output", matches = ".+")
class HttpBenchmarkTest {

    private static final Duration WARMUP = Duration.ofSeconds(3);
    private static final Duration MEASUREMENT = Duration.ofSeconds(4);
    private static final int TRIALS = 3;

    @Autowired private MockMvc mvc;
    @Autowired private JwtTokenProvider tokens;
    @Autowired private ObjectMapper json;

    @Test
    void benchmarkReadRoutes() throws Exception {
        String bearer = "Bearer " + tokens.generateToken("benchmark", "Local benchmark");
        var liveness = new Scenario("/actuator/health/liveness", null);
        var catalog = new Scenario("/investment/products", bearer);
        assertEquals("UP", json.readTree(request(liveness).getContentAsByteArray()).path("status").asText());
        assertEquals(6, json.readTree(request(catalog).getContentAsByteArray()).size());

        var runs = new ArrayList<Run>();
        for (var scenario : List.of(liveness, catalog)) {
            for (int concurrency : List.of(1, 8, 32)) {
                Run warmup = run(scenario, concurrency, 0, WARMUP);
                assertTrue(warmup.statusCounts().keySet().equals(Set.of(200)),
                        () -> "Warm-up failed for " + scenario.path() + ": " + warmup.statusCounts());
                for (int trial = 1; trial <= TRIALS; trial++) {
                    runs.add(run(scenario, concurrency, trial, MEASUREMENT));
                }
            }
        }

        json.writerWithDefaultPrettyPrinter().writeValue(
                Path.of(System.getProperty("nexwallet.benchmark.output")).toFile(),
                Map.of("service", "backend", "mode", "mockmvc-h2", "runtime", Runtime.version().toString(),
                        "warmup_seconds", WARMUP.toSeconds(), "measurement_seconds", MEASUREMENT.toSeconds(),
                        "runs", runs));
        for (var run : runs) {
            assertEquals(Set.of(200), run.statusCounts().keySet(), run.path());
        }
    }

    private Run run(Scenario scenario, int concurrency, int trial, Duration duration) throws Exception {
        var ready = new CountDownLatch(concurrency);
        var start = new CountDownLatch(1);
        var workers = new ArrayList<Future<WorkerResult>>();
        long[] deadline = new long[1];

        try (var executor = Executors.newFixedThreadPool(concurrency)) {
            for (int i = 0; i < concurrency; i++) {
                workers.add(executor.submit(() -> {
                    var statuses = new HashMap<Integer, Long>();
                    var hist = new HashMap<Long, Long>();
                    ready.countDown();
                    start.await();
                    long began;
                    while ((began = System.nanoTime()) < deadline[0]) {
                        int status = request(scenario).getStatus();
                        long micros = (System.nanoTime() - began) / 1_000;
                        statuses.merge(status, 1L, Long::sum);
                        if (status == 200 && trial != 0) {
                            hist.merge(micros, 1L, Long::sum);
                        }
                    }
                    return new WorkerResult(statuses, hist, System.nanoTime());
                }));
            }
            ready.await();
            long began = System.nanoTime();
            deadline[0] = began + duration.toNanos();
            start.countDown();

            Map<Integer, Long> statuses = new HashMap<>();
            Map<Long, Long> hist = new HashMap<>();
            long finished = began;
            for (var worker : workers) {
                var result = worker.get();
                result.statuses().forEach((status, count) -> statuses.merge(status, count, Long::sum));
                result.histogram().forEach((micros, count) -> hist.merge(micros, count, Long::sum));
                finished = Math.max(finished, result.finished());
            }
            return new Run(scenario.path(), concurrency, trial, (finished - began) / 1e9, statuses, hist);
        }
    }

    private MockHttpServletResponse request(Scenario scenario) throws Exception {
        var request = get(scenario.path());
        if (scenario.authorization() != null) {
            request.header("Authorization", scenario.authorization());
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private record Scenario(String path, String authorization) {}
    private record WorkerResult(Map<Integer, Long> statuses, Map<Long, Long> histogram, long finished) {}
    private record Run(String path, int concurrency, int trial, double seconds,
                       Map<Integer, Long> statusCounts, Map<Long, Long> latencyUs) {}
}

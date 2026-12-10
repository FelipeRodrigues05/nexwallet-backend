# NexWallet HTTP benchmark

December 10, 2026 · Backend and compliance-engine

## What ran

The benchmark covers a liveness check and an authenticated business read in each service. The test session denied local socket operations and Docker access, so the measured runs dispatch requests in-process. The included HTTP runner measures the same routes against a running stack.

| Service | Route | Measured path |
| --- | --- | --- |
| Backend | `GET /actuator/health/liveness` | Spring MVC, security filter chain, Actuator liveness state and JSON response |
| Backend | `GET /investment/products` | Spring MVC, real JWT verification, catalog service, JPA/Hikari query against in-memory H2 and JSON response for six seeded products |
| Compliance engine | `GET /health/liveness` | Go `net/http` router, middleware, metrics and JSON response |
| Compliance engine | `GET /kyc/credit-score/7` | Go router, middleware, real JWT verification and user check, production score calculation on two fixture accounts with approved KYC, and JSON response |

Both harnesses start workers together. Each worker starts its next request after the previous one finishes. Each route runs at 1, 8 and 32 concurrent workers, with a 3-second warm-up and three 4-second trials per concurrency. The two services run sequentially on the same machine. The harnesses check the expected bodies before load. At the end of each trial they stop starting requests and drain any in flight.

The test machine was an Intel Core i5-13420H with 12 logical CPUs, approximately 15.3 GiB RAM and x86-64 Arch Linux. The backend used Spring Boot 3.5.3 on Java `21.0.13.1+2` with a 256 MiB initial heap, a 768 MiB maximum heap and a 10-connection H2 pool. The compliance engine used `go1.27.5-X:nodwarf5` with `GOMAXPROCS=12`. Backend source was at `111b3a2` and compliance engine source at `fece694`, with the benchmark additions in the working trees.

## Results

Across 36 measured trials, the backend returned **1,189,307** HTTP 200 responses and the compliance engine returned **10,384,209**. Both recorded zero errors.

### Backend

| Route | Workers | HTTP 200 | Req/s | Mean (ms) | p50 (ms) | p95 (ms) | p99 (ms) | Slowest 1% mean (ms) | 1% low (req/s) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `/actuator/health/liveness` | 1 | 153,482 | 15,560.1 | 0.063 | 0.057 | 0.089 | 0.126 | 0.289 | 3,465.8 |
| `/actuator/health/liveness` | 8 | 405,595 | 34,399.7 | 0.231 | 0.171 | 0.388 | 0.522 | 1.359 | 735.6 |
| `/actuator/health/liveness` | 32 | 394,435 | 32,533.2 | 0.974 | 0.281 | 5.347 | 11.934 | 18.261 | 54.8 |
| `/investment/products` | 1 | 15,949 | 1,134.2 | 0.879 | 0.751 | 1.761 | 2.632 | 3.036 | 329.4 |
| `/investment/products` | 8 | 102,852 | 8,598.5 | 0.926 | 0.750 | 1.883 | 3.661 | 4.553 | 219.6 |
| `/investment/products` | 32 | 116,994 | 9,749.0 | 3.274 | 1.245 | 9.004 | 12.198 | 14.569 | 68.6 |

### Compliance engine

| Route | Workers | HTTP 200 | Req/s | Mean (ms) | p50 (ms) | p95 (ms) | p99 (ms) | Slowest 1% mean (ms) | 1% low (req/s) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `/health/liveness` | 1 | 2,388,302 | 198,872.1 | 0.004 | 0.003 | 0.008 | 0.023 | 0.078 | 12,776.8 |
| `/health/liveness` | 8 | 2,002,034 | 168,068.9 | 0.046 | 0.014 | 0.233 | 0.699 | 1.024 | 976.3 |
| `/health/liveness` | 32 | 2,548,511 | 211,700.4 | 0.150 | 0.016 | 0.191 | 5.411 | 9.409 | 106.3 |
| `/kyc/credit-score/7` | 1 | 872,409 | 72,657.2 | 0.013 | 0.008 | 0.023 | 0.109 | 0.184 | 5,436.6 |
| `/kyc/credit-score/7` | 8 | 1,188,621 | 98,597.2 | 0.080 | 0.034 | 0.359 | 0.866 | 1.288 | 776.3 |
| `/kyc/credit-score/7` | 32 | 1,384,332 | 113,345.5 | 0.281 | 0.039 | 0.317 | 8.261 | 18.018 | 55.5 |

The backend catalog went from 8,599 to 9,749 req/s between 8 and 32 workers, while p99 rose from 3.661 to 12.198 ms. The compliance credit-score route went from 98,597 to 113,346 req/s over the same worker counts, while p99 rose from 0.866 to 8.261 ms.

The backend single-worker liveness trials ranged from 5,178 to 17,632 req/s. The first trial was the slowest, so the median should be read in the context of that spread.

## How the metrics were calculated

- **Requests per second** is the count of HTTP 200 responses divided by measured wall-clock seconds, including the drain period. Other outcomes count as errors.
- **Response time** runs from the start of request construction through the populated mock response in the in-process tests. The live runner measures the request through the final byte of the response body. Mean and percentiles use HTTP 200 samples only. The p50, p95 and p99 are nearest-rank percentiles.
- **Slowest 1% mean** averages the `ceil(successful request count / 100)` longest successful response times. **1% low** is `1,000 / slowest 1% mean in ms`, expressed as the equivalent requests per second of one serial request stream. Use the RPS column for aggregate throughput across concurrent workers.
- The tables report the median of each metric across the three trials and total the HTTP 200 counts. The JSON stores each trial's actual duration, status counts and a latency histogram that records a count for each observed whole microsecond.

The in-process numbers characterize these workloads on this machine. The backend catalog uses H2 and the compliance engine uses fixed KYC and account inputs, so a cross-service throughput ratio would mix different workloads and dependencies. Socket I/O, a deployed servlet or Go HTTP server, Nginx, PostgreSQL, RabbitMQ, and movement screening are outside these measurements. Workers wait for responses before issuing more requests, so the offered rate falls during a stall.

## Reproduce the in-process run

Run these commands from the parent directory containing both checkouts. The backend command needs Java 21 and uses the Maven wrapper. The compliance command needs Go 1.27 or newer. The benchmark cases are opt-in and skip during ordinary test runs.

```sh
(
  cd backend
  ./mvnw -Dtest=HttpBenchmarkTest -DargLine='-Xms256m -Xmx768m' \
    -Dnexwallet.benchmark.output=benchmarks/results/backend-in-process.json test
)
(
  cd compliance-engine
  NEXWALLET_BENCHMARK_OUTPUT="$PWD/benchmarks/results/compliance-in-process.json" \
    go test -count=1 -v ./internal/httpapi -run '^TestHTTPBenchmark$'
)
python3 backend/benchmarks/http_load.py summary \
  backend/benchmarks/results/backend-in-process.json \
  compliance-engine/benchmarks/results/compliance-in-process.json
```

The two output paths in this example replace the saved datasets. Use different filenames to keep a second run.

## Run against live HTTP

From the same parent directory, start the local development stack with `docker compose -f backend/docker-compose.yaml up -d --build api compliance-engine`. Wait for `/actuator/health/readiness` on the backend and `/health/readiness` on compliance to return HTTP 200. The commands below use the API's direct host port 8001 and the compliance engine's direct host port 8090. They use a client token from `/oauth/token` with the dev app's configured secret. Set `NEXWALLET_BENCH_USER_ID` to an existing synthetic user in the compliance projection. The credit-score preflight returns 404 until that user is projected.

```bash
export NEXWALLET_BENCH_TOKEN="$(
  curl -fsS -X POST http://127.0.0.1:8001/oauth/token \
    --user "nexwallet-app:${NEXWALLET_CLIENT_SECRET:?set the local dev client secret}" |
    python3 -c 'import json,sys; print(json.load(sys.stdin)["accessToken"])'
)"

bench() { python3 backend/benchmarks/http_load.py live "$@"; }

bench --service backend --origin http://127.0.0.1:8001 \
  --path /actuator/health/liveness --output /tmp/nexwallet-backend-liveness.json
bench --service backend --origin http://127.0.0.1:8001 \
  --path /investment/products --token-env NEXWALLET_BENCH_TOKEN \
  --output /tmp/nexwallet-backend-catalog.json
bench --service compliance-engine --origin http://127.0.0.1:8090 \
  --path /health/liveness --output /tmp/nexwallet-compliance-liveness.json
bench --service compliance-engine --origin http://127.0.0.1:8090 \
  --path "/kyc/credit-score/${NEXWALLET_BENCH_USER_ID:?set a projected synthetic user ID}" \
  --token-env NEXWALLET_BENCH_TOKEN --output /tmp/nexwallet-compliance-score.json
```

The live runner uses one persistent HTTP connection per worker in each trial, including the initial connection in the first request's latency. Its defaults match the measured worker counts and durations. Set `--duration`, `--warmup`, `--trials`, `--concurrency` and `--timeout` to change the test. It requires HTTP 200 in preflight and warm-up, then saves measured responses by status or transport error. A measured error produces a nonzero exit status after the data is written. At high throughput, the load generator can limit the measured rate. The Python environment needs no third-party packages. The driver and calculations were checked with a simulated HTTP connection in this session.

## Data and implementation

- [Backend trial data](../benchmarks/results/backend-in-process.json)
- [Compliance trial data](../../compliance-engine/benchmarks/results/compliance-in-process.json)
- [Backend benchmark harness](../src/test/java/dev/labs/nexwallet/benchmark/HttpBenchmarkTest.java)
- [Compliance benchmark harness](../../compliance-engine/internal/httpapi/benchmark_test.go)
- [HTTP load runner and summary tool](../benchmarks/http_load.py)

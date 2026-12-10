#!/usr/bin/env python3
"""Run an HTTP GET load test or summarize NexWallet benchmark datasets."""

import argparse
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor
import http.client
import json
import math
import os
from pathlib import Path
import statistics
from threading import Barrier, Event
from time import perf_counter_ns
from urllib.parse import urlsplit


def request(connection, path, headers):
    try:
        connection.request("GET", path, headers=headers)
        with connection.getresponse() as response:
            response.read()
            return str(response.status)
    except (OSError, http.client.HTTPException) as error:
        connection.close()
        return type(error).__name__


def measure(connect, path, headers, concurrency, trial, seconds):
    ready = Barrier(concurrency + 1)
    start = Event()
    deadline = 0

    def worker():
        statuses, histogram = Counter(), Counter()
        connection = connect()
        try:
            ready.wait()
            start.wait()
            while (began := perf_counter_ns()) < deadline:
                status = request(connection, path, headers)
                microseconds = (perf_counter_ns() - began) // 1000
                statuses[status] += 1
                if status == "200" and trial:
                    histogram[microseconds] += 1
            return statuses, histogram, perf_counter_ns()
        finally:
            connection.close()

    with ThreadPoolExecutor(max_workers=concurrency) as executor:
        workers = [executor.submit(worker) for _ in range(concurrency)]
        ready.wait()
        began = perf_counter_ns()
        deadline = began + int(seconds * 1e9)
        start.set()
        statuses, histogram = Counter(), Counter()
        finished = began
        for future in workers:
            worker_statuses, worker_histogram, worker_finished = future.result()
            statuses.update(worker_statuses)
            histogram.update(worker_histogram)
            finished = max(finished, worker_finished)
    return {
        "path": path,
        "concurrency": concurrency,
        "trial": trial,
        "seconds": (finished - began) / 1e9,
        "statusCounts": dict(statuses),
        "latencyUs": dict(sorted(histogram.items())),
    }


def run_live(args):
    origin = urlsplit(args.origin)
    if (
        origin.scheme not in ("http", "https")
        or not origin.hostname
        or origin.username is not None
        or origin.path not in ("", "/")
        or origin.query
        or origin.fragment
    ):
        raise SystemExit("--origin must be an HTTP(S) origin with no credentials or path")
    if not args.path.startswith("/") or args.path.startswith("//"):
        raise SystemExit("--path must start with a single slash")
    try:
        port = origin.port
    except ValueError as error:
        raise SystemExit(str(error)) from error

    connection_type = http.client.HTTPSConnection if origin.scheme == "https" else http.client.HTTPConnection

    def connect():
        return connection_type(origin.hostname, port, timeout=args.timeout)

    headers = {"Accept": "application/json"}
    if args.token_env:
        secret = os.environ.get(args.token_env)
        if not secret:
            raise SystemExit(f"{args.token_env} must contain a bearer token")
        headers["Authorization"] = f"Bearer {secret}"

    preflight = connect()
    try:
        status = request(preflight, args.path, headers)
    finally:
        preflight.close()
    if status != "200":
        raise SystemExit(f"Preflight GET {args.path} returned {status}, expected 200")

    runs = []
    for concurrency in args.concurrency:
        warmup = measure(connect, args.path, headers, concurrency, 0, args.warmup)
        if set(warmup["statusCounts"]) != {"200"}:
            raise SystemExit(f"Warm-up at concurrency {concurrency} failed: {warmup['statusCounts']}")
        for trial in range(1, args.trials + 1):
            runs.append(measure(connect, args.path, headers, concurrency, trial, args.duration))

    args.output.parent.mkdir(parents=True, exist_ok=True)
    data = {
        "service": args.service,
        "mode": "live-http",
        "origin": args.origin,
        "warmup_seconds": args.warmup,
        "measurement_seconds": args.duration,
        "client_timeout_seconds": args.timeout,
        "runs": runs,
    }
    args.output.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    summarize([data])
    return int(any(set(run["statusCounts"]) != {"200"} for run in runs))


def run_metrics(run):
    statuses = run["statusCounts"]
    succeeded = statuses.get("200", 0)
    attempted = sum(statuses.values())
    histogram = sorted((int(micros), count) for micros, count in run["latencyUs"].items())
    if sum(count for _, count in histogram) != succeeded or run["seconds"] <= 0:
        raise ValueError(f"Inconsistent request counts or elapsed time in {run['path']} trial {run['trial']}")

    metrics = {
        "successes": succeeded,
        "errors": attempted - succeeded,
        "rps": succeeded / run["seconds"],
        "mean": None,
        "p50": None,
        "p95": None,
        "p99": None,
        "slowest": None,
        "low": None,
    }
    if not succeeded:
        return metrics

    def percentile(percent):
        remaining = (succeeded * percent + 99) // 100
        for micros, count in histogram:
            remaining -= count
            if remaining <= 0:
                return micros / 1000

    tail_size = (succeeded + 99) // 100
    remaining = tail_size
    tail_sum = 0
    for micros, count in reversed(histogram):
        taken = min(remaining, count)
        tail_sum += micros * taken
        remaining -= taken
        if remaining == 0:
            break
    tail_mean_ms = tail_sum / tail_size / 1000
    return metrics | {
        "mean": sum(micros * count for micros, count in histogram) / succeeded / 1000,
        "p50": percentile(50),
        "p95": percentile(95),
        "p99": percentile(99),
        "slowest": tail_mean_ms,
        "low": 1000 / tail_mean_ms if tail_mean_ms else None,
    }


def summarize(datasets):
    print("| Service | Mode | Route | Concurrency | Trials | HTTP 200 | Errors | RPS | Mean (ms) | p50 (ms) | "
          "p95 (ms) | p99 (ms) | Slowest 1% mean (ms) | 1% low (req/s per stream) |")
    print("| --- | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |")
    for data in datasets:
        groups = defaultdict(list)
        for run in data["runs"]:
            groups[(run["path"], run["concurrency"])].append(run_metrics(run))
        for (path, concurrency), group in groups.items():
            values = []
            columns = (("rps", 1), ("mean", 3), ("p50", 3), ("p95", 3), ("p99", 3), ("slowest", 3), ("low", 1))
            for field, precision in columns:
                samples = [metrics[field] for metrics in group if metrics[field] is not None]
                values.append(f"{statistics.median(samples):,.{precision}f}" if samples else "—")
            successes = sum(run["successes"] for run in group)
            errors = sum(run["errors"] for run in group)
            label = f"| {data['service']} | {data['mode']} | `{path}` | {concurrency} | {len(group)}"
            print(f"{label} | {successes:,} | {errors:,} | {' | '.join(values)} |")


def positive_float(value):
    number = float(value)
    if not math.isfinite(number) or number <= 0:
        raise argparse.ArgumentTypeError("must be a finite positive number")
    return number


def positive_int(value):
    number = int(value)
    if number <= 0:
        raise argparse.ArgumentTypeError("must be a positive integer")
    return number


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    live = commands.add_parser("live", help="benchmark an HTTP GET endpoint")
    live.add_argument("--service", required=True)
    live.add_argument("--origin", required=True)
    live.add_argument("--path", required=True)
    live.add_argument("--output", type=Path, required=True)
    live.add_argument("--token-env", help="name of an environment variable containing a bearer token")
    live.add_argument("--warmup", type=positive_float, default=3.0)
    live.add_argument("--duration", type=positive_float, default=4.0)
    live.add_argument("--timeout", type=positive_float, default=5.0)
    live.add_argument("--trials", type=positive_int, default=3)
    live.add_argument("--concurrency", type=positive_int, nargs="+", default=[1, 8, 32])
    summary = commands.add_parser("summary", help="render JSON datasets as a Markdown table")
    summary.add_argument("datasets", type=Path, nargs="+")
    args = parser.parse_args()
    if args.command == "live":
        if len(set(args.concurrency)) != len(args.concurrency):
            parser.error("--concurrency values must be unique")
        return run_live(args)
    summarize([json.loads(path.read_text(encoding="utf-8")) for path in args.datasets])
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

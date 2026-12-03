"""Summarize the existing ServerPerformanceGameTest raw tick CSV without rebuilding."""

import argparse
import csv
import json
import math
import statistics
from collections import defaultdict
from pathlib import Path


def percentile(values, proportion):
    ordered = sorted(values)
    return ordered[math.ceil(proportion * len(ordered)) - 1]


def summarize(path):
    with path.open(newline="", encoding="utf-8") as stream:
        rows = list(csv.DictReader(stream))
    if not rows:
        raise ValueError(f"No samples in {path}")

    required = {"tick", "server_ns", "workload_ns", "observed"}
    missing = required.difference(rows[0])
    if missing:
        raise ValueError(f"Missing columns in {path}: {sorted(missing)}")

    groups = defaultdict(list)
    for row in rows:
        groups[row.get("workload", "repeated")].append(row)

    output = {"source": str(path), "workloads": {}}
    for name, samples in groups.items():
        ticks = [int(row["tick"]) for row in samples]
        if len(samples) != 360 or sorted(ticks) != list(range(360)):
            raise ValueError(f"{name} must have exactly the 360 measured ticks, found {len(samples)}")
        signatures = {row["observed"] for row in samples}
        if len(signatures) != 1:
            raise ValueError(f"The {name} workload produced inconsistent observed result signatures")
        server_ms = [int(row["server_ns"]) / 1_000_000 for row in samples]
        work_ms = [int(row["workload_ns"]) / 1_000_000 for row in samples]
        output["workloads"][name] = {
            "ticks": len(samples),
            "result_signature": next(iter(signatures)),
            "server_mspt": {
                "p50": statistics.median(server_ms),
                "p95": percentile(server_ms, 0.95),
                "p99": percentile(server_ms, 0.99),
            },
            "measured_scenario_ms": {
                "p50": statistics.median(work_ms),
                "p95": percentile(work_ms, 0.95),
                "p99": percentile(work_ms, 0.99),
            },
        }
    return output


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("measurements", type=Path, help="measurements.csv or its profile directory")
    parser.add_argument("--output", type=Path, help="optional JSON output path")
    args = parser.parse_args()
    path = args.measurements / "measurements.csv" if args.measurements.is_dir() else args.measurements
    result = summarize(path)
    payload = json.dumps(result, indent=2) + "\n"
    if args.output:
        args.output.write_text(payload, encoding="utf-8")
    print(payload, end="")


if __name__ == "__main__":
    main()

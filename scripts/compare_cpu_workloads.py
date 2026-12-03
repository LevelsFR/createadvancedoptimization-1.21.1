"""Compare categorized CPU workloads with the functionally validated CAO 1.7."""

import argparse
import csv
import json
import math
import shutil
import statistics
from pathlib import Path
from uuid import uuid4

from validate_servers import PUBLISHED_SHA256, ROOT, RUNS, digest, gradle, server


VALIDATED_SHA256 = "52ede196c811f2d8800166d231219f8f285bd205a2a478ff4561daf35150a3b9"
WORKLOADS = ("repeated", "mixed", "logistics")
LANES = ("belts", "spouts", "deployers", "basins", "crafters")
VARIANTS = (("create", "none"), ("release16", "1.6"), ("validated17", "1.7"), ("candidate17", "1.7"))


def describe(values):
    ordered = sorted(int(value) for value in values)
    if ordered[0] < 0:
        return None
    return {
        "p50": statistics.median(ordered),
        "p95": ordered[math.ceil(0.95 * len(ordered)) - 1],
        "mean": statistics.fmean(ordered),
    }


def read_samples(directory):
    with (directory / "measurements.csv").open(newline="") as stream:
        rows = list(csv.DictReader(stream))
    signatures = {}
    summary = {}
    if len(rows) != len(WORKLOADS) * 360:
        raise RuntimeError(f"Incomplete measurement: {directory}")
    for workload in WORKLOADS:
        group = [row for row in rows if row["workload"] == workload]
        if [int(row["tick"]) for row in group] != list(range(360)):
            raise RuntimeError(f"Incomplete phase {workload}: {directory}")
        signatures[workload] = [row["observed"] for row in group]
        summary[workload] = {
            column: describe(row[column] for row in group)
            for column in ("server_ns", "workload_ns", "workload_cpu_ns", "workload_bytes",
                           *(f"{lane}_{field}" for lane in LANES for field in ("ns", "cpu_ns", "bytes")))
        }
    return signatures, summary


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--validated", type=Path, default=RUNS / "validated-1.7.jar")
    parser.add_argument("--baseline", type=Path, default=RUNS / "published-1.6.jar")
    parser.add_argument("--eula", type=Path, required=True)
    parser.add_argument("--replicates", type=int, default=3)
    options = parser.parse_args()
    if not 1 <= options.replicates <= 10:
        parser.error("--replicates must be between 1 and 10")
    for path, expected in ((options.baseline, PUBLISHED_SHA256), (options.validated, VALIDATED_SHA256)):
        if not path.is_file() or digest(path) != expected:
            parser.error(f"{path} must have SHA-256 {expected}")
    if not options.eula.is_file() or "eula=true" not in options.eula.read_text(encoding="utf-8-sig").splitlines():
        parser.error("--eula must point to an existing accepted Minecraft eula.txt")

    prefix = "cpu-" + uuid4().hex[:10]
    output = RUNS / prefix
    output.mkdir(parents=True)
    print(f"Results: {output}", flush=True)
    gradle(output / "build.log", "build", "gameTestClasses")
    jars = {name: output / f"{name}.jar" for name in ("release16", "validated17", "candidate17")}
    shutil.copyfile(options.baseline, jars["release16"])
    shutil.copyfile(options.validated, jars["validated17"])
    shutil.copyfile(ROOT / "build/libs/createadvancedoptimization-1.7.jar", jars["candidate17"])
    if digest(jars["candidate17"]) == VALIDATED_SHA256:
        raise RuntimeError("The candidate is identical to the validated reference")
    session = {"sha256": {name: digest(path) for name, path in jars.items()}, "runs": [],
               "performance": {name: [] for name, _ in VARIANTS}}

    expected = None
    for repeat in range(options.replicates):
        offset = repeat % len(VARIANTS)
        for name, version in VARIANTS[offset:] + VARIANTS[:offset]:
            directory = server(session, f"{prefix}-r{repeat + 1}-{name}", "cao_performance", version,
                               False, jars, options.eula, workloads=True, artifact=name)
            signatures, metrics = read_samples(directory)
            if expected is None:
                expected = signatures
            elif signatures != expected:
                raise RuntimeError(f"Workload outputs differ in {directory}")
            session["performance"][name].append(metrics)
            (output / "summary.json").write_text(json.dumps(session, indent=2) + "\n", encoding="utf-8")
    session["matching_workload_signatures"] = True
    (output / "summary.json").write_text(json.dumps(session, indent=2) + "\n", encoding="utf-8")
    for workload in WORKLOADS:
        for name, forks in session["performance"].items():
            wall = statistics.median(fork[workload]["workload_ns"]["p50"] for fork in forks) / 1e6
            craft = statistics.median(fork[workload]["crafters_ns"]["p50"] for fork in forks) / 1e6
            print(f"{workload:10} {name:12} wall p50 {wall:.3f} ms  crafter p50 {craft:.3f} ms")


if __name__ == "__main__":
    main()

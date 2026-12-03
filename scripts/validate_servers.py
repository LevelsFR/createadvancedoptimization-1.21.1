"""Compare the published 1.6, the packaged 1.7 and Create alone on NeoForge."""

import argparse
import csv
import hashlib
import json
import math
import os
import shutil
import statistics
import subprocess
from pathlib import Path
from uuid import uuid4


ROOT = Path(__file__).resolve().parents[1]
RUNS = ROOT / "build" / "validation"
PUBLISHED_SHA256 = "62ec69f6844f7cf025f8f4295bc4351a232a1a02d381f5e926f2d8c0b95a4571"
SCENARIOS = (
    ("create", "none", False),
    ("v16-idle", "1.6", False),
    ("v17-idle", "1.7", False),
    ("v16-active", "1.6", True),
    ("v17-active", "1.7", True),
)


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def gradle(log, *args):
    wrapper = [str(ROOT / "gradlew.bat")] if os.name == "nt" else ["sh", str(ROOT / "gradlew")]
    with log.open("wb") as output:
        run = subprocess.run(
            [*wrapper, "--offline", "--console=plain", *args],
            cwd=ROOT, stdout=output, stderr=subprocess.STDOUT,
        )
    if run.returncode:
        raise RuntimeError(f"Gradle failed ({run.returncode}); see {log}")


def server(session, run, suite, version, profiler, jars, eula=None, profiler_control=False, *, workloads=False, artifact=None, jfr=False):
    directory = RUNS / run
    directory.mkdir()
    (directory / "server.properties").write_text(
        "level-name=world\nlevel-type=minecraft:flat\nlevel-seed=1746390432\n"
        'generator-settings={"biome":"minecraft:plains","layers":[{"block":"minecraft:bedrock","height":1},'
        '{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"structure_overrides":[]}\n'
        "server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\n"
        "view-distance=3\nsimulation-distance=3\nenable-query=false\nenable-rcon=false\n",
        encoding="ascii",
    )
    if eula:
        shutil.copyfile(eula, directory / "eula.txt")
    if version != "none":
        mods = directory / "mods"
        mods.mkdir()
        artifact = artifact or ("1.7-control" if profiler_control else version)
        shutil.copyfile(jars[artifact], mods / f"cao-{artifact}.jar")
    log = directory / "gradle.log"
    print(f"{suite}: {run}", flush=True)
    task = "runValidationDedicatedServer" if eula else "runValidationServer"
    gradle(log, task, f"-PcaoValidationRun={run}", f"-PcaoValidationSuite={suite}",
           f"-PcaoValidationVersion={version}", f"-PcaoValidationProfile={str(profiler).lower()}",
           f"-PcaoValidationWorkloads={str(workloads).lower()}", f"-PcaoValidationJfr={str(jfr).lower()}")
    session["runs"].append({"directory": run, "suite": suite, "version": version, "profiler": profiler,
                            "server": "dedicated" if eula else "gametest", "profiler_control": profiler_control})
    return directory


def summarize(directory):
    with (directory / "measurements.csv").open(newline="") as stream:
        rows = list(csv.DictReader(stream))
    assert len(rows) == 360 and [int(row["tick"]) for row in rows] == list(range(360)), directory
    observations = {int(row["observed"]) for row in rows}
    assert len(observations) == 1 and next(iter(observations)) > 0, (directory, observations)
    summary = {}
    for column in ("server_ns", "workload_ns", "server_bytes", "workload_bytes"):
        values = sorted(int(row[column]) for row in rows)
        if values[0] < 0:
            summary[column] = None
        else:
            summary[column] = {
                "p50": statistics.median(values),
                "p95": values[math.ceil(0.95 * len(values)) - 1],
                "mean": statistics.fmean(values),
            }
    return next(iter(observations)), summary


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--baseline", type=Path, default=ROOT / "build/libs/createadvancedoptimization-1.6.jar")
    parser.add_argument("--replicates", type=int, default=3)
    parser.add_argument("--suite", choices=("all", "parity", "performance", "profiler-control"), default="all")
    parser.add_argument("--eula", type=Path, help="copy an existing accepted eula.txt into isolated performance servers")
    options = parser.parse_args()
    if not 1 <= options.replicates <= 10:
        parser.error("--replicates must be between 1 and 10")
    baseline = options.baseline.resolve()
    if not baseline.is_file() or digest(baseline) != PUBLISHED_SHA256:
        parser.error(f"the published Modrinth 1.6 JAR with SHA-256 {PUBLISHED_SHA256} is required")
    if options.eula and (not options.eula.is_file() or
                         "eula=true" not in options.eula.read_text(encoding="utf-8-sig").splitlines()):
        parser.error("--eula must point to an existing accepted Minecraft eula.txt")

    prefix = "validation-" + uuid4().hex[:10]
    output = RUNS / prefix
    output.mkdir(parents=True)
    print(f"Results: {output}", flush=True)
    build_tasks = ["build", "gameTestClasses"]
    if options.suite != "parity":
        build_tasks.append("profilerControlJar")
    gradle(output / "build.log", *build_tasks)
    jars = {"1.6": output / "input-1.6.jar", "1.7": output / "input-1.7.jar"}
    shutil.copyfile(baseline, jars["1.6"])
    shutil.copyfile(ROOT / "build/libs/createadvancedoptimization-1.7.jar", jars["1.7"])
    if options.suite != "parity":
        jars["1.7-control"] = output / "input-1.7-control.jar"
        shutil.copyfile(RUNS / "profiler-control/1.7-no-profiler-hooks.jar", jars["1.7-control"])
    session = {"sha256": {version: digest(jar) for version, jar in jars.items()}, "runs": []}
    if options.suite in ("all", "parity"):
        for name, version, profile in SCENARIOS[:3]:
            server(session, f"{prefix}-parity-{name}", "cao_parity", version, profile, jars)
        server(session, f"{prefix}-maintenance", "cao_gametest", "1.7", False, jars)

    if options.suite != "parity":
        control = ("v17-no-hooks", "1.7", False)
        scenarios = (control,) if options.suite == "profiler-control" else SCENARIOS + (control,)
        summary = {name: [] for name, *_ in scenarios}
        work = set()
        for repeat in range(options.replicates):
            offset = repeat % len(scenarios)
            for name, version, profile in scenarios[offset:] + scenarios[:offset]:
                directory = server(session, f"{prefix}-r{repeat + 1}-{name}", "cao_performance", version, profile, jars,
                                   options.eula, profiler_control=name == "v17-no-hooks")
                observed, metrics = summarize(directory)
                work.add(observed)
                summary[name].append(metrics)
        if len(work) != 1:
            raise RuntimeError(f"Workload observations differ between variants: {work}")
        session["observed"] = work.pop()
        session["performance"] = summary
        for name, forks in summary.items():
            p50 = statistics.median(fork["server_ns"]["p50"] for fork in forks) / 1e6
            p95 = statistics.median(fork["server_ns"]["p95"] for fork in forks) / 1e6
            print(f"{name:12} {len(forks)} forks  tick p50 {p50:.3f} ms  p95 {p95:.3f} ms")

    (output / "summary.json").write_text(json.dumps(session, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()

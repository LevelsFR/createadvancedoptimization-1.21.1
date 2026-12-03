"""Stage isolated IntelliJ QA profiles from the already validated JARs."""

import argparse
import hashlib
import json
import re
import shutil
import urllib.request
import zipfile
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
RUNS = ROOT / "build" / "validation"
QA_ROOT = ROOT / "build" / "qa-final-1.7"
SPARK_VERSION = "1.10.124-neoforge"
SPARK_URL = "https://cdn.modrinth.com/data/l6YH9Als/versions/v5qtqRQi/spark-1.10.124-neoforge.jar"
SPARK_SHA256 = "647e8a81afbe414dba1df4ba15fd06c5d32d4cb544e68828405e8e074c2e16db"
ARTIFACTS = {
    "1.6": (RUNS / "published-1.6.jar", "62ec69f6844f7cf025f8f4295bc4351a232a1a02d381f5e926f2d8c0b95a4571"),
    "1.7": (RUNS / "validation-e2689014d4" / "input-1.7.jar", "b06523ae3f565776e95ad60dd33d513bcad34200158ed72d8a214c0b33ee9031"),
}
PROFILES = {
    "qa17-native": None,
    "qa17-v16": "1.6",
    "qa17-v17": "1.7",
    "qa17-native-client": None,
    "qa17-v16-client": "1.6",
    "qa17-v17-client": "1.7",
    "qa17-b-native": None,
    "qa17-b-v16-off": "1.6",
    "qa17-b-v16-on": "1.6",
    "qa17-b-v17-off": "1.7",
    "qa17-b-v17-on": "1.7",
}
SERVER_PROFILES = {
    "qa17-native", "qa17-v16", "qa17-v17",
    "qa17-b-native", "qa17-b-v16-off", "qa17-b-v16-on",
    "qa17-b-v17-off", "qa17-b-v17-on",
}
SERVER_PROPERTIES = """# Local-only CAO 1.7 QA profile; identical across profiles.
level-name=world
level-type=minecraft:flat
level-seed=1746390432
generator-settings={"biome":"minecraft:plains","layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"structure_overrides":[]}
server-ip=127.0.0.1
server-port=25565
online-mode=false
max-players=2
gamemode=creative
force-gamemode=true
difficulty=peaceful
spawn-protection=0
view-distance=10
simulation-distance=10
enable-query=false
enable-rcon=false
enable-command-block=false
allow-flight=true
"""


def sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def ensure_copy(source, destination, expected_hash):
    if not source.is_file() or sha256(source) != expected_hash:
        raise RuntimeError(f"Missing or unexpected validated artifact: {source}")
    if destination.exists():
        if not destination.is_file() or sha256(destination) != expected_hash:
            raise RuntimeError(f"Refusing to overwrite an existing different file: {destination}")
        return
    destination.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source, destination)


def acquire_spark(path):
    if path.exists() and sha256(path) == SPARK_SHA256:
        return
    if path.exists():
        raise RuntimeError(f"Spark file exists with an unexpected hash; preserved it: {path}")
    path.parent.mkdir(parents=True, exist_ok=True)
    request = urllib.request.Request(SPARK_URL, headers={"User-Agent": "CAO-QA-profile-preparation/1.0"})
    try:
        with urllib.request.urlopen(request, timeout=60) as response, path.open("wb") as output:
            shutil.copyfileobj(response, output)
    except OSError as error:
        raise RuntimeError(
            f"Could not download Spark. Place the verified 1.10.124 JAR at {path} and rerun."
        ) from error
    if sha256(path) != SPARK_SHA256:
        path.unlink()
        raise RuntimeError("Downloaded Spark JAR failed its pinned SHA-256 check")


def has_cao_mod(jar):
    try:
        with zipfile.ZipFile(jar) as archive:
            for name in ("META-INF/neoforge.mods.toml", "META-INF/mods.toml"):
                try:
                    metadata = archive.read(name).decode("utf-8", errors="replace")
                except KeyError:
                    continue
                if re.search(r"(?m)^\s*modId\s*=\s*[\"']createadvancedoptimization[\"']", metadata):
                    return True
    except (OSError, zipfile.BadZipFile):
        return False
    return False


def write_once(path, content):
    if path.exists():
        if path.read_text(encoding="utf-8") != content:
            raise RuntimeError(f"Refusing to overwrite changed profile configuration: {path}")
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="ascii", newline="\n")


def parse_properties(content):
    values = {}
    for line in content.splitlines():
        line = line.strip()
        if not line or line.startswith(("#", "!")):
            continue
        key, separator, value = line.partition("=")
        if separator:
            values[key.strip().replace("\\:", ":")] = value.strip().replace("\\:", ":")
    return values


def ensure_server_properties(path):
    if not path.exists():
        write_once(path, SERVER_PROPERTIES)
        return

    actual = parse_properties(path.read_text(encoding="utf-8"))
    expected = parse_properties(SERVER_PROPERTIES)
    mismatches = {
        key: (actual.get(key), value)
        for key, value in expected.items()
        if actual.get(key) != value
    }
    if mismatches:
        raise RuntimeError(f"Refusing to overwrite changed profile configuration {path}: {mismatches}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--eula", required=True, type=Path, help="existing user-accepted eula.txt (eula=true)")
    args = parser.parse_args()
    eula = args.eula.expanduser().resolve()
    if not eula.is_file() or "eula=true" not in eula.read_text(encoding="utf-8-sig").splitlines():
        parser.error("--eula must name an existing accepted eula.txt; this script never accepts the EULA")

    for label, (path, expected_hash) in ARTIFACTS.items():
        if not path.is_file() or sha256(path) != expected_hash:
            raise RuntimeError(f"The validated CAO {label} artifact is missing or has changed: {path}")

    spark = QA_ROOT / "artifacts" / "spark-1.10.124-neoforge.jar"
    acquire_spark(spark)
    spark_hash = sha256(spark)

    for run_id, cao_version in PROFILES.items():
        directory = RUNS / run_id
        directory.mkdir(parents=True, exist_ok=True)
        if run_id in SERVER_PROFILES:
            ensure_server_properties(directory / "server.properties")
            ensure_copy(eula, directory / "eula.txt", sha256(eula))
        mods = directory / "mods"
        mods.mkdir(exist_ok=True)
        ensure_copy(spark, mods / spark.name, SPARK_SHA256)

        expected_cao = None
        if cao_version is not None:
            source, expected_cao = ARTIFACTS[cao_version]
            target = mods / f"cao-{cao_version}.jar"
            ensure_copy(source, target, expected_cao)

        loaded_cao = [path for path in mods.glob("*.jar") if has_cao_mod(path)]
        if len(loaded_cao) != (0 if cao_version is None else 1):
            raise RuntimeError(f"Expected exactly the selected CAO version in {mods}, found {loaded_cao}")
        if expected_cao is not None and sha256(loaded_cao[0]) != expected_cao:
            raise RuntimeError(f"Wrong CAO artifact staged in {mods}")

    manifest = {
        "minecraft": "1.21.1",
        "neoforge": "21.1.233",
        "create": "6.0.10",
        "java": "21 (Gradle JVM / project toolchain)",
        "spark": {"version": SPARK_VERSION, "sha256": spark_hash, "url": SPARK_URL},
        "cao": {
            "1.6": {"source": str(ARTIFACTS["1.6"][0].relative_to(ROOT)), "sha256": ARTIFACTS["1.6"][1]},
            "1.7": {"source": str(ARTIFACTS["1.7"][0].relative_to(ROOT)), "sha256": ARTIFACTS["1.7"][1]},
        },
        "common_fixture_mod": "cao_gametest sourceSet, loaded identically in all profiles",
        "profiles": {run_id: (f"CAO {cao}" if cao else "Create without CAO") for run_id, cao in PROFILES.items()},
        "world": "created from a fresh flat seed in qa17-native, then cloned by clone_qa_world.py",
        "network": "127.0.0.1:25565; start only one profile at a time",
    }
    manifest_path = QA_ROOT / "install-manifest.json"
    payload = json.dumps(manifest, indent=2, ensure_ascii=False) + "\n"
    if manifest_path.exists() and manifest_path.read_text(encoding="utf-8") != payload:
        raise RuntimeError(f"Refusing to overwrite a changed manifest: {manifest_path}")
    manifest_path.parent.mkdir(parents=True, exist_ok=True)
    if not manifest_path.exists():
        manifest_path.write_text(payload, encoding="utf-8")
    print(f"Staged {len(PROFILES)} isolated QA profiles under {RUNS}")
    print(f"Spark SHA-256: {spark_hash}")
    print("Start QA Native once, stop it after the world is generated, then run scripts/clone_qa_world.py.")


if __name__ == "__main__":
    main()

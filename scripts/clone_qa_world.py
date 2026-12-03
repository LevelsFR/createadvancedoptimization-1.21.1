"""Create protected copies of the freshly generated QA Native reference world."""

import hashlib
import json
import shutil
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
RUNS = ROOT / "build" / "validation"
QA_ROOT = ROOT / "build" / "qa-final-1.7"
SOURCE = RUNS / "qa17-native" / "world"
DESTINATIONS = (
    QA_ROOT / "reference" / "world",
    RUNS / "qa17-v16" / "world",
    RUNS / "qa17-v17" / "world",
    RUNS / "qa17-b-native" / "world",
    RUNS / "qa17-b-v16-off" / "world",
    RUNS / "qa17-b-v16-on" / "world",
    RUNS / "qa17-b-v17-off" / "world",
    RUNS / "qa17-b-v17-on" / "world",
)


def tree_hash(directory):
    digest = hashlib.sha256()
    for path in sorted(p for p in directory.rglob("*") if p.is_file() and p.name != "session.lock"):
        digest.update(path.relative_to(directory).as_posix().encode("utf-8"))
        with path.open("rb") as stream:
            for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                digest.update(chunk)
    return digest.hexdigest()


def ignore_game_session(_directory, names):
    ignored = {"session.lock", "playerdata", "stats", "advancements"}
    return [name for name in names if name in ignored]


def main():
    if not (SOURCE / "level.dat").is_file():
        raise SystemExit(f"Start and cleanly stop QA Native first; no generated world at {SOURCE}")
    if not (QA_ROOT / "install-manifest.json").is_file():
        raise SystemExit("Run scripts/setup_qa_profiles.py first")
    existing = [path for path in DESTINATIONS if path.exists()]
    if existing:
        raise SystemExit("Refusing to overwrite existing worlds: " + ", ".join(map(str, existing)))

    source_hash = tree_hash(SOURCE)
    records = []
    for destination in DESTINATIONS:
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(SOURCE, destination, ignore=ignore_game_session)
        copied_hash = tree_hash(destination)
        if copied_hash != source_hash:
            raise RuntimeError(f"World copy differs from its source: {destination}")
        records.append({"path": str(destination.relative_to(ROOT)), "sha256": copied_hash})

    manifest = {
        "source": str(SOURCE.relative_to(ROOT)),
        "source_sha256": source_hash,
        "excluded_from_copies": ["session.lock", "playerdata/", "stats/", "advancements/"],
        "copies": records,
    }
    output = QA_ROOT / "world-manifest.json"
    output.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(f"Reference world SHA-256: {source_hash}")
    print(f"Created {len(records)} independent, identical world copies")


if __name__ == "__main__":
    main()

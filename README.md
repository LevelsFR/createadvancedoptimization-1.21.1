# Create: Advanced Optimization

Create: Advanced Optimization is a NeoForge server-side optimization and diagnostics mod for Create on Minecraft 1.21.1.

It targets Create `6.0.10` specifically and focuses on reducing Create-related TPS drops and lag spikes caused by large factories, processing chains, logistics, packages, trains, and contraptions while preserving normal gameplay behavior.

## Target

- Minecraft: `1.21.1`
- Loader: `NeoForge`
- Java: `21`
- Create: `6.0.10`
- Mod ID: `createadvancedoptimization`

## Server-side focus

This mod is intentionally server-oriented.

It does not optimize:

- shaders
- rendering
- client FPS
- Embeddium
- Sodium
- Iris
- other purely graphical client features

## Features in v1.7

- strict Create `6.0.10` compatibility guard
- server config with per-feature toggles
- lightweight profiler with `/createadvancedoptimization` and `/cao` commands
- unified `/cao diagnose` summary combining profiler, PackageEntity, and belt signals
- Create diagnostics reports written to `logs/createadvancedoptimization/reports/` as dedicated per-export folders containing `.txt`, `.html`, and machine-readable `.json` reports
- `/cao report compare` for comparing the latest exports from two distinct sessions
- `PackageEntity` monitoring with per-dimension tracking and chunk hotspots on demand
- conservative Diving Boots optimization that avoids empty persistent-data allocation for non-wearers and preserves stale-marker cleanup
- bounded per-spout cache for standard filling recipe candidates with live checks for sequenced recipes, fluids and capabilities
- dedicated profiler sections for Basin recipe matching, Mechanical Crafters, train movement, and contraption collisions
- dimension-based candidate filtering for standard shaped recipes in Mechanical Crafters
- belt funnel and deployer micro-optimizations for redundant stack-copy hot paths seen in Spark profiles
- per-segment belt tick fast path that reuses Minecraft's block-entity state instead of repeating a level lookup
- empty belt passenger fast path that avoids a temporary removal-list allocation on moving controllers with no entity passengers
- separate profiler categories for non-controller segments, controller ticks, empty inventories, and active transported-item inventories
- on-demand `/cao belts scan [limit]` diagnostics for loaded belt segments and busiest controllers
- cache and optimization effectiveness counters in `/cao status` and `/cao stats`
- PackageEntity age, stationary-candidate, and top-chunk diagnostics for logistics-heavy servers
- one-pass package and chunk snapshots on report export

## v1.7 synthetic benchmark snapshot

The final dedicated-server campaign reported median tick times of 2.305 ms on Create alone and 1.058 ms with CAO 1.7 for the repetitive workload; 6.049 ms and 3.254 ms for mixed; and 1.063 ms and 0.505 ms for logistics. The CAO profiler was disabled for these comparisons. These are controlled synthetic workloads, not production TPS, factory throughput or client FPS measurements. The repetitive and mixed workloads remain slower than CAO 1.6 because 1.7 restores native recipe behavior that older result caches could change. See the [complete QA results](docs/qa-execution-2026-12-03.md) for all percentiles, profiler overhead, test coverage and limitations.

## What the mod does not do

- no global "every other tick" throttling
- no forced slowdown of belts, funnels, fluids, machines, trains, or contraptions
- no artificial changes to belt cadence, transported-item speed, machine timing, or logistics throughput
- no async access to live world data
- no redistribution or patching of the Create jar itself
- no client-only config

## Installation

1. Install NeoForge for Minecraft `1.21.1`.
2. Install Create `6.0.10`.
3. Place the generated `createadvancedoptimization` jar on the server with Create.
4. Configure server settings through the generated server config if needed.

## Compatibility

- Designed for large NeoForge modpacks.
- Does not require Cobblemon, Pehkui, KubeJS, ModernFix, FastSuite, Create Lazy Tick, Create Ergonomic, or other Create addons.
- The mod only targets Create APIs and methods directly and does not intentionally manipulate third-party mod classes.

## License

The source code in this repository is licensed under the Mozilla Public License 2.0 (MPL-2.0). You may use, modify, and redistribute the covered source code under its terms. Read `LICENSE` for the full text and distribution requirements.

The project name, logo, icons, artwork, and other branding are not licensed under the MPL-2.0. They remain Copyright © 2026 LevelsFR, All Rights Reserved, unless a file states otherwise. See `NOTICE` for attribution details.

## Documentation

- `docs/configuration.md`
- `docs/commands.md`
- `docs/validation-1.7.md`
- `docs/cpu-1.7.md`
- `docs/qa-final-1.7.md`
- `docs/qa-execution-2026-12-03.md`
- `CHANGELOG.md`

## Project guide and verified downloads

[Complete project guide](docs/PROJECT_GUIDE.md) — features, dependency metadata, commands, configuration, source map and build instructions.

- [Source repository](https://github.com/LevelsFR/createadvancedoptimization-1.21.1/tree/master) (public).
- [CurseForge](https://www.curseforge.com/minecraft/mc-mods/create-advanced-optimization) — published project verified under LevelsFR.
- [Modrinth](https://modrinth.com/mod/create-advanced-optimization) — approved project in the LevelsFR profile.

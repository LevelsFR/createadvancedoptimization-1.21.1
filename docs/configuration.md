# Configuration

Create: Advanced Optimization uses a server config only.

## General

`[general]`

- `enabled = true`
  Master switch for the mod's server logic.
- `debugLogging = false`
  Enables additional debug logging around diagnostics and cache behavior.

## Diagnostics

`[diagnostics]`

- `enabled = true`
  Enables live profiling and package/belt diagnostics. Status and stats stay available.
- `lagSpikeThresholdMs = 50`
  MSPT threshold used to count lag spikes, captured at the start of each profile.
- `profileDefaultDurationSeconds = 30`
  Default profiling window for admin workflows.
- `packageEntityWarningThreshold = 200`
  Logs a warning when active Create `PackageEntity` counts exceed this value.

## Optimizations

`[optimizations.divingBoots]`

- `enabled = true`
  Avoids allocating persistent data when a living entity without Diving Boots has none. Existing marker writes and stale-marker removal follow Create.

`[optimizations.spoutRecipeCache]`

- `enabled = true`
  Enables the bounded per-spout cache for matching standard filling recipes by item. Sequenced assembly, fluid predicates, and capability-based filling are evaluated live. A custom filling recipe or custom item ingredient uses the native lookup.
- `maxEntriesPerSpout = 4`
  Maximum cached lookup states stored per spout.

`[optimizations.belts]`

- `tickFastPaths = true`
  Reuses the block entity state for an active real server belt. Skips empty passenger cleanup and empty item traversal after Create has handled its pending transfers and direction changes.

`[optimizations.beltFunnels]`

- `fastRejectOversizedExactInsertions = true`
  Avoids redundant stack copies when a blocking belt funnel already knows the carried stack is too small for its exact extraction amount.

`[optimizations.deployers]`

- `fastRejectFullHandInsertions = true`
  Avoids redundant copy/split work at exactly zero remaining capacity. Overfilled stacks follow the native insertion path.

## Inactive keys retained for compatibility

| Key | Effect in 1.7 |
| --- | --- |
| `optimizations.processingRecipeMemoization.enabled` | Ignored at either value. Basin and Mechanical Crafter recipe checks always run through Create. |
| `optimizations.experimentalPackages.enabled` | Ignored for gameplay at either value. Package monitoring is controlled by `diagnostics.enabled`. |

Existing configuration files can keep both keys. Changing them has no effect on machine or package behavior in 1.7.

## Notes

- The Spout cache rebuilds its recipe context on datapack reload and uses the new context on the next access.
- No client config is generated.

# Warehouse Summary

[简体中文](README_zh.md) | **English**

A **pure client-side** Minecraft Fabric mod powered by **MaLiLib** that tracks and summarizes item stock across storage containers in your warehouse regions — no server-side installation required.

Designed with the native **Masa-suite (Tweakeroo / Litematica)** UI and interaction style, seamlessly integrated into the **top-right MaLiLib config switcher**.

---

## Features

- **Pure Client-Side (No Server Mod Required)**
  - Works on Vanilla, Fabric, Paper/Spigot, and singleplayer worlds.
  - Data is stored locally and isolated per server/world and dimension with atomic file writes.
- **Native MaLiLib / Masa-Suite UX**
  - Standard tabbed config screen (`All`, `Generic`, `Toggles`, `Visuals`, `Colors`, `Hotkeys`, `Summary List`).
  - Registered to `Registry.CONFIG_SCREEN` and ModMenu (with built-in mod icon) — appears directly in the **top-right mod switcher dropdown** of Tweakeroo, Litematica, MiniHUD, etc.
- **Litematica-Style 3D Selection & Dimension-Separated Warehouse List**
  - Hold the configurable tool item (default: **Feather** `minecraft:feather`, avoiding conflicts with Litematica's stick): Left-click for Corner 1, Right-click for Corner 2.
  - Hold **`Left Alt` + Mouse Scroll** to nudge the last clicked corner (highlighted in cyan) along your camera's look direction.
  - Dedicated **Warehouse List** screen with a dimension dropdown selector: defaults to **`Auto`** mode (follows your current dimension) and lets you switch to other dimensions to preview stock, search, export, or manage warehouses across dimensions.
- **Blacklist / Exclusion Sub-Regions**
  - Add multiple named exclusion zones inside any warehouse (rendered as red 3D boxes).
  - Containers inside blacklisted regions are never auto-probed, never recorded on manual open, never highlighted as unscanned, and automatically pruned from cached stock.
- **Chat & Clipboard Warehouse Sharing**
  - Share any warehouse selection and its blacklist regions via a compact `[WS:1|...]` share code from the **Warehouse List** screen: Left-click **prefills the chat box** without auto-sending (easy to prepend `/msg <player>`); `Shift + Click` or codes over 256 characters automatically copy to the clipboard, paired with clipboard/paste **Import**.
  - Incoming chat messages containing a share code display an interactive **`[Import]`** prompt with hover details; clicking opens a client-side confirmation dialog that automatically routes the warehouse to its target dimension and offers **Overwrite Existing** or **Save as New** on name conflicts.
- **Smart Container Tracking, Animation Suppression & Singleplayer Enhanced Probe**
  - **Passive Recording**: Automatically snapshots container contents when opened normally, with **Double Chest normalization** (split into two 27-slot block snapshots so opening from either side never double-counts) and recursive **Shulker Box / Bundle** counting.
  - **Optional Auto-Probe Toggle** *(off by default)*:
    - *Multiplayer*: Serially and silently probes openable warehouse containers within vanilla reach (`<= 4.5` blocks) without GUI flicker, pausing while sneaking, using items, or inside any screen. Includes a **Visuals** option to **suppress container opening animations and mute open/close sounds** for scanned containers.
    - *Singleplayer (**Enhanced Probe**)*: Periodically reads all loaded openable containers across the active warehouse region directly at a configurable interval in seconds — no walking required (safely skips ungenerated natural loot containers).
  - **Three-Layer Unopenable Filtering**:
    1. Strictly targets GUI-backed `BaseContainerBlockEntity` blocks (automatically ignores Beehives, Chiseled Bookshelves, Shelves, Decorated Pots, Jukeboxes, Lecterns, Campfires, Ender Chests) plus customizable ignored block IDs.
    2. Vanilla physical openability checks (blocked chest tops & shulker box lid clearance).
    3. Session timeout breaker for plugin/claim-locked containers.
- **Interactive Warehouse Summary Screen**
  - Always-visible search bar supporting **space-separated AND** keywords (`oak stairs`), **`|` OR** clauses (`diamond|emerald`), `Ctrl+F` focus, and right-click clear.
  - Clickable sortable columns: Item, Warehouse Stock (with **Shulker Box / Stack / Item** conversion), Container Count, and Player Inventory.
  - **Locate** button per item to highlight all containers holding that item in the world (with optional through-blocks rendering).
  - Export summary tables to **TXT** or **CSV** (`Shift + Click`).

---

## Requirements

- **Minecraft**: Java Edition (see Releases or the corresponding branch for supported game versions)
- **Mod Loader**: Fabric Loader
- **Required Dependency**: [MaLiLib](https://github.com/sakura-ryoko/malilib) (matching your Minecraft version)
- **Optional**: ModMenu (adds a config entry in the mod list)
- **Java**: Matches the Java runtime required by your target Minecraft version

> **Current Branch Note**: This branch currently targets Minecraft `26.3` (JDK `25`). Refer to [`gradle.properties`](gradle.properties) and [`fabric.mod.json`](src/main/resources/fabric.mod.json) for exact dependency version ranges; support for additional Minecraft versions may be provided via separate branches or Releases.

---

## Quick Start

| Action | Default Key / Control |
| :--- | :--- |
| Open Warehouse Summary List | `H` |
| Open Mod Config Screen | `H + C` (or via MaLiLib top-right dropdown) |
| Set Corner 1 / Corner 2 | Hold **Feather** (`minecraft:feather`) + Left-Click / Right-Click *(sneak when right-clicking a container)* |
| Nudge Last Clicked Corner | Hold **Feather** + Hold `Left Alt` + Mouse Scroll |
| Manage Blacklist Regions | Click **Blacklists** in the Summary screen (or bind `openGuiBlacklistRegions`) |
| Switch Dimension / Share & Import | Click the top-left **Warehouse** button in the Summary screen to open the Warehouse List |

1. Press `H` and click **New** to create a named warehouse (or simply Left/Right-click two opposite corners with a Feather).
2. Open containers normally, or toggle **Auto Probe** on (walks aisles silently in multiplayer, or scans the full loaded warehouse periodically via **Enhanced Probe** in singleplayer).
3. Press `H` anytime to search item totals, inspect Shulker Box / Stack breakdowns, click **Locate** to highlight target containers, or open the **Warehouse List** to browse other dimensions and share/import warehouse regions.

---

## Local Data Paths

- Mod config: `config/warehouse_summary.json`
- Per-server / per-dimension warehouse & container cache:
  `config/warehouse_summary/data/<server_or_world>/<dimension>.json`
- Exported TXT/CSV reports: `config/warehouse_summary/exports/`

---

## Building from Source

```powershell
# Windows PowerShell (use the JDK version matching your target branch)
.\gradlew.bat build --no-daemon --console=plain
```

> If you are behind a local TLS proxy or TUN virtual network adapter on Windows, prepend:
> `$env:GRADLE_OPTS="-Djava.net.preferIPv4Stack=true"`

Built JARs are placed in `build/libs/`.

---

## License

Licensed under [**LGPL-3.0-only**](LICENSE).

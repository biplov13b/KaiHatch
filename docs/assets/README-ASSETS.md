# KaiHatch — GitHub README Visual Media Pack

This directory contains the complete, self-contained visual media pack for the **KaiHatch** GitHub `README.md`. The moving pictures on the main page are in [`docs/media`](../media): the app's own screens with sample files, and one drawn explainer. All static SVG diagrams render natively on GitHub without external fonts, scripts, or remote dependencies.

## Asset Inventory & Actual File Sizes

| Asset Filename | Dimensions | Format & Specification | Actual File Size | Recommended Placement |
| :--- | :--- | :--- | :--- | :--- |
| `kaihatch-banner.png` | `2560 × 800` | PNG banner (name, formats and two app screens with sample files) | **594 KB** (608,035 bytes) | Top of the main page |
| `extraction-modes.svg` | `1000 × 500` | Static SVG (Comparison cards + data loss warning) | **7.3 KB** (7,511 bytes) | Inside the *Extraction Modes & Safety* section |
| `storage-comparison.svg` | `1000 × 420` | Static SVG (Conceptual disk usage bars) | **6.5 KB** (6,607 bytes) | Inside the *Why Progressive Extraction Matters* section |
| `features/progressive-extraction.svg` | `64 × 64` | Static SVG Icon | **1003 B** (1,003 bytes) | README Feature Grid |
| `features/integrity-check.svg` | `64 × 64` | Static SVG Icon | **384 B** (384 bytes) | README Feature Grid |
| `features/local-storage.svg` | `64 × 64` | Static SVG Icon | **548 B** (548 bytes) | README Feature Grid |
| `features/appearance.svg` | `64 × 64` | Static SVG Icon | **865 B** (865 bytes) | README Feature Grid |

---

## Asset Descriptions & Recommended Placement

### 1. Standard Mode vs. Hatch Mode Comparison (`extraction-modes.svg`)
- **Dimensions:** `1000 × 500`
- **Description:** Two-card trade-off overview with a prominent warning banner: *"Hatch Mode modifies the original archive. Interruption during certain operations can cause unrecoverable data loss."*
- **Markdown Embed:**
```markdown
<p align="center">
  <img src="./kaihatch-github-assets/extraction-modes.svg" alt="Standard Mode versus Hatch Mode comparison and safety warning" width="780" />
</p>
```

### 2. Storage Usage Illustration (`storage-comparison.svg`)
- **Dimensions:** `1000 × 420`
- **Description:** Horizontal disk usage comparison showing how Hatch Mode reclaims archive storage as verified files are written. Includes the note: *"Illustrative storage behavior. Actual space requirements depend on archive contents."*
- **Markdown Embed:**
```markdown
<p align="center">
  <img src="./kaihatch-github-assets/storage-comparison.svg" alt="Storage usage comparison between Standard Extraction and Hatch Mode" width="780" />
</p>
```

### 3. Feature Icons (`features/*.svg`)
- **Dimensions:** `64 × 64` (`viewBox="0 0 64 64"`, designed to remain crisp down to `32px`)
- **Markdown Feature Table Example:**
```markdown
| Icon | Feature | Summary |
| :---: | :--- | :--- |
| <img src="./kaihatch-github-assets/features/progressive-extraction.svg" width="32" height="32" alt="Progressive extraction" /> | **Progressive Extraction** | Truncates the archive tail as entries are extracted to reclaim storage in-place. |
| <img src="./kaihatch-github-assets/features/integrity-check.svg" width="32" height="32" alt="Integrity check" /> | **Entry Verification** | Verifies extracted output before truncating the corresponding archive entry. |
| <img src="./kaihatch-github-assets/features/local-storage.svg" width="32" height="32" alt="Local storage" /> | **Local Storage Access** | Operates on writable Android local storage and supported archive structures. |
| <img src="./kaihatch-github-assets/features/appearance.svg" width="32" height="32" alt="Appearance" /> | **Light & Dark Themes** | Clean Material 3 interface supporting light and dark system appearances. |
```

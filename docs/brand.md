# Owlways On: name and icon

"Always on" with an owl in it; the subtitle is **Sempreacceso**. The package id
stays `com.zoffcc.applications.aod`, so updates and settings survive the rename.
The app is a fork of [zoff99's AoD](https://github.com/zoff99/aod) (GPLv3).

| File | What it is |
| --- | --- |
| `docs/icon.svg` | master icon, round, transparent outside |
| `docs/icon-square.svg` | full square, for store listings |
| `docs/icon-monochrome.svg` | the owl alone, one colour |
| `docs/icon-preview.png` | launcher masks, themed icon and small sizes at a glance |
| `app/src/main/res/drawable*/ic_launcher_*.xml` | adaptive icon layers, including the themed one |
| `app/src/main/res/drawable/ic_tile.xml` | Quick Settings tile |

| Color | Hex |
| --- | --- |
| Night (background, pupils) | `#0B0D12` |
| Feathers | `#A9784F` |
| Eyes | `#FFE9A8` |
| Beak | `#F2A65A` |

The owl is drawn in the units of `icon.svg`. The launcher layers scale it by 2/3
into the 108 dp canvas, where every mask keeps at least a circle of radius 33.

`docs/render_assets.py` (Pillow only) redraws the bitmaps with the same numbers:

```bash
python3 docs/render_assets.py --mipmaps --font /path/to/Inter.ttf
```

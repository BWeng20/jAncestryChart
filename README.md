# jAncestryChart

Reads **GEDCOM 7** files and draws a family chart in generation rows: the chosen person at the bottom
with their ancestors (or their descendants) growing upwards above them, like a tree. Partners stand side by side
in the same row, with their marriage between them. Java 21 + Swing/Java2D; the only runtime dependency is [jSVGIcon](https://github.com/bweng20/jSVGIcon) (SVG icons).

## Build & run

Requires JDK 21+ (Gradle is used via the wrapper or a local install).

```
gradle jar                                                  # self-contained: jSVGIcon is packed in
java -jar build/libs/jAncestryChart.jar                     # empty window, open a file with Ctrl+O
java -jar build/libs/jAncestryChart.jar family.ged --root I5
```

Render straight to a PNG without opening a window:

```
java -jar build/libs/jAncestryChart.jar family.ged --root "Anna Becker" --mode descendants --export chart.png
```

| Option | Meaning |
|---|---|
| `--root <id\|name>` | person the chart is about (default: the one with the most known ancestors) |
| `--mode ancestors\|descendants` | ancestors or descendants, both growing upwards from the person (default `ancestors`) |
| `--generations <n>` | how many generations to show (default 8) |
| `--spacing <0.5..3>` | distance between generations and neighbours (default 1) |
| `--compact-from <n>` | from generation n on: narrow upright boxes (default 4) |
| `--no-portraits` | plain name boxes |
| `--no-marriages` | no marriage seals (couples still stand side by side) |
| `--couple-gap <0..100>` | gap in pixels between the wide boxes of a married couple (default 12; narrow boxes always touch) |
| `--lines straight\|bent\|curved\|trunk` | how parents and children are connected (default `straight`, see below); `--bent-lines` and `--curved-lines` are short forms |
| `--export <file.png>`, `--scale <f>` | headless PNG export and its resolution factor |
| `--layout standard\|fan` | trunk lines: generations in straight rows (default) or in half-rings around the person, like a tree crown (*Layout* in *Tree options*) |
| `--line-width <px>` | straight, bent and curved lines: their width, 0.5 to 8 (default 1.5; *Line width* in *Tree options*) |
| `--marriage-line <px>` | width of the lines between partners standing apart (and of brackets), 0.5 to 8 (default 1.6; *Marriage line* in *Tree options*) |
| `--no-fill` | trunk lines: draw only the outlines of the branches (*Fill the wood* in *Tree options*) |
| `--thickness <0.25..4>` | trunk lines: factor for the width of the branches (default 1; *Thickness* in *Tree options*) |
| `--no-boxes` | draw only the tree, without the boxes of the people (*Boxes* in the window) |
| `--sway`, `--irregularity`, `--collar` `<0..1>` | trunk lines: how naturally the wood grows (defaults 0.5, 0.4, 0.5; *Tree options* in the window) |
| `--foliage <0..1>` | trunk lines: crowns of twigs and leaves where the tree ends (default 0.6; 0 = none) |
| `--shoots <0..1>` | trunk lines: shoots with leaves growing from the wood into free space (default 0.5; 0 = none) |
| `--shading`, `--bark` `<0..1>` | trunk lines: how round the wood is shaded and how strongly bark shows (defaults 0.6, 0.35) |
| `--width <px>`, `--height <px>` | size of the exported PNG (override `--scale`; both: fitted into that box). At most 50 megapixels and 20000 px per side; larger requests are reduced, with a warning |
| `--transparent` | export the PNG with a transparent background (*Transparent background* in the export dialog) |
| `--lang en\|de` | language of the window, the messages and the chart titles (default: the system's language; English if there is no translation for it) |

## Using the window

* **Click** a person to show the chart of them; **Ctrl+F** opens a searchable person list.
* **Back** and **Forward** (the arrow buttons in the toolbar, **Alt+←** / **Alt+→**, or the side buttons of the mouse)
  return to the charts shown before, like in a web browser: after a person or the ancestors/descendants
  choice was changed. Their tooltips name the chart they lead to.
* **Drag** to pan, **mouse wheel** or **+/-** to zoom, **double-click** empty space or **0** to fit.
* Upper toolbar: Back/Forward, root person, ancestors/descendants, number of generations, fit, PNG export (Ctrl+E;
  the export dialog asks for the width and whether the background is transparent).
* Lower toolbar: *Spacing*, *Compact from generation*, *Couple gap*, boxes, portraits and marriage seals on/off, *Tree options…*. GEDCOM files can also be dropped onto
  the window.
* *Tree options* (View menu, Ctrl+T): a tool window beside the chart. *Lines*: the line style (Straight,
  Bent, Curved or Trunk), for Trunk the *Layout* (*Standard* rows or *Fan chart*, see below), for the first three the *Line width*, for all the *Marriage line* (the line between partners
  standing apart), for Trunk *Fill the wood* and *Thickness*. For Trunk also *Wood shape*:
  *Sway* (a gentle, irregular sideways wave), *Irregular thickness*, *Branch collar* (the swelling where
  a thinner bough leaves the trunk) and *Twigs & leaves* (crowns where the tree ends: beyond the outermost
  boxes the wood branches into twigs with leaves, as far as the free space allows) and *Shoots* (small
  shoots with leaves that grow from the wood into the free areas of the chart, turned towards the light,
  spread evenly; their leaves may reach into other leaves and over the rim of a box, but never onto the box itself,
  a portrait, a seal or the line between partners, and their twigs never cross other twigs). *Surface*: *Shading* (the wood is shaded round, lit from the left)
  and *Bark* (fine lines of bark along the thicker branches). All of it is derived from the people's ids,
  so a chart always looks the same.
* Hover a box for dates, places, occupation and partners. A small green bud means more generations
  exist beyond the current limit.
* Click a box to make that person the one the chart is about. Right-click a box for the person's direct
  relatives – parents, partners, children and siblings (half-siblings included), with their life
  years – and jump to any of them, even if they are not shown in the chart.

### How people are placed

Every generation is one row. Each person stands in a row group with their partners (the root person's
partners, and everybody's in a descendant chart): the first partner to the right, the second to the
left, and so on. Married partners stand close together, with the marriage seal in the middle at their
lower edge: the wide boxes *Couple gap* apart (`--couple-gap`, default 12 px), the narrow upright boxes
touching. Divorced partners keep their distance, joined by a line with the seal on it. Only two partners
fit right next to a person; a third (or later) partner stands outside the partner on that side, and a
bracket leads from the person over that partner's head to them, with the seal on it. The line to their
children goes down through the gap between the two partners, which grows if the children need the room.

* **Tight and symmetric packing.** Branches are packed side by side as tightly as their outlines allow,
  row by row: once from the left and once from the right, and the two results are averaged. A mirrored
  family gives a mirrored chart, and small families sit evenly between large ones.
* **Ancestors:** parents stand right above their child, so every line is straight. Married parents
  stand close together if their own ancestors leave room for it; if those ancestors need more room (or the parents
  are divorced), the parents stand apart, joined by a line with the seal on it. The child may then sit
  anywhere along that line, at the spot closest to the middle of the child's own ancestors.
  With the line style *Bent* (`--lines bent`) married parents always stand close together instead: they stand centred
  between the spots right above their own parents, and the lines bend to reach them. This makes the
  chart narrower. *Curved* (`--lines curved`) uses the same arrangement but draws the connections as
  smooth, tree-like branches. *Trunk* (`--lines trunk`) turns the connections into wood: from each child
  a bough grows to each parent (in a descendant chart: from each couple to each child). Every bough is
  grown as its own trunk: its spine is a monotone cubic spline, the outline is offset along the spine's
  normals and tapers with a power curve. Following Leonardo da Vinci's rule, a branch is as thick as the
  square root of the number of people it leads to, so the squared widths of the boughs add up to the
  squared width of the trunk; the chart is thickest at the root person and thins out towards the outer
  generations. The wood grows like a tree:
  * at the foot of the tree, above the root person, the boughs rise together as one trunk and part
    gradually; everywhere else they fork like a real tree: the bough that carries more people continues
    almost straight, thinner boughs leave at a wider angle and swing out sooner. Each bough starts upright
    and bends out within about its own width, so the crotch of a fork is rounded;
  * in an ancestor chart the wood forks inside the person's box, a little below its middle, so the boughs
    leave the box already slanting (through its top edge) instead of turning at a right angle above it;
  * boughs that reach far sideways sag a little: they make more of their way low and rise at the end;
  * the wood does not stop at a box: it enters the box leaning in from the side it comes from and goes on
    in one curve to the fork (in a descendant chart: to the seal of the person's marriage), keeping the
    person's width. So the tree is continuous, the wood that reaches a box is exactly as thick as the wood
    that leaves it, and only its foot, at the root person, flares.

  The tree is painted limb by limb so that only its outer edge shows, as one shape.
* **Descendants:** the chart grows upwards from the person as well: the children of each couple stand
  centred above that couple's seal. The seal stays at the partners' lower edge, as in an ancestor chart;
  the line to the children rises from it between the two boxes. A third or later partner is reached by a
  bracket below the partner in between (away from the children). In a Trunk chart the wood rises from the
  root person like a real tree, with the crowns of twigs and leaves at the top.
* **Fan chart** (Trunk only: *Layout* in *Tree options*, `--layout fan`). The person stays at the foot
  and every further generation stands on a half-ring around a point just above them, like a tree crown;
  the outer generations, which hold the most people, get the longest rings. The boxes turn to face
  outwards (narrow boxes on the left half read downwards, so no text stands on its head). Each person
  stands in the middle of their own ancestors (or descendants), as in a classic fan chart; a ring lies
  just far enough out for its boxes to keep their gaps at their inner edges, where turned boxes come
  closest, and moves further out where it is crowded, so that nobody is pushed more than about 15° from
  their place. Partners without room for a seal between them stand close, with the seal at their inner
  edge; otherwise a line along the ring joins them. The wood is grown between the places the boxes will
  have, with the rows spaced like the rings, and then bent into the fan, so it keeps its shape; crowns
  turn with their box, and shoots grow towards the light from outside.
* **Compact generations.** From generation 4 on (*Compact from generation* / `--compact-from`) the boxes
  are narrow and upright (portrait on top if there is one, names written upwards), and the seal shows only the year.
  This roughly halves the width of the outer rows.

### Marriages

Between two partners sits a small gold seal with two wedding rings, showing the marriage
date (full date if exact, otherwise the year; only the year in compact rows; no text if unknown). Divorced couples get separated, crossed-out
rings and "div.". The lines to the children start at the seal. The tooltip of a person tells when
and where their parents married. Switch the seals off with *Marriages* / `--no-marriages`.

## What is read from GEDCOM

* GEDCOM 7.0 lines: UTF-8 (with or without BOM), any line ending, `CONT`, leading `@@` escape,
  `@VOID@` pointers, extension tags are kept and ignored.
* Lenient extras, each reported as a warning (see the status bar tooltip): GEDCOM 5.5.1 `CONC`,
  non-UTF-8 files, odd indentation and level jumps, dangling pointers.
* `INDI`: `NAME` (incl. `GIVN`/`SURN`), `SEX`, `BIRT`/`CHR`/`BAPM`, `DEAT`/`BURI`/`CREM`, `OCCU`, `FAMC`/`FAMS`, `OBJE`.
* `FAM`: `HUSB`, `WIFE`, `CHIL` (in file order), `MARR`, `DIV`.
* Dates: exact, `ABT`/`CAL`/`EST`, `BEF`/`AFT`, `BET … AND …`, `FROM … TO …`, `BCE`,
  Gregorian/Julian/French Republican/Hebrew calendars; unparseable values are shown as written.
* Portraits: image `OBJE` links (JPEG, PNG, GIF, BMP, TIFF) with GEDCOM 7 `CROP`. If a file marks
  primary images (`_PRIM Y`, `_PRIMARY Y`, `_MULTIMEDIA_USES _PRIMARY_IMAGE`) only those are used.
  `FILE` paths may be URIs, Windows paths or relative paths; as a last resort the file name is
  searched next to the GEDCOM file. HEIC images cannot be read by Java and show initials instead.

Not supported (yet): GEDZIP (`.gdz`) packages, sources/notes display, editing.

## Code layout

Base package: `com.bw.jAncestryChart`.

| Package | Purpose |
|---|---|
| `gedcom` | line parser (`GedcomReader`), node tree, date parser |
| `model` | `Person`, `Family`, `FamilyTree`, and `GedcomModelBuilder` |
| `layout` | `TreeBuilder` (who is shown, incl. partner boxes) and `GenerationLayout` (where): one row per generation, couples side by side, subtrees packed by their row outlines from both sides, compact outer rows; `Couple` holds each marriage |
| `render` | Java2D painting of boxes, couples and lines; portrait cache, PNG export |
| `ui` | Swing window, canvas with pan/zoom, person search |

### Languages

All texts the user sees are in `src/main/resources/i18n`: `messages.properties` (English) and
`messages_de.properties` (German), read through `I18n.tr(key, args...)`; the longer command-line help is in
`usage.txt` / `usage_de.txt`. Every text is a `java.text.MessageFormat` pattern, so a single quote is written
`''`. To add a language, copy both English files with the language code as suffix, translate them and add the
`Locale` to `I18n.SUPPORTED`; `I18nTest` checks that every language has every text.

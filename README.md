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
| `--opposite <n>` | how many generations the other way hang below the person instead of the roots: descendants in an ancestor chart, ancestors in a descendant chart (default 0: none; *Below* in the toolbar) |
| `--spacing <0.5..3>` | distance between generations and neighbours (default 1) |
| `--compact-from <n>` | from generation n on: narrow upright boxes (default 4) |
| `--no-portraits` | plain name boxes |
| `--no-marriages` | no marriage seals (couples still stand side by side) |
| `--couple-gap <0..100>` | gap in pixels between the wide boxes of a married couple (default 12; narrow boxes always touch) |
| `--portrait-inset <0..40>` | distance in pixels of the portrait from the left edge of a wide box, in the whole chart (default 8; the box grows or shrinks with it, so that its text keeps its room; *Portrait inset* in the settings panel) |
| `--corner-radius <0..30>` | radius in pixels of the rounded corners of the person boxes (default 11; 0: square corners; *Corner radius* in the settings panel) |
| `--lines straight\|bent\|curved\|trunk` | how parents and children are connected (default `straight`, see below); `--bent-lines` and `--curved-lines` are short forms |
| `--export <file.png>`, `--scale <f>` | headless PNG export and its resolution factor |
| `--layout standard\|fan` | trunk lines: generations in straight rows (default) or in half-rings around the person, like a tree crown (the two Trunk buttons in the toolbar) |
| `--line-width <px>` | straight, bent and curved lines: their width, 0.5 to 8 (default 1.5; *Line width* in the settings panel) |
| `--marriage-line <px>` | width of the lines between partners standing apart (and of brackets), 0.5 to 8 (default 1.6; *Marriage line* in the settings panel) |
| `--no-fill` | trunk lines: draw only the outlines of the branches (*Fill the wood* in the settings panel) |
| `--thickness <0.25..4>` | trunk lines: factor for the width of the branches (default 1; *Thickness* in the settings panel) |
| `--no-boxes` | draw only the tree, without the boxes of the people (*Boxes* in the window) |
| `--sway`, `--irregularity`, `--collar` `<0..1>` | trunk lines: how naturally the wood grows (defaults 0.5, 0.4, 0.5; *Wood shape* in the settings panel) |
| `--foliage <0..1>` | trunk lines: crowns of twigs and leaves where the tree ends (default 0.6; 0 = none) |
| `--density <0..1>` | trunk lines: how dense the foliage of the crowns is (default 0.3; 0 = loose) |
| `--crown-width <0..1>` | trunk lines: how wide the crowns spread, whatever their height (default 0.5: as they grow; wider crowns reach into each other) |
| `--light <0..1>` | trunk lines: where the light on the foliage comes from, the same for the whole chart: 0 left, 0.5 above, 1 right (default 0.25, the upper left) |
| `--no-uniform-light` | trunk lines: light every crown from above instead (in a fan chart from outside) |
| `--no-crown-fill` | trunk lines: only the leaves on the twigs instead of the foliage, to compare (*New foliage* in the window; temporary) |
| `--shoots <0..1>` | trunk lines: shoots with leaves growing from the wood into free space (default 0.5; 0 = none) |
| `--shading`, `--bark` `<0..1>` | trunk lines: how round the wood is shaded and how strongly bark shows (defaults 0.6, 0.35) |
| `--width <px>`, `--height <px>` | size of the exported PNG (override `--scale`; both: fitted into that box). At most 50 megapixels and 20000 px per side; larger requests are reduced, with a warning |
| `--transparent` | export the PNG with a transparent background (*Transparent background* in the export dialog) |
| `--layers` | export two PNGs instead of one, equally large, to lay one over the other: `NAME-tree.png` with the tree (wood, roots, leaves, shoots) and `NAME-boxes.png` with the boxes, marriage seals and all lines on a transparent background (*Tree and boxes in two files* in the export dialog). In the line styles the lines are in the boxes file, so the tree file stays empty |
| `--lang en\|de` | language of the window, the messages and the chart titles (default: the system's language; English if there is no translation for it) |

## Using the window

* **Click** a person to show the chart of them; **Ctrl+F** opens a searchable person list.
* **Back** and **Forward** (the arrow buttons in the toolbar, **Alt+←** / **Alt+→**, or the side buttons of the mouse)
  return to the charts shown before, like in a web browser: after a person or the ancestors/descendants
  choice was changed. Their tooltips name the chart they lead to.
* **Drag** to pan, **mouse wheel** or **+/-** to zoom, **double-click** empty space or **0** to fit.
* The toolbar says *what* is shown: Back/Forward, the person the chart is about (the button opens a menu of
  their relatives) with the magnifier beside it to find someone (**Ctrl+F**), *Ancestors*/*Descendants*
  (**Ctrl+1**/**Ctrl+2**), the number of generations (**Ctrl+↑**/**Ctrl+↓**), *Below* (how many generations the other
  way hang below the person instead of the roots, see below) and the line style as five
  picture buttons (Straight, Bent, Curved, Trunk in rows, Trunk as a fan chart); on the right zoom out, the zoom factor (click for 100 %),
  zoom in, fit, PNG export (**Ctrl+E**; the file dialog also asks for the width, whether the background
  is transparent and whether the tree and the boxes go to two files, see `--layers`) and the switch for the settings panel (**F9**).
* Menus: *File* (open a GEDCOM file or a project with **Ctrl+O**, *Open recent*, *Save project* **Ctrl+S**,
  *Save project as …* **Ctrl+Shift+S**, export, the warnings found in the file), *View* (zoom,
  settings panel, boxes, portraits and marriage seals on/off) and *Help* (mouse and keyboard, **F1**).
* Before a file is open, the window offers to open one and lists the recent files. GEDCOM files can also be
  dropped onto the window. If the file had problems, the status bar shows *⚠ n warnings*: click it for the list.
* The settings, the window's place and size and the recent files are remembered for the next start (options
  given on the command line win over them); *Reset to defaults* at the end of the settings panel sets the
  look back.
* The settings panel beside the chart (folding sections; what does not apply to the line style is hidden):
  *Content*: boxes, portraits, marriage seals (date below or beside the rings), which part of the names is
  emphasised, and under *Text* the size (points) and style (normal, bold, italic, bold italic) of the given names,
  the surname and the dates (with the given names emphasised the two names swap their fonts; text too large for
  its box is made smaller; on the command line `--given-size`, `--given-style`, `--surname-size`,
  `--surname-style`, `--dates-size`, `--dates-style`). *Arrangement*: *Spacing*, *Compact from generation*, *Couple gap*. *Lines*: for Straight, Bent and Curved the *Line width*, for all the *Marriage line* (the line between partners
  standing apart), for Trunk *Fill the wood* and *Thickness*. For Trunk also *Wood shape* (grouped into growth, crown and roots):
  *Sway* (a gentle, irregular sideways wave), *Irregular thickness*, *Branch collar* (the swelling where
  a thinner bough leaves the trunk) and *Twigs & leaves* (crowns where the tree ends: beyond the outermost
  boxes the wood branches into twigs with leaves; a crown may grow on behind the boxes of the next row, and
  neighbouring crowns overlap a little; all keep within a rounded outline around the boxes, so the crowns at the
  sides of the tree are narrower), *Crown width* (how wide the
  crowns spread, whatever their height; wide ones reach into each other), *Density* (how closed the
  foliage is: soft zones around the ends of the twigs, roughened at the rim, are filled evenly with plain leaves
  flowing out of the crown; neighbouring crowns and shoots of one family grow into one mass (their concave hull is
  filled), the foliage grows all along the outermost twigs, not only at their ends (below the forks much less), the boughs below the crowns carry
  clusters of leaves too (fewer the further in) and young sprouts sit right on the inner boughs; leaves deep in a
  mass are bigger, those at its rim smaller, alike for crowns, shoots and the twigs filling the crown, and the leaves
  inside the tree darker and cooler), *Wind* (single leaves blowing about the tree, from none to many), *Uniform light* (the light
  on the foliage comes from one side for the whole chart, set by *Light from*: by default the upper left, as on the
  wood, a small sun beside the slider shows the direction; otherwise every crown is lit from above: the leaves
  on the far side and deep inside form a darker layer, mostly below the wood and partly over it, those on the side
  facing the light a lighter, warmer one over it, so the twigs show only here and there) and *Shoots* (twigs grow from the boughs
  into the gaps of the crown, towards points spread over the hull of its leaves, forking where those part, even
  through behind boxes and, some of them, under the lines between partners, but not ending hidden there; and small
  shoots with leaves that grow from the wood into the free areas of the chart, turned towards the light,
  spread evenly; their twigs keep clear of the boxes, portraits, seals and lines between partners and never cross
  other twigs, their leaves may lie behind a box but not on a seal or a line; half of them grow behind their bough, which
  then hides them with their foliage, the others in front of it). Leaves are always painted behind
  the boxes. *Surface*: *Shading* (the wood is shaded round, lit from where the uniform light comes from, otherwise from the left)
  and *Bark* (fine lines of bark along the thicker branches). All of it is derived from the people's ids,
  so a chart always looks the same.
* Hover a box for dates, places, occupation and partners. A small green bud means more generations
  exist beyond the current limit.
* Click a box to make that person the one the chart is about. Right-click a box for the person's direct
  relatives – parents, partners, children and siblings (half-siblings included), with their life
  years – and jump to any of them, even if they are not shown in the chart. *Adjust picture …* opens the
  person's picture under its oval, shown large: drag to move it, the mouse wheel or the slider scales it, *Automatic*
  goes back to the fit around the face. Below, *Mirror* swaps left and right (the oval keeps showing the same of the
  picture), and *Colour*, *Black and white* or *Sepia* choose its colours, with a slider for how strong the sepia is
  (from the picture's own colours to all sepia). *Delete …* at the end of the menu removes the person from the charts
  after asking (if the chart was about that person, it is about a close relative next). Neither changes the GEDCOM
  file or the picture: opening the file again brings the person and the automatic fit back, a project keeps both.
* **Projects** (*File › Save project*, a `.jacp` file) keep everything needed to show the chart again, also
  where the original files have changed or are gone: the GEDCOM data byte for byte as it was read, every picture
  it names (copies of the files), the people deleted, the parts and looks of pictures chosen by hand, whose chart it is,
  all settings (ancestors/descendants, generations, line style, tree, text …) and the zoomed or moved view. The
  chart is laid out again from these: with the same version of the program it looks exactly the same. A project
  is opened like a GEDCOM file (also from the recent files, by dropping it onto the window or on the command line,
  where options given win over its settings, e.g. `project.jacp --export chart.png`). Projects of older versions
  stay readable: everything in it is found by name, a setting a project does not know gets its default, and what
  a later version adds is left out by an earlier one; only a project that needs a newer format is refused, with a
  message saying so. The format is described in `ProjectFile`; `src/test/resources/projects` keeps projects of
  each format that the tests read.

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
  * a thin side bough (one that carries far fewer people than its sibling) does not narrow from the trunk's
    width like a cone: it sheds that width while it still runs inside the trunk, leaves the trunk about as
    thick as itself (with a slight collar) and tapers only gently from there on;
  * the wood does not stop at a box: it enters the box leaning in from the side it comes from and goes on
    in one curve to the fork (in a descendant chart: to the seal of the person's marriage), keeping the
    person's width. So the tree is continuous, the wood that reaches a box is exactly as thick as the wood
    that leaves it, and only its foot, at the root person, flares. In a fan the boxes stand turned and a
    bough often runs along a box's inner edge before it enters it; there a bough tapers on inside the box,
    down to the fork, so a thin side bough is not already thin along that whole way.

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
  their place. Only the parents in an ancestor chart move apart alike as far as the half circle allows, so
  their ring stays close to the person (else a parent with all the known ancestors would keep the middle, and
  the other parent, pushed aside, would push the ring far out). Partners without room for a seal between them stand close, with the seal at their inner
  edge; otherwise a line along the ring joins them. The wood is grown between the places the boxes will
  have, with the rows spaced like the rings, and then bent into the fan, so it keeps its shape; crowns
  turn with their box, and shoots grow towards the light from outside.
* **The other way below.** With *Below* / `--opposite <n>` above 0, the person's descendants (in an ancestor
  chart) or ancestors (in a descendant chart) hang below their box instead of the roots, *n* generations deep.
  They are laid out like a chart of that mode of their own, always in straight rows (also below a fan), with
  partners and seals as there; the person's partners beside them are shown once, as the descendants show
  them. The boxes below are each as wide as their own text needs (in the fonts set), so short names and
  dates leave no box half empty. A seal with a marriage date between two partners standing close sits wholly on the
  left one's box, so that it hides nothing of the portrait on the right one. Below, the blood relatives stand on
  the inner side of their partners, towards the trunk: the
  children in the left half (with their descendants) have their partners on their left, those in the right
  half on their right. Their wood hangs down like roots: no crowns, leaves or shoots. It runs on into every
  box to a fork inside it; all boughs of a person (also those to the children of further marriages) leave
  that one fork together, as one stem coming out below the box, and part gradually. Each bough is a single
  smooth curve (a cubic Bézier, not a spline through many points) from the fork to the next one, running
  into the next box at a slant of up to 35°.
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
* Portraits: image `OBJE` links (JPEG, PNG, GIF, BMP, TIFF). If a file marks
  primary images (`_PRIM Y`, `_PRIMARY Y`, `_MULTIMEDIA_USES _PRIMARY_IMAGE`) only those are used.
  GEDCOM 7 `CROP` is ignored: programs write wrong ones (e.g. with width and height swapped).
  Pictures differ in how much they show around the face, so each one is measured: the face is
  looked for and the picture cut to the oval around it, every face as wide as half its oval and at the same height
  (a picture cut close around the face shows it larger; one without a face found is shown whole; the menu of a box
  can move, scale, mirror and tone each picture by hand, see above). The search is
  that of Viola and Jones with OpenCV's frontal face cascade (`src/main/resources/faces`, under the Intel licence
  in the file).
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
| `render` | Java2D painting of boxes, couples and lines; portrait cache (with the face search), PNG export |
| `project` | projects: `Source` (GEDCOM data and its pictures), `Project` (all that is kept), `ProjectFile` (the `.jacp` format) |
| `ui` | Swing window, canvas with pan/zoom, person search |

### Languages

All texts the user sees are in `src/main/resources/i18n`: `messages.properties` (English) and
`messages_de.properties` (German), read through `I18n.tr(key, args...)`; the longer command-line help is in
`usage.txt` / `usage_de.txt`. Every text is a `java.text.MessageFormat` pattern, so a single quote is written
`''`. To add a language, copy both English files with the language code as suffix, translate them and add the
`Locale` to `I18n.SUPPORTED`; `I18nTest` checks that every language has every text.

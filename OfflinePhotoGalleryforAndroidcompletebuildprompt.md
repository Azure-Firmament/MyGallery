# Offline Photo Gallery for Android: complete build prompt

Prompt for an AI coding agent. This document is self-contained: everything needed to build the app is written here. If an attached HTML prototype disagrees with this document, this document wins, except for pixel values, which come from the prototype.

## 0. How to read this document

- The product is a stock-style phone gallery: dark, minimal, fast, fully offline. It is a **native Android app with direct file access**, not a web app and not a server.
- A single-file HTML prototype exists. It is a behavioural and visual blueprint. Its sample photos are generated gradients and its data lives in memory; the real app must read real image files and persist everything.
- Sizes are given in dp (written as px in the prototype; treat 1 px of the prototype as 1 dp). The prototype was measured on a phone about 393 dp wide. Where a value is a percentage, it is a percentage of the app width. Some reference positions include a 24 dp status-bar allowance: in an edge-to-edge app that draws under the status bar, use the numbers as given; otherwise subtract the real status-bar height from vertical positions.
- “Prototype quirk” notes mark behaviour that exists only because the prototype is a web page. Do not copy those.
- Section 14 lists every user-visible string. Section 15 lists every timing and size constant. Section 16 is an acceptance checklist.

## 1. Product summary

An offline photo gallery for Android.

- **No network, no accounts, no cloud, no analytics, no ads.** The app must not declare the INTERNET permission.
- **Photos only.** Video files are never recognised, listed, counted or thumbnailed.
- Two root tabs, Photos and Albums, switched by swiping sideways or tapping the headings. There is **no bottom tab bar** and **no Favourites feature**.
- Photos are grouped by date headings in a pinch-zoomable grid.
- Albums are folders. A pinned “dock” of albums sits above a “More Albums” section that ends with an “Other Albums” folder-of-folders. Albums can be reordered and moved between the two sections by long-press and drag.
- Selecting photos or albums gives a top bar and a bottom action bar.
- A full-screen viewer with a thumbnail strip, an info card, swipe between photos and double-tap zoom.
- Deleting moves photos to an in-app Bin for 30 days. Restore and Delete forever are available there.
- Distinctive, deliberately not-subtle delete and restore animations (a photo crumples into a paper ball and is thrown into the Delete button).
- Accent colour blue (#4a86e8 in dark theme). True-black dark theme, plus light and system themes.

## 2. Platform and architecture requirements

### 2.1 Stack (recommended)

- Kotlin, Jetpack Compose (draw everything custom; Material 3 may be used only as a foundation, never its default look), single Activity, a ViewModel per screen, Room for app data, Kotlin coroutines and Flow.
- minSdk 26, targetSdk latest. Portrait is the primary orientation; landscape must not crash and should reflow the grids.
- Any other native stack is acceptable if every behaviour in this document is reproduced. A WebView wrapper is not acceptable.

### 2.2 Storage access (decided: full file access, no server)

- The app is a **fully native Android app with direct file access**. There is no local HTTP, HTTPS or FTP server and none must be added.
- Request **All files access** (MANAGE\_EXTERNAL\_STORAGE) on first launch with a short full-screen explanation (“Gallery needs access to your files to show your photos. Nothing leaves your device.”) and a button that opens the system settings page for the permission. This permission is needed to scan folders, detect `.nomedia` files and hidden folders, and to move, copy, rename and delete files anywhere on internal storage. Fall back to READ\_MEDIA\_IMAGES (or READ\_EXTERNAL\_STORAGE on old versions) with a reduced feature set if the user refuses, and show a persistent banner explaining what is missing. (If the app is ever published on Google Play, this permission needs a Play declaration; that is outside this task.)
- After **every** file operation (move, copy, rename, delete, restore) update MediaStore (use MediaScannerConnection or the MediaStore APIs) so other apps stay in sync.
- Watch for external changes with a ContentObserver and a cheap re-scan on app resume.
- Thumbnails: use MediaStore thumbnails or a disk-cached thumbnail pipeline (for example Coil with a custom fetcher). The grid must scroll at 60 fps with thousands of photos: decode small bitmaps, cache them, request sizes that match the current column count.
- Everything is on the device. Nothing is uploaded.

### 2.3 Persistence (the prototype keeps everything in memory; the real app must persist)

Store in Room or DataStore:

- Theme (dark, light, system; default system).
- Zoom level (3 to 8 columns; default 4).
- Album sort mode and, for Manually, the ordered list of dock albums and the ordered list of More Albums.
- Per album: “Show in Photos” flag, “added to Other Albums” flag, created time, last-touched time.
- The Bin: for each trashed photo, its original path, album, trash time, plus the file kept in an app-private Bin folder.

## 3. Visual design system

### 3.1 Colour tokens

Dark theme (default look, true black):

- Background `#000000`
- Surface `#141414` (top bars while selecting, sheets, segmented controls)
- Text `#eeeeee`
- Muted text `#8a8a8a`
- Accent `#4a86e8`
- Divider line `#222222`
- Danger (destructive text) `#ff6b60`
- Dialog surface `#2b2b2b`

Light theme:

- Background `#ffffff`, surface `#f0f2f5`, text `#111111`, muted `#6b7280`, accent `#2f6fdc`, divider `#e3e5e8`, danger `#d93025`, dialog surface `#f1f2f4`.

System theme follows the device setting. The viewer is **always black with white content**, in every theme.

Special heading colours (both themes): collapsed active heading `#168cf0`; inactive heading `#777777`; expanded active heading uses the theme text colour (`#eeeeee` in dark).

### 3.2 Typography

- Body: system sans (Roboto on Android), 15 sp, line height about 1.4.
- Root tab headings: Roboto, see section 5.
- Date headings in the photo grid: 13 sp, weight 600, muted colour.
- Album names 13 sp weight 500, album counts 12 sp muted.
- Section labels in Settings: 13 sp weight 600, accent colour.
- “More Albums” heading: 17 sp weight 600, margins 20 dp top and 16 dp left and right.
- Top-bar title while selecting: 19 sp weight 500, centred.
- Sheet titles (h3): default heading size (about 18 sp, weight 600), 10 dp below.

### 3.3 Shape, spacing, motion

- Photo grid gap: 2 dp. Tiles are square.
- Album grid: 3 columns, 12 dp gap, 8 dp vertical and 16 dp horizontal padding. Album cover is square with 14 dp corner radius.
- Bottom sheets: top corners 18 dp, background = surface colour, padding 18 dp top, 20 dp sides, 20 dp bottom plus navigation-bar inset; rows 14 sp with 6 dp vertical padding and a 1 dp divider.
- Toast: a pill, background `#333333`, white 13 sp text, radius 20 dp, padding 8 dp by 16 dp, bottom-centre about 80 dp above the bottom edge, visible 1.8 s, fade 0.2 s.
- Default motion is subtle: 0.15 s to 0.25 s. See section 12 for the exceptions.
- Respect the system “remove animations” setting: when it is on, skip all animation, including the crumple, throw, restore and burst animations (just apply the result).

### 3.4 Icon set

All icons are outline, drawn on a 24 by 24 grid, 2 dp stroke, round caps and round joins, no fill, drawn in the current text colour. Size 22 dp in top bars, 26 dp in bottom bars, 24 dp elsewhere unless stated. Needed icons: back (left chevron), trash (can with lid), share (box with arrow out of it), info (circle with an “i”), close X, check, plus, photos (landscape frame with hill), albums (folder), settings (circle with eight short rays), new-folder (folder with plus), restore (circular arrow), edit (pencil), editor (square with pencil), more (three vertical dots), sort (three horizontal lines, long, medium, short), minus, move/copy (square with a small plus at its lower right), chevron right (for list rows).

### 3.5 Checkboxes (three kinds)

- **Photo tile checkbox**, shown at the top right of every tile (8 dp inset) only while a selection exists: rounded square 24 dp, radius 5 dp, 2 dp white border, transparent inside, semi-transparent dark behind is not used. Selected: filled accent with a 2 dp white border and a black check mark (16 dp, stroke 3).
- **Date-heading checkbox**, at the right end of each date heading, only while a selection exists: rounded square 22 dp, radius 5 dp, 2 dp muted border; selected = accent fill, accent border, black check (14 dp, stroke 3).
- **Top-bar tri-state checkbox**: accent rounded square 26 dp, radius 6 dp, black glyph 18 dp: check when everything is selected, minus when only some are.
- **Album checkbox**: same as the photo tile checkbox, at the top right of the album cover.

## 4. Data model and scanning

### 4.1 Photos

A photo is an image file (jpg, jpeg, png, webp, heic, heif, gif, bmp, avif where the platform decodes it). Fields: id, display name (without extension in the UI), full path, folder (album), date taken (EXIF DateTimeOriginal, else file modification time), size in bytes, width, height.

Everywhere photos are sorted **newest first** by date taken.

### 4.2 Scanning rules (strict)

- Photos only. Video files are never recognised or listed. A “/Movies” folder shows up in Settings > Skipped folders with the reason “Videos ignored”.
- Skip every folder whose **name starts with “.”** (hidden), for example `.thumbnails`, `.trashed`. Reason shown: “Hidden”.
- Skip every folder that **contains a `.nomedia` file**, including all of its subfolders. Reason shown: “.nomedia”.
- Skipped folders never appear as albums and their images never appear anywhere.
- The folder name is the album name. Two folders with the same name in different places are shown as separate albums; append the parent folder in brackets to disambiguate.

### 4.3 Albums

- **All Photos**: a virtual album containing every non-trashed image on the device. It is locked in the first slot of the dock and cannot be selected, dragged, renamed, deleted or hidden. It shows no checkbox.
- **Camera**: `/DCIM/Camera`. Pinned in the dock by default and shown in the Photos tab by default.
- **Regular albums**: folders under `/Pictures` or `/DCIM`. They appear in “More Albums”.
- **Other Albums**: albums outside `/Pictures` and `/DCIM` (for example `/Download`, `/Telegram/Telegram Images`), plus any album the user adds with the “Add to Other Albums” action. They are shown **only** inside the “Other Albums” folder tile, never directly in the dock or More Albums grid. “Other Albums” is a pseudo-album: always the last tile of the More Albums section, not draggable, not selectable.
- Albums inside Other Albums cannot be pinned to the dock (toast: “Albums in Other Albums can’t be pinned”) and cannot be dragged.
- Each real album has: name, path, created time (folder creation time, else its oldest file date), last-touched time (set when the album is renamed, or when photos are moved or copied into or out of it), a **Show in Photos** flag and an **Added to Other Albums** flag.
- **Last updated** (used by sorting) = the largest of: last-touched time, created time, and the date of the newest non-trashed photo in it.
- Album item count = number of non-trashed photos, shown as “N items”. The Other Albums tile shows “N albums · M items”.
- Album cover = the newest photo. The Other Albums tile cover is a 2 by 2 mosaic (2 dp gap) of up to four album covers.
- **Photos tab content**: only albums with the Show in Photos flag. Default: only Camera. “Show in Photos” is a flag only; files are never moved by it.
- Deleting an album moves all its photos to the Bin (the folder itself is left alone; see section 17, open question). Restoring any of those photos brings the album back.

### 4.4 The Bin

- “Deleting” a photo, photos or an album’s photos moves each file into an app-private Bin folder and records its original path, album name and the time it was trashed.
- Items stay 30 days, then are purged automatically (WorkManager daily job).
- **Restore** puts the file back at its original path (recreating the folder if the album was deleted, which brings the album back) and rescans.
- **Delete forever** removes the file and its record, then updates MediaStore.
- Trashed photos never appear in Photos, Albums, counts, covers, the viewer strip or Move/Copy thumbnails.

## 5. Root screen: headings, indicator, pager

The two root screens (Photos and Albums) sit side by side in a horizontal pager. The pager exists only on the root screens: not while a selection exists, not inside an album, not in Settings or Bin.

### 5.1 The headings are the tabs

The words “Photos” and “Albums” are the tab control. The header is a layer on top of the scrolling content; the content scrolls underneath with 152 dp of top padding (64 dp while a selection bar is shown instead).

Header height goes from **152 dp** (expanded) to **56 dp** (collapsed), linearly with progress `p = min(1, scrollOffset / 96)`. (Scroll offset 0 gives p = 0; 96 dp or more gives p = 1.) The header background is the page background colour.

**Expanded (p = 0), list scrolled to the top:**

- Left-aligned headings, Roboto, **weight 300, 32 sp, line height 48**.
- “Photos”: left 29.2 dp, top 95.5 dp.
- “Albums”: left = 29.2 + width of the word “Photos” + **18.8 dp gap**.
- Active heading colour = theme text (`#eee`), inactive `#777`.

**Collapsed (p = 1), scrolled more than 96 dp:**

- Centred compact row. Font size **5.78 %** of app width, **weight 500** (the weight switches from 300 to 500 when p reaches 0.5), line height **6.88 %** of width, top **5.92 %** of width.
- “Photos” left edge at **28.2 %** of width, “Albums” left edge at **52.7 %** of width.
- Active colour `#168cf0`, inactive `#777`.

**In between:** every property (top, left, font size, line height, colour of the active heading) interpolates linearly with p, live while scrolling. No stepping.

**Buttons on the heading row** (each a 40 dp circular icon button, pressed state = surface-colour circle):

- Settings gear, always, right edge 8 dp from the right.
- 48 dp from the right edge: on the Photos tab a **grid-size button** (photos icon; tapping it steps the columns 3, 4, 5, 6, 7, 8 and wraps back to 3); on the Albums tab a **sort button** (sort icon).
- Vertical position: top = 99.5 dp when expanded, moving to (9.36 % of width minus 20 dp) when collapsed, interpolating with p.

### 5.2 The Indicator (highlight on the active heading)

- The active heading is drawn bright, the inactive one dim, through a **sliding band**: the band covers the horizontal span of the active heading (left edge to right edge of the word) and slides between the two headings as the tab changes.
- The band keeps **constant brightness**. During a swipe the band follows the finger, so mid-swipe half of each heading is lit (each word is lit exactly where the band overlaps it). If the finger stops, the band stays where it is.
- Implement it as one band span `[L, R]` that interpolates between the Photos word rect and the Albums word rect by the swipe progress s (0 = Photos, 1 = Albums); text inside the band is the active colour, outside it `#777`. In Compose, draw the two words with a horizontal gradient brush or a clip layer.
- The collapse progress p keeps interpolating live during the swipe: while the pages travel, p goes from its starting value p0 to 0 proportionally to the swipe progress q (that is p = p0 × (1 − q)), so the next page’s heading layout is already correct when it arrives.

### 5.3 Pager behaviour

- **Swipe**: both pages follow the finger in real time (the neighbour page is composed and slides in alongside). Start condition: after 8 dp of movement, the gesture must be horizontal-dominant (|dx| > 1.2 × |dy|) and in the correct direction (on Photos only a leftward swipe starts it, on Albums only a rightward swipe). Otherwise the gesture is a normal vertical scroll.
- **Commit** on release if the page travelled more than 33 % of the width, or velocity exceeded 0.45 dp/ms with more than 30 dp travelled. Otherwise snap back. The settle animation is 220 ms ease-out, and the headings finish interpolating in the same 220 ms.
- **Tap a heading** that is not active: animate to that page, same 220 ms slide. **Tap the active heading**: smooth-scroll that list to the top.
- A second finger, a long-press, an album drag, or an active pinch cancels the pager gesture (snap back).
- The page you arrive on starts scrolled to the top.

## 6. Photos tab

- Content: every non-trashed photo from albums whose **Show in Photos** flag is on (default: Camera only), newest first. An empty result shows the centred muted text “Nothing here yet.” (60 dp top and bottom padding, 24 dp sides).
- Grid: `columns` equal columns (default 4, range 3 to 8), 2 dp gap, square tiles, full width, no side padding.
- **Grouping depends on the column count**: 3, 4 or 5 columns group by **day**; 6 or 7 columns group by **month**; 8 columns group by **year**.
  - Day heading: “Today”, “Yesterday”, otherwise abbreviated weekday, day number and full month name in the device locale (en-GB example: “Sat 8 November”). No year in day headings.
  - Month heading: the full month name (“December”); photos from an earlier year get the year appended (“November 2025”).
  - Year heading: “2026”.
- Heading row: label at the left (13 sp, weight 600, muted), selection checkbox at the right (only while a selection exists). Padding 14 dp top, 16 dp left and right, 6 dp bottom. Each heading is followed by its own grid.
- Tapping a tile opens the viewer on that photo. The viewer’s photo list is exactly the list on screen (same album filter and the same order).
- Press feedback: the image scales to 0.97 over 0.15 s while pressed.
- Switching tabs always opens the destination list at its top.

## 7. Selecting photos

### 7.1 Entering and using selection

- **Long-press a tile (420 ms)** selects it and enters selection mode (short haptic tick). **Long-press a date heading (420 ms)** selects every photo in that group. Moving the finger before 420 ms cancels the long-press. A pinch, two-finger scroll or a resting second finger never starts a long-press, a tap or a selection.
- In selection mode a tap on a tile toggles it; a tap on a date heading toggles the whole group (all selected becomes none selected, otherwise all become selected). The checkbox at the right end of the heading shows the group state (empty or accent check).
- A selected tile: the image shrinks to 86 % with 10 dp corner radius and the cell behind it turns grey (`rgba(128,128,128,0.3)`); the tile checkbox shows the accent fill and check.
- System Back or the X clears the selection.

### 7.2 Top bar while selecting (copied from the owner’s reference screenshot; accent kept blue)

- The tab headings are replaced by a bar on the surface colour: a tri-state select-all checkbox button at the left, centred text “N selected” (19 sp, weight 500), an X button at the right. Padding 12 dp top and bottom, 12 dp left, 16 dp right. The bar fades and slides in about 0.16 s.
- The tri-state checkbox: check when every photo on screen is selected, minus when only some are. Tapping it selects all on screen, or clears the selection if all were selected.
- Content below the bar gets 64 dp of top padding.

### 7.3 Bottom action bar

Replaces nothing (there is no tab bar): it slides up 6 dp with a fade over 0.16 s. Background = page background, 1 dp top divider, buttons equal width, icon 26 dp over a 13 sp label in the text colour, padding 10 dp top and 12 dp bottom plus the navigation-bar inset.

- Normal photo selection: **Share, Move/Copy, Create, Delete, More**.
- In the Bin: **Restore, Delete**.

Actions:

- **Share**: the Android share sheet with the selected files (`ACTION_SEND` for one, `ACTION_SEND_MULTIPLE` for several), granting read access through content URIs.
- **Move/Copy**: opens the Move/Copy page (section 11.1).
- **Create**: bottom sheet “Create” with three rows: Collage, Slideshow, GIF. Tapping any row clears the selection, closes the sheet and shows the toast “Saved to Pictures/Created”. The prototype only fakes this; implement real output if feasible (Collage: a grid composite JPEG of the selection; Slideshow: a short video or an in-app timed slideshow; GIF: an animated GIF), written into `/Pictures/Created`.
- **Delete**: no confirmation. Plays the crumple-and-throw animation (section 12.1) from every visible selected tile into the Delete icon, then moves the files to the Bin, clears the selection and shows the toast “N moved to Bin”.
- **More**: bottom sheet “More” with: **Rename** (only when exactly one photo is selected), **Details** (always), **Set as wallpaper** (only when exactly one is selected).
  - Details sheet: title “Details”, rows “Selected” with “N photo(s)” and “Total size” with “X.X MB”.
  - Rename sheet: title “Rename”, a text field holding the current name (without extension), buttons Cancel and Rename (accent text). Empty names or names containing `/` or `\` show the toast “Enter a valid name”. Success: toast “Renamed”, selection cleared. The file extension is preserved; if a file with that name already exists in the folder, refuse with “That name is already used”.
  - Set as wallpaper: Android wallpaper chooser for that image (`ACTION_ATTACH_DATA` or `WallpaperManager`).

### 7.4 Bin selection

- **Restore**: plays the restore animation (section 12.2), puts the files back (bringing back a deleted album if needed), clears the selection, toast “Restored”.
- **Delete** (forever): plays the delete-forever animation (section 12.3), removes the files, toast “Deleted forever”. No confirmation dialog in the prototype (the animation is the feedback).

## 8. Zoom by pinching

The zoom level is the column count (3 to 8). It changes by pinching on any photo grid and by tapping the grid-size button (cycles 3, 4, 5, 6, 7, 8, 3, and so on). The Settings “Zoom level” row mirrors the same value.

### 8.1 What counts as a pinch

A touch sequence is a pinch only if **all** of these hold:

- exactly two fingers are down, and they started **60 dp or more apart**;
- each finger has moved **8 dp or more**;
- the two fingers moved in **opposite directions** (negative dot product of their movement vectors);
- the distance between them has changed by **18 dp or more**;
- the screen is a photo grid (Photos tab, Bin, or an opened album; not the Albums list, the Other Albums list or Settings).

Decided false cases: if both fingers have each moved more than 12 dp in the **same** direction (dot product above zero) the sequence is a two-finger scroll and can never become a pinch. One finger resting while the other moves never counts. A third finger cancels it. A pinch never triggers selection mode, a long-press or a tap, and taps are ignored for 400 ms after a pinch ends.

### 8.2 While the fingers are down

- The thumbnail size follows the fingers **continuously** (no stepping). Define a fractional column value: `raw = startColumns + ln(startDistance / currentDistance) / ln(1.22)`. Fingers moving together (pinch in) make `raw` grow (more, smaller tiles); spreading (pinch out) makes it shrink (fewer, bigger tiles).
- Tile size = `(gridWidth − (raw − 1) × 2dp) / raw`, and the grid shows `floor(raw)` columns of that size, so a little blank space at the right edge is normal mid-pinch.
- `raw` is clamped to 3 to 8. **Reversing is immediate even at the limits**: when you push past 3 or 8, reset the reference distance so that the next movement in the opposite direction takes effect at once (the anchor distance drags along).
- The date grouping changes live with hysteresis so it does not flicker: day grouping while `raw < 5.4`, year grouping while `raw > 7.6`, month grouping while `raw` is between 5.6 and 7.4; in the dead zones keep the current level. Regrouping reuses the same tile instances (stable keys) and animates them to their new place (about 150 ms) while the new date headings fade in over 180 ms.
- **Anchor**: the tile under the centre of the two fingers stays at the same screen position; adjust the scroll offset every frame to keep it there.

### 8.3 On release

Snap to `round(raw)` clamped to 3 to 8 over 200 ms (`cubic-bezier(.2,.8,.2,1)`), animating position and size of every tile. Save the new column count.

## 9. Fast-scroll bar

- On the right edge, a 40 dp wide strip. Visible only when the content is scrollable by more than 40 dp.
- Appears while the list scrolls (fade in 0.2 s) and fades out 1 s after scrolling stops. It is hidden during a page swipe.
- The thumb’s touch area is 40 dp wide and 56 dp tall; the drawn bar is 6 dp wide, fully rounded, muted colour, 5 dp from the right edge and 6 dp inset from the top and bottom of the touch area.
- Track: from 6 dp below the header (or selection bar) down to 8 dp above the bottom edge (or the action bar when it is shown). Thumb position = scroll fraction.
- **Dragging the thumb** scrolls the list proportionally (thumb centred under the finger). While dragged the bar widens to 10 dp, moves 2 dp closer to the edge and turns accent coloured. It stays visible while dragged and fades out 0.9 s after release. Touches on the thumb never fall through to the list.
- **Date bubble**: a pill to the left of the thumb (46 dp from the right edge), height 40 dp, 16 dp horizontal padding, fully rounded, dialog-surface colour, 15 sp weight 500 text, soft shadow (`0 2 10 rgba(0,0,0,.35)`). It fades and slides in 8 dp over 0.15 s. It shows the heading at that position (the last date heading whose top is at or above the scroll position plus header height plus 4 dp) and appears **only while the bar itself is being dragged**, never during ordinary scrolling. If a screen has no headings the bubble is not shown.

## 10. Albums tab

### 10.1 Layout (top to bottom, one scrolling page)

1. **Dock** (no heading). First tile **All Photos** (locked), then pinned albums (default: Camera). 3-column grid.
2. **“More Albums”** heading, then the More zone: regular albums, ending with the **Other Albums** tile (always last, shows the mosaic cover).
3. **Bin row** at the bottom: a 1 dp top divider, 8 dp margin above, a row with the trash icon, the text “Bin” with a small muted line “N items · kept for 30 days”, and a right chevron. Tapping it opens the Bin; Back from the Bin returns to wherever it was opened from.

Album tile: square cover (newest photo), 6 dp gap, name (13 sp, weight 500, one line with ellipsis), count (12 sp, muted, “N items”). Press feedback: cover scales to 0.97. Tap opens the album screen.

### 10.2 Sorting

- The sort button on the heading row opens a bottom sheet “Sort albums” with seven rows: “Alphabetical (A to Z)”, “Alphabetical (Z to A)”, “Date created (newest first)”, “Date created (oldest first)”, “Last updated (newest first)”, “Last updated (oldest first)”, “Manually”. The active row has an accent check at its right. Picking a row closes the sheet.
- Sorting is applied **inside each section** (the dock and More Albums) independently. **All Photos always stays first, and Other Albums always stays last.** Alphabetical comparison is case-insensitive.
- **Manually**: switching to it freezes the order currently on screen (in both sections) as the manual order. From then on the stored manual order is what is shown. Albums that appear later are appended at the end of More Albums (before Other Albums); pinning appends at the end of the dock.
- Manual order is persisted.

### 10.3 Dragging albums (long-press, then move)

Timing and gesture:

- Press and hold an album tile **0.2 s** (short haptic tick, 8 ms), then move more than 8 dp: the drag starts.
- If instead you hold perfectly still until **0.85 s**, the album gets selected and the select menu mode begins (section 10.4). Moving after the 0.2 s mark cancels the select timer. Moving more than 10 dp before 0.2 s cancels both (it was a scroll).
- **Only the first finger counts.** A second finger touching the screen must never take over, move or drop the dragged album. If the system cancels the touch after the drag has begun, drop the album where the finger last was.
- Not draggable: All Photos, Other Albums, albums inside the Other Albums list, and anything while an album selection exists.

While dragging:

- A floating copy of the tile (same size, 85 % opacity, scaled to 1.06) is centred on the finger.
- The section under the finger (dock or More) gets a **2 dp dashed accent outline** with 2 dp offset and 16 dp corner radius.
- A **blue insertion marker** (3 dp wide, 2 dp radius, accent colour, as tall as the album cover) is drawn in the gap where the album will land: 6 dp to the left of the target tile, or 6 dp to the right of the last tile if dropping at the end. It is shown only if the drop will do something (manual sort, or dropping into the other section).
- **The drop slot is the gap nearest the finger.** Compute it among the tiles of the section that can move (exclude All Photos, Other Albums and the dragged tile): find the tile whose centre is nearest to the finger; if the finger is left of that centre, drop before it, otherwise after it. This allows dropping before the first album, between any two, after the last, and into an empty section. Dropping in the dock always lands after All Photos; dropping in More always lands before Other Albums. The same function drives the marker and the drop, so what the marker shows is what happens.

On release:

- Same section, Manually sort: reorder.
- Same section, any other sort: ignore the drop and show the toast “Choose Manually to reorder albums”.
- Other section: move the album there at the dropped position (any sort mode). Toasts: “Pinned \<name>” when it goes to the dock, “Moved to More Albums” when it leaves it. Albums that are in Other Albums by rule cannot be pinned.
- The albums glide to their new places (240 ms) and the dropped album flies from the floating copy’s position into its slot.
- Released outside both sections: nothing changes.

### 10.4 Selecting albums

- Hold still on a tile for 0.85 s: it becomes selected (haptic 15 ms). Then tapping other albums toggles them. All Photos and Other Albums cannot be selected (tapping them in selection mode does nothing).
- Top bar as in section 7.2 (tri-state box, “N selected”, X). The select-all box selects every selectable album on that screen.
- Bottom bar: **Share, Delete, Rename, More**. Rename is greyed out (35 % opacity, disabled) unless exactly one album is selected.
- **Share**: shares every photo of the selected albums with the system share sheet.
- **Delete**: sheet “Delete N album(s)?” with the muted text “X photos move to the Bin and can be restored for 30 days.” and buttons Cancel and Delete (danger colour). Confirming fades the selected tiles out (0.15 s), moves the photos to the Bin, clears the selection, toast “Moved to Bin”. Only the contents are deleted; the folder stays (see section 17).
- **Rename**: sheet “Rename album” with a field holding the name, Cancel and Rename. Refuse empty names, names with `/` or `\` (“Enter a valid name”) and a name equal (case-insensitive) to another album (“That name is already used”). Success renames the folder on disk, updates paths, marks the album as just updated, clears the selection, toast “Renamed”.
- **More** sheet rows, each shown only when it applies:
  - “Select all”
  - “Move to More Albums” (when every selected album is in the dock) or “Pin to dock” (otherwise)
  - “Add to Other Albums” (when any selected album is not already in Other Albums)
  - “Remove from Other Albums” (when any selected album was added manually)
  - “Show in Photos” (when any selected album is not shown there) or “Hide from Photos” (when all are)
  - Toasts: “Pinned to dock”, “Moved to More Albums”, “N moved to Other Albums”, “Removed from Other Albums”, “Now shown in Photos”, “Hidden from Photos”. Each action clears the selection and closes the sheet.
  - Albums that are in Other Albums because of where they live cannot be removed from it; only manually added ones can.

### 10.5 Album screen and Other Albums screen

- **Album screen**: header with a back button, the album name as title (22 sp, weight 600), a grid-size button and the settings gear. Body is the same date-grouped grid as the Photos tab (all section 6 to 9 behaviour applies: selection, pinch, fast scroll). All Photos shows every non-trashed photo. Back returns to the Albums tab, or to the Other Albums screen if it was opened from there.
- **Other Albums screen**: header with back button, title “Other Albums” and the gear (no grid button). Body: the same 3-column album grid listing the Other Albums albums. Albums here can be opened and selected (the More menu works, including Remove from Other Albums), but cannot be dragged or pinned.

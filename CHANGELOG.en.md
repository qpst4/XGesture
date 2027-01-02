# Changelog (English)

All notable changes to XGesture are documented in this file, newest first.

This is the English counterpart of [CHANGELOG.md](CHANGELOG.md). Keep the version headers
(`## [x.y.z] - YYYY-MM-DD`) and the group headers (`### Added` / `### Changed` / `### Fixed`)
identical to the Chinese file so that the release pipeline can line up both languages.

Where the two files differ, `CHANGELOG.md` is authoritative.

## [1.99.11] - 2026-12-30

### Added
- Added top-edge docking to the Dock, with bottom, top, left and right dock positions, along-edge alignment and a vertical quick toolbar on side edges
- Added a Dock long-press menu switch for showing app shortcuts, off by default and requiring Shizuku/Root or default launcher permission

### Changed
- Improved pick result panel source tab and mode switching animations with a sliding indicator, shared text transitions and smoother height changes
- Improved the pick result panel glass, entrance expansion, text reveal and exit animations, and allowed capture during dismissal to expand back from the current position
- Adjusted the default pick result panel enter and exit animation durations for smoother expansion and collapse
- Upgraded the UI component library and updated the Home bottom navigation icon

### Fixed
- Fixed full-screen and transparent overlay windows turning white after window relayout
- Fixed the manual brightness slider range on devices with high-brightness mode (HBM) not matching the system manual brightness limit
- Fixed global touch gestures failing to recognize multi-finger gestures after native touch takeover was enabled
- Fixed Dock touch-through and collapse animation issues
- Fixed Dock position offset when expanding from the capsule after rotation
- Fixed pick result panel issues with body stretching on edit exit, OCR placeholder squeezing and invisible entrance expansion
- Fixed window focus being reset when switching the pick result panel between word-tap and select modes
- Fixed body height measurement in the pick result panel's select mode

## [1.99.9] - 2026-12-29

### Added
- Added To-Do items and a To-Do sidebar with independent task launching, lunar calendar and holiday hot updates, system calendar sync, detailed reminders, quick add and voice-to-todo (thanks @cszcszv163)
- Added an AI Services hub for connections, recognition scenes and OCR rules, with on-demand runtime engine downloads and dual-tier offline speech recognition models (thanks @cszcszv163)
- Added Shizuku/Root native touch takeover for edge trigger handles, the floating ball, corner wheel and Dock (with a dedicated Dock switch), keeping trigger regions synced with keyboard offset
- Added a translucent trigger-collection overview with slot trigger-mode switching and clear actions, and expanded side, top/bottom and floating-ball gesture pads
- Added horizontal swipe paging across major tabs and glass category pages, and adopted glass capsule tab rows in the preset library, built-in actions and action picker
- Enhanced pinyin and name search matching for apps and the preset library, extending search support inside the ring launcher and action picker
- Added a configurable primary-ring dimming level when expanding the second level of the Quick Wheel (thanks @looper-w)
- Added an opt-in "Direct volume level control" switch for sliding volume adjustments, off by default while preserving existing selections (thanks @fokgaho)
- Added a music recognition action entry and completed multilingual resources for preset shortcuts

### Changed
- Moved AI Services settings into the Extensions hub to simplify the home layout
- Unified the runtime engine and OCR model page design with separate model groups, refined delete controls and consistent spacing
- Updated the quick-input floating window and flow bar with a top drag handle and touchable bounds restricted to the visible bar
- Streamlined To-Do sidebar view switching and search, refining glass animations, calendar display and touchpad panel corner rounding
- Aligned the Dock quick-toolbar bottom gap and upgraded build dependencies and UI components

### Fixed
- Fixed "Disable triggers" not applying to the bottom trigger while the keyboard is open (thanks @alirexha)
- Fixed floating widget corner rounding and bottom clipping bleed on carrier usage cards (thanks @4Cwanzi)
- Fixed UI freezes and ANRs caused by cyclic references in custom widgets
- Fixed long-pressing the floating ball to open the ring launcher mistakenly entering edit mode when slots are unsaved
- Fixed adding voice packs removing an already-downloaded OCR engine and runtime conflicts between OCR and speech inference
- Fixed quick-todo keyboard summoning and refocus recovery issues, and resolved an action ID conflict for voice-to-todo
- Fixed background clearing of the icon cache, premature panel reveal after the screenshot shutter, and leftover touch interception after closing the corner wheel
- Fixed fullscreen gesture-layer idle hiding affecting drag-out feel, trigger gates dropping during reconfiguration, and choppy floating-ball dragging
- Fixed image collage resolution handling, direct image picking without pinned images, and TTS language voice selection
- Fixed To-Do select-all skipping completed items, cross-year calendar heading alignment, and default AI memo reminder handling
- Fixed Quick Wheel primary-dim slider missing values and jumping, and registered direct volume control preferences for backup

## [1.99.7] - 2026-12-25

### Added
- Added an "Add to home screen" entry for in-app shortcuts; pinned shortcuts follow name and icon updates and show a message when the shortcut is no longer valid
- Added fixed horizontal and vertical position offsets to the task switcher; the overlay position mirrors on the left and right sides and stays within the screen (thanks @BrookFeng)
- Added a touch cursor mode to the task switcher that amplifies finger movement and auto-scrolls at the visible list edges, with cursor scale and dwell timeout options, dismissing the panel when releasing outside the trigger side, or hiding the cursor on the other three sides while keeping the panel open (thanks @BrookFeng)
- Added custom icon options for image search and image sharing engines, including images, app icons and text icons
- Added folder browsing and creation to cloud storage settings, letting users choose the backup folder directly while preventing use of the root path
- Added QR code sharing and image import for cloud storage configurations, so an imported configuration can be reviewed before saving
- Added a fireworks lock screen animation style that can be selected or picked in random mode (thanks @4Cwanzi)
- Added instant favorite toggling, current-page select-all, and simultaneous search and multi-select to the floating clipboard (thanks @looper-w)
- Added a "Prefer scan in text area" option that shows scan results first when a QR code or barcode is detected; delayed OCR only fills in content, never overrides the chosen source, and preserves the edit mode when scan-first is active (thanks @4Cwanzi)
- Added a "Trigger centre" anchor for the Quick Wheel that fixes the center at the hit trigger's center regardless of press point or swipe distance, in both edge gestures and composite actions (thanks @looper-w)

### Changed
- Changed cloud backup lists to load on demand: removed automatic refresh and background toasts, keeping only manual and post-action refreshes while ignoring stale responses

### Fixed
- Fixed the Dock folder menu disappearing or switching to another icon when swiping up from a bottom-row icon
- Fixed search engines failing to launch a frozen or suspended target app; the target is now restored before launch
- Fixed per-app gesture profiles not applying keyboard trigger behavior and narrowing percentages, and touch triggers remaining visible on a disabled side while the keyboard is open
- Fixed action cells in widget panels ignoring taps and restored compatibility with previously saved action data
- Fixed the first WebDAV backup listing failing when the remote folder does not exist; the backup folder hierarchy is now created before listing
- Fixed the pick result panel failing to receive system Back in browse mode, occasionally losing Back handling, exiting the underlying app, or interrupting the keyboard while browsing
- Fixed floating clipboard bulk actions affecting hidden entries after switching sources, searches or categories, and partial delete failures still being reported as full success
- Fixed uneven random selection of lock screen animations after excluding the previous style

## [1.99.5] - 2026-12-24

### Added
- Added the "Carrier usage" widget for China Unicom, China Telecom and China Mobile accounts, showing balance, data and voice usage, with multiple saved accounts, refresh and a hide-phone-number option
- Added the "Brightness & volume" widget with brightness and volume sliders, auto-brightness and ringer mode switching, and horizontal or vertical layouts
- Added a Layout adjust mode to the widget panel for columns, total rows, visible rows, cell width, and top and left margins, with syncing of position and size or grid rows and columns to other panels
- Widget panel settings now include landscape options, with separate visible row count, cell width, and top and left margins for portrait and landscape
- Added widget stacking: drag a widget onto the center of another to stack it, swipe left or right in browse mode to switch, with loop cycling, drag reordering, add, eject, edit, delete and dissolve
- Added a widget cell configuration page to set separate tap and long-press actions and window modes, with sync and swap options
- Added multi-instance "Custom components": custom name, grid size, app label visibility and card background; add apps, actions, shortcuts and system widgets; supports floating preview, editing and deletion
- Added seamless circular paging to the widget panel and constrained dragging and layout adjustment to the configured total row count
- Added the "Interface theme" settings page with M2 accent colors, CMF, Material 3 (2026) and custom color schemes, light/dark previews, wallpaper color extraction and UI scaling
- App index customization can rename apps, change index icons, and add custom entries that run any action
- Added an action link generator to the External invocation help page: enter an action type and optional payload to generate and copy an `xgesture://` action link
- Opening a link now restores a frozen or suspended target app before launch so it can open normally
- Inject text now supports tag hierarchies and group and tag visibility management, selectable injection methods and priorities, plus fallback and timeout settings (thanks @cszcszv163)
- Added a regex trigger-word quick input floating window to Inject text with dragging, resizing and entry-height settings (thanks @cszcszv163)
- Search panel fixed items now support actions and shortcuts, with long-press small-window launch for shortcuts; the Fixed items picker can add actions and shortcuts and reorder them by dragging
- Added a default-on "Circular paging" switch to the quick launcher, wrapping seamlessly from the first page to the last and back (thanks @fokgaho)
- Added system toggle status feedback: a swipe-dismissable toast at the bottom after a toggle action and optional on/off dots on supported toggle icons, each with its own switch
- Added a shortcut badge visibility switch for the lightning badge across launchers, pickers and quick wheels
- Added drag handles to the region long-screenshot selection to adjust the horizontal or vertical capture area by dragging an edge
- Added Markdown sharing for rich notes: plain-text notes become Markdown files, and notes with images or audio are packaged as a ZIP with relative attachment references
- Link capsules now support "Multiple text matches" for regex rules, generating one candidate per match that can be run from "More"; rule names support action variable expansion
- Added a text source preference for text picking (Auto, Accessibility first, OCR first) and a minimal style for the Text/Screenshot tabs
- Added center positioning and a bottom margin setting for the extension panel
- Added a reverse swipe direction and a vertical card style to the app carousel
- Added the "Dock master switch" action and a default open tab setting for the sidebar
- Search history entries can now be deleted individually
- Aggregated image search engines now support custom icons

### Changed
- Aligned the Quick Share and Circle to Search action icon stroke weights, and switched Circle to Search to the same monochrome icon used by MiCTS
- Refined empty-slot visuals and toolbar vector icons in ring launcher edit mode
- Aligned widget panel dot-grid edges, icon font sizes and built-in card padding
- Local shortcut images are saved as private app copies and included in backup, with Quick Launcher references updated on save; orientation options now use a dropdown and image URL entry uses a form dialog
- Dock menus now support sliding to another icon without lifting and settle correctly on release
- The shortcut badge setting is now a positive show switch, related toggle feedback settings share clearer names, and the toggle status toast delay is shortened to 250 ms
- Long-pressing the search panel input without a selection now also shows Paste and Select all

### Fixed
- Fixed Circle to Search not triggering on Android 17 or China HyperOS due to hook compatibility issues (thanks @susan8991)
- Fixed Dock position, toolbar and popup layouts under Arabic RTL
- Fixed language restoration, OCR and target-language matching for Arabic screen translation
- Fixed the Dock and its popup menus still showing the old language after changing the in-app language
- Fixed the first combined search in the search panel clearing image search mode
- Fixed floating-pointer real-time scrolling stopping after the first movement
- Fixed a lost tap on the first edge release in floating-ball joystick hold mode
- Fixed the missing title top bar on a single-panel quick launcher and automatic removal of a newly created empty panel
- Fixed edge-flush message cards exposing the next line or clipping text at the bottom (thanks @4Cwanzi)
- Fixed Quick Wheel secondary-level editing where the blank/deletion controls covered the secondary container, and the full-circle secondary level not mirroring the primary side (thanks @looper-w)
- Fixed the selection toolbar remaining hidden after long-press text selection when "Show editing capsule on select-all" is off
- Fixed "Simulate key event" doing nothing when tapped in the action picker
- Fixed the launch window mode and clone selection being lost after saving composite actions (thanks @fokgaho)
- Fixed per-app shake actions being truncated when they contain launch window modes, shortcuts or composite steps (thanks @fokgaho)
- Fixed unsaved steps in the composite action editor being lost after returning from the action picker, shell command or simulated key event subpages (thanks @fokgaho)
- Fixed the widget component parameter being lost when an action link fails and falls back to the detail page
- Fixed the widget panel not making way when dragging down onto large widgets, not restoring the reorder preview after leaving a stack target, and having no valid drop position in dense layouts
- Fixed icon order becoming scrambled when dragging an icon across cells in a widget panel row
- Fixed the widget panel scrolling back to the top after adding a widget
- Fixed nested scrolling and icon refresh in custom components
- Fixed both upper and lower touch buttons moving with the keyboard; only the left and right buttons now follow it
- Fixed toggle state reading for the hot news action
- Fixed OCR-first text picking showing "No text recognized" and closing the panel before OCR results arrive
- Fixed live refresh of data, voice and SMS usage in the China Mobile "Carrier usage" widget

## [1.99.0] - 2026-12-20

### Added
- Added the "Circle to Search" action, Quick Settings tile and settings page: trigger Google Circle to Search through a MiCTS-compatible LSPosed pipeline, with configurable trigger delay, trigger service, vibration, long-press on the navigation bar or Home key, and device spoofing
- Added the "Select to Speak" action to show or hide the system Select to Speak control panel
- Added the "System QR scanner" and "Quick Share" actions
- Added the "Text editing" action group and a floating editing toolbar that does not steal focus, with cursor movement, word or paragraph navigation, select-before/after-cursor, clear, delete, undo and redo; the toolbar can be dragged, collapsed and switch to the floating clipboard
- Added the "Photo collage" component and "Pin collage" action with horizontal, vertical, multi-column and long-image layouts, adjustable gap, corner radius, background, alignment and scale, plus pin, edit and save-to-gallery support
- Added the Toast history page, reachable from the notification filter box menu, to review recent standard text toasts and clear them; records and cleared state survive restarts
- Added the rule dispatch "Long-press text trigger": long-press any text to match rules and show floating capsules, with a configurable long-press duration; floating capsules now match whole plain-text and mixed-text rules
- Rules can enable "Write to clipboard on long-press trigger" to write matched content from a template and pass the written content to Shell actions as an environment variable
- Added the "Actions & components" section to the search panel, searching built-in actions, composite actions, gesture macros and widget components with aliases, full pinyin, initials and common synonyms (thanks @4Cwanzi)
- Added the "Actions & components" settings page to set aliases, hide entries and choose whether to open configuration, filter entries by state, and show results as a list or icons (thanks @4Cwanzi)
- The search panel now has independent switches for the "Actions & components" and "Search engines" sections, plus a "Show the editing capsule on select-all" switch (thanks @4Cwanzi)
- Screen drawing can now restyle and resize a selected shape or text, including colour, stroke width, fill colour and size, with delete, rotate, copy and stretch corner handles, rotation in both orientations, tap-to-deselect and per-tool colour memory (thanks @cszcszv163)
- Pin text boxes and image-text frames gain a free resize handle at the bottom-right corner (thanks @looper-w)
- Clipboard multi-line cards gain galleries, image/text ordering, expand and collapse for long content and multiple images, and image-targeted preview positioning (thanks @looper-w)
- The drag flow bar gains settings for transition zone, transition duration, engine entrance animation, dynamic tracking, handle length and offset, grid rows and columns, default expansion, ring capacities and built-in action icon tint (thanks @cszcszv163)
- Added the "Shadow display" switch to turn floating window shadows on or off globally (thanks @4Cwanzi)
- Added "Fog" and "Haze" icon plate styles and an icon fill scale that applies only to circular icons (default 110%) (thanks @4Cwanzi)
- The ring launcher's handwriting search button is now positioned by horizontal and vertical percentages (thanks @4Cwanzi)
- Added a handwriting model download entry below the ring launcher's handwriting search
- The Inject text panel now follows the system light/dark theme or a custom tint, with adjustable panel height, top offset and group row count (thanks @cszcszv163)
- The quick launcher now has a merge zone and transitions while dragging icons
- The Dock can now be hidden per app, and a Dock vibration switch has been added
- Added the LSPosed SMS interception switch: verification codes can be extracted independently from SMS, with notification capture retained and cross-channel de-duplication (thanks @susan8991)
- Text icons in the quick wheel now use the shared layout: up to 4 characters, with 3–4 characters split into two centred lines (thanks @cszcszv163)
- Improved the corner wheel's slide-out, layered relay and exit animations

### Changed
- Renamed "Side panel" to "Sidebar"
- Merged clipboard settings into "Sidebar · Clipboard" with "Monitoring & preview / Paste to input field / Clipboard history" sections; removed the master floating-clipboard switch and enabled it by default, with automatic migration for old settings
- Unified action and launcher icons: Open link, the composite action library, quick launcher, honeycomb launcher, ring launcher, widget components, widget panel and the Dock minimize button now use new icons
- Reorganized action categories: QR scan and payment code belong to "Screenshots & recognition" (placed last), clipboard word picking to recognition, paste to input, and Quick Share to navigation & system; added the "Scan & payment code" group
- The blue dot on built-in actions now means "has configurable options", and second-level configuration entries now cover the quick launcher, ring, honeycomb, widget panel and floating extension panel
- App search now uses the same subsequence scoring as "Actions & components", supports full pinyin and initials with contiguous matches preferred, and no longer matches package names (thanks @4Cwanzi)
- Moved the Toast history entry to the notification filter box menu and removed the old entry from the extensions hub
- The clipboard "Paste" action now reuses the existing clipboard paste action and remains compatible with old bindings
- The search panel now reapplies the input field behaviour (Clear / Select all / Keep) every time it opens
- The screen control panel now supports dark theme with updated icons and fades out on close; copy preview and screen-draw pop-ups now use native blur transitions
- The drag flow bar now slides in and out when expanding or collapsing, and its built-in icons and tint follow the new style (thanks @cszcszv163)

### Fixed
- Fixed the drag flow bar not dismissing immediately after a drag target is hit (thanks @looper-w)
- Fixed buffered or failed touch injection in root mode for global long-press drag and long-press text triggers, and touch streams not rebuilding after switching privileged mode
- Fixed verification code extraction when the system truncates the notification text, with date/time exclusion and Unicode digits (thanks @susan8991)
- Fixed occasional lost taps when releasing the floating pointer in click-and-close mode
- Fixed the floating capsule "maximum visible" limit not counting all candidates, summary caps losing plain-text rules, summary capsules being treated as link targets, and long-press triggers ignoring the notification switch
- Fixed the radial compass collapsing the action menu when passing through its centre; the ring touch region now includes the centre, and the first ring's default capacity is now 8
- Fixed drag flow auto-tracking not collapsing after leaving the bar, snapping back to the side during long drags, the sidebar filling the whole screen under full-screen tracking, and floating windows lingering after edge-switch races
- Fixed insufficient sidebar width and expanded height clipping icons and text, and label cells not using the real line height
- Fixed clipped bottom cards on widget detail pages and collage controls being pushed out of view on narrow windows or with large font sizes
- Fixed unresponsive taps or long-presses, missing results when only the "Actions & components" section is enabled, and "Open configuration" crashing, opening the wrong page or being blocked by background launch restrictions (thanks @4Cwanzi)
- Fixed floating components such as the clipboard being closed together with the keyboard when run from the search panel, and input field behaviour not reapplying on a reused panel (thanks @4Cwanzi)
- Fixed the "Search engines" switch affecting pinned apps, and inconsistent visibility and activation for the "Show the editing capsule on select-all" switch (thanks @4Cwanzi)
- Fixed quick-wheel edit-mode drag reordering swapping the last and second-last slots, blank placeholders being treated as configured items, and reordering starting before touch slop (thanks @looper-w)
- Fixed the order of the date and status icons in the clipboard multi-line list header (thanks @looper-w)
- Fixed screen-drawing issues: colour changes not refreshing the selected shape, remembered colours not applied on reopening, colours reset on tool switch, selection lingering after undo or delete, broken number and corner handles, the panel not expanding upward, and the drawing toolbar appearing in long-press drag previews (thanks @cszcszv163)
- Fixed the quick launcher folder losing outer-panel blur after opening, crashes while closing the screen translation bar, and blur-related crashes in software-drawn surfaces such as the clipboard window
- Fixed the ring, honeycomb and carousel launchers opening on the wrong edge when triggered from the quick launcher
- Fixed the quick launcher moving up with the keyboard, losing its input session, and misbehaving text arrow keys
- Fixed Dock toolbars and popup windows being covered by other floating windows when shown
- Fixed the widget ball and the expanded panel sharing position memory, which caused jumping on collapse or expand
- Fixed the text editing toolbar not leaving the screen, jumping after collapse or expand, and clear/undo/backspace-swipe-up delete failing or not undoable in some editors
- Fixed unexported search pages sometimes failing to launch in a floating window
- Fixed clipboard window long-press drag and blur exit, and falling back to share when drag is rejected or fails to start
- Fixed drag-to-hide and share fallbacks for Trending, AI translation and reverse image search
- Fixed the hot news floating window and widget panel staying open after a story was opened
- Fixed cloned apps missing from the T9 launcher and Dock lists, and inconsistent foreground-target detection
- Fixed the clipboard link capsule's "Choose manually" not opening the app picker directly
- Fixed history timeline lines and card start positions not aligning, and the line not being continuous
- Fixed bottom clipping caused by nested scrolling in the T9 launcher, notification center and system status settings pages
- Fixed text edit actions reporting failure when the selection was already the target range

## [1.97.0] - 2026-12-15

### Added
- Added a global floating Dock with an app drawer, pinned quick actions, recent apps, and an extras toolbar (thanks @yarny89)
- Added the "Inject text" action, grouped snippet library, and floating panel with placeholder support (thanks @cszcszv163)
- Added handwriting search to the ring launcher (off by default) to look up apps and actions after downloading the recognition model (thanks @4Cwanzi)
- Added the "Screen color picker" action (thanks @cszcszv163)
- Added clipboard link capsules: display side capsules when a copied link matches dispatch rules, emit multiple capsules sequentially on multi-rule matches, and configure capsule appearance and limits (thanks @cszcszv163)
- Added "Jump / Rule" mode switching and scheme handler app detection to the link picker
- Added a multi-line list style, batch cleanup panel, and bottom type filter bar to the floating clipboard, with source app detection/filtering, configurable tap actions, and reverse order (thanks @looper-w)
- Added built-in Sogou search to aggregated reverse image search
- Added a "Background" tool to screen drawing with full-screen frosted glass or solid fill, plus runtime text style editing for selected text (thanks @cszcszv163)
- Added per-mode selection frame parameters (text, node highlight, screenshot) to the floating pointer with adjustable dash flow speed and corner radius (thanks @cszcszv163)
- Added quick slider tap actions in the extension panel to open the system volume panel or toggle auto-brightness, and removed the 8-item cap on pinned quick apps
- Added ring spacing and icon size controls to the radial compass (thanks @cszcszv163)
- Added long-press copy and paste on edge gesture rows (thanks @cszcszv163)
- Connected side panel blur to global backdrop and dim settings with four modes: Off, All, Background only, and Panel only
- Added a ring launcher option to hide secondary badges, a long-press edit/delete menu for the widget list, a "Clear selection after copy" toggle, and removed the 8-item cap on pinned share targets
- Added Pinyin initial search to settings search
- Added an accelerated mirror (mirror-first with official fallback) for native engine pack downloads

### Changed
- Switched the default app icon to the "Short arms" theme and unified all 7 icon sets with superellipse geometry and adaptive cropping
- Reorganized the Library tab into a Hub layout, reordered sidebar and launcher entries, added a "Trending" entry to the extensions hub, migrated gesture macro entries, and restored the "Widget components" group in built-in actions
- Switched "Nearby Share" to system "Quick Share"
- Consolidated three-state text-picking hint styles into "Text picking → Hint style" and changed the default hint badge text colour to white
- Switched vertical long screenshots to the new stitching engine and adjusted stitching entry points
- Adjusted the ring handwriting search bar to avoid overlapping the ring, redesigned its four action buttons, and aligned long-press open behavior with the launch strategy
- Adjusted the text-picking panel to float above the keyboard instead of dismissing the input method (thanks @cszcszv163)
- Unified hint rings and action icon plates under the panel mask geometry, with progress starting from the top center (thanks @4Cwanzi)
- Reduced pick-result panel reveal latency and optimized responsiveness and audio release to prevent stutters
- Improved notification history saving to prevent file corruption from clearing records, and stopped skipping the app itself in "Previous app" switching

### Fixed
- Fixed lingering touch-blocking overlays after multi-finger interruptions during text picking, extending multi-finger exemption to the floating ball and pointer
- Fixed missed touches and stale window counts when floating windows were detached by the system without reattaching
- Fixed screen-off transition animations being interrupted by rapid taps or click-through events
- Fixed releasing a continuous trigger prematurely closing the newly opened task switcher panel, and fixed the floating ball disappearing after releasing in place from a ring launch (thanks @4Cwanzi)
- Fixed in-place highlight and remaining-slot auto-fill anomalies in ring handwriting search
- Fixed chat images and stickers being dragged as text instead of image crops
- Fixed the floating clipboard failing to reset to the "All" category on open and swallowing consecutive real copies after writing to the clipboard (thanks @looper-w)
- Fixed link capsules failing to re-evaluate rules after short-link resolution and spinning indefinitely on multi-rule matches
- Fixed unresponsive shake pinned overlays and unresponsive "Run shell command" and "Simulate key" actions in composite actions (thanks @cszcszv163)
- Fixed freeform window launches ignoring bounds when reusing existing tasks on certain systems
- Fixed the quick tools panel failing to reopen during collapse animations and fixed a timer leak in sidebar auto-collapse
- Fixed gesture "Back" failing to close the pointer text-picking panel and fixed out-of-bounds crashes in selection and cut/paste operations (thanks @cszcszv163)
- Fixed missing touch-through selection and reference frames during vertical long-screenshot capture
- Fixed the input method immediately collapsing inside the drawer and input flickering in the rule live-test panel (thanks @cszcszv163)
- Fixed the missing icon on the "Inject text" extension entry, crashes when opening certain component detail pages from settings search, and crashes on short windows in widget detail previews (thanks @cszcszv163)
- Fixed background rendering issues on built-in components and side panels when overlay blur is disabled, and fixed dialog button styling in the ring sync prompt
- Fixed panel paging and full-page scrolling not working in built-in widgets

## [1.95.0] - 2026-12-11

### Added
- New "Widget components" gallery: browse every built-in component in one place, preview it, adjust its grid and settings, and copy its deep link
- New built-in "T9 launcher" component: nine-key and double-pinyin search, swipeable category pages, favourite apps pinned on top, and a pull-down recent-apps row
- New built-in "Notification center" component: a 24-hour notification timeline grouped by app or flat, with source filters, a long-press menu and one-by-one clearing
- New built-in "Clipboard" component: single-line and multi-line cards, search, multi-select and image preview, with pinning, paste, share, translation and word segmentation
- New built-in "Trending" component: multiple trending boards and custom RSS feeds, favourites, a detail page and search, with the widget tinted by each source's accent colour
- New built-in "System status" component: CPU and memory monitoring, a process list and one-tap cleanup, with per-app force-stop (needs root or Shizuku)
- New built-in "Image search" component: pick from the gallery, a screenshot, the clipboard or a drop, then search on Sogou, Yandex, Google and others
- New built-in "AI translation" component: standalone input, clipboard paste and multi-language translation, with a shortcut into screen translation
- Built-in components are available from the widget panel, the action picker and Library, with Library and the action center listing each component separately
- Long screenshots gain region selection with square, circle, triangle, heart and star crops, plus horizontal stitching
- Long screenshots offer manual, semi-automatic and automatic pacing; the capture bar can add a page, finish or cancel, and the result page zooms before saving or sharing
- New screen-off transition styles: mosaic, flame and glass shatter, plus "Random" to play a different style each time
- New ongoing notifications for keep-screen-on and timed reminders, with a countdown and a cancel button
- New auto-fill blacklist: empty slots in the corner wheel and the ring launcher skip the apps you exclude
- The floating ball's gestures can be configured per app
- Smart screenshot can drag a long-pressed selection straight into another app
- The pin toolbar gains "Paste", and text pins can be edited in place
- Screen drawing gains a remembered default shape and a text background colour
- Action links run on open, the detail page runs the current configuration in one tap, and a copied link carries the current parameters
- Link history keeps the full chain: the list shows how many hops a link took and the detail page lists each hop's rule and result
- The quick launcher leaves edit mode when you long-press empty space
- New app icon (lime X) with two more icon themes, circle hole and short arms (7 in total); the launch animation differs per theme
- The message reminder gains an "Open notification center" action
- The widget panel editor gains "Tidy" to gather scattered components

### Changed
- Long screenshots use a new stitching approach that keeps each page's app bar out of the image and lines up seams more accurately
- Flame and glass shatter now burn and break the real screen, falling back to the original effect when a frame cannot be captured
- Screen translation lets you pick the source and target language, reflows the translation by paragraph, drags it out with a long press, and gives its control bar a frosted-glass look
- Cloud models are maintained as a catalogue; OpenAI defaults to GPT-6.1 Terra and deprecated models migrate automatically on launch and backup import
- Built-in component floating windows share one shell: drag by the top three dots, swipe up to close, resize from the bottom-right corner, with size and position remembered per component
- Built-in component floating windows are pinned by default, and auto-close no longer closes a pinned window
- Trending drag previews become a 1:1 snapshot of the pressed row
- Clipboard paste collapses the window first so focus returns to the target input field
- The clipboard settings page shrinks to 6 items, the old clipboard window is retired, and the keyboard and gesture entries use the built-in component
- The add pages of the quick launcher, quick wheel and widget panel share a glass tab bar
- Selector pages use one horizontally scrollable capsule tab row
- Slot editing in the corner wheel and the ring launcher keeps only the full-page editor
- The pin toolbar sits right below the pinned content, and the delete target matches the height of the other targets
- Library's floating button becomes glass, its in-app link and shortcut entries leave room for the bottom bar, and long-pressing an in-app link opens it in a floating window
- In-app links prepare the floating-window task before launching, so the first window opens faster
- The launcher's bottom-row icons become line art and the open button is drawn in two colours
- The About page icon follows the icon theme
- The link dispatch template now also carries Shell actions and the separate external-trigger switch is gone; non-open actions in old configurations map to Shell commands and migrate automatically
- The widget panel no longer jumps back to the top when entering edit mode
- The segmentation panel loads large text on demand, so scrolling stays smooth
- Floating panels cache their foreground and IME checks, so they take presses and reflow faster

### Fixed
- Fixed accessibility features failing silently with no notice when the system stops the service or deletes its entry
- Fixed entries deleted by the system not being written back while keep-alive is on
- Fixed the daemon becoming unresponsive in root mode when its version is too old, and the main process crashing when the daemon disconnects
- Fixed the root daemon being judged failed before it finished starting
- Fixed root state not being re-checked after returning to the foreground
- Fixed timed reminders failing to create the system countdown in the clock app
- Fixed the "Jump to Activity" engine going full screen on long press when it targets a non-exported page, instead of honouring the floating-window setting
- Fixed the quick wheel's "direct trigger" needing the finger to move and disappearing on release
- Fixed changing the multi-touch trigger area deleting other recorded single-finger gestures
- Fixed external calls to the quick launcher, quick wheel and widget panel opening the action page instead of running directly
- Fixed actions fired as a screen opens being treated as background starts and dropped
- Fixed the quick launcher's add page losing its top bar, back handling and paging after returning from the background
- Fixed the text-picking panel not closing on a gesture back
- Fixed the text-picking panel being pushed up by the keyboard when not editing
- Fixed the widget panel registering a long press on a swipe in edit mode and the component jumping on release
- Fixed occasional crashes when closing a component's floating window
- Fixed the extension panel capturing itself in its own screenshot
- Fixed the transparent clipboard window swallowing touches so the app underneath could not be used
- Fixed the flow bar accepting drags only inside a rectangle, so drags near the edge did not work
- Fixed screen-off transition styles 6–9 being reset to an older style
- Fixed an unresponsive overlay window being retried forever, so the gesture animation never appeared
- Fixed long screenshots stitching each page's app bar into the image, misaligning seams and repeating content
- Fixed long screenshots getting stuck after the system closed the overlay, with no way to start one again
- Fixed the race between tapping and waiting in long screenshots' "add a page"
- Fixed long screenshots consuming huge memory on very long captures until they crash
- Fixed the offset of shape crops in long screenshots
- Fixed the long screenshot selection toolbar buttons shifting when their labels changed
- Fixed the clipboard creating entries nobody copied on some devices
- Fixed component floating windows not remembering their position and ignoring the pin state on close
- Fixed Trending failing to open when the system blocks cleartext HTTP
- Fixed dead zones at both ends of the floating ball's position slider, and the ball showing only a corner when docked
- Fixed failures importing external extraction rules, and Shell rules that could not run their test
- Fixed the screen control jumping when collapsed by dragging, and its handle and dots not following dark-mode colours
- Fixed two dialogs closing without their exit animation
- Fixed apps failing to open when their direct floating-window launch failed, with no fallback
- Fixed parts of the UI not following a system language change until the app restarted
- Fixed the bottom and top trigger editors writing their titles on the wrong side
- Fixed wrong haptics when the quick launcher enters and leaves edit mode

## [1.90.0] - 2026-12-05

### Added
- New "Library" page: the bottom-bar "Messages" slot becomes "Library", with segmented tabs for actions, shortcuts and in-app links; returning from a sub-page keeps the segment, and message reminders, notification filter and verification codes move into Extensions
- Library actions are grouped by panels & launch, navigation & system, toggles & adjustments, capture & recognition, advanced tools and entry-only; each category is split into functional groups, search covers all categories, and empty categories are hidden
- The action picker, the add pages of the quick launcher and widget panel, and the quick launcher folder add page share the same categories, with entry-only actions listed first
- New screen-off transition animation: fade from the edges, top to bottom, closing from both ends, blinds, shrinking circle and power-button collapse, with a 1–3 second duration and a preview
- New "Page transition" setting: Miuix slide or AOSP card, the latter with fade-in and scaling on gesture back
- "Previous app" gains task-level switching: returns to the existing task instead of relaunching, falls through to the next task when one was swiped away, and can be set to auto, task-level or relaunch
- Sliding to adjust volume can hide the on-screen panel while still adjusting volume
- While dragging in the flow bar, a second-finger tap switches between extracting text and converting to an image
- Text targets in the flow bar can be reordered by long-press dragging
- Pinned apps in the search panel become a grid that can be reordered by long-press dragging and removed one by one
- Remind actions accept custom preset durations and can hand off to the system timer
- New widget panel list page: pick a panel to edit, create panels and reorder them by dragging
- The widget panel editor gains follow-global-material, panel blur and dim
- The corner wheel gains appearance settings: follow global material, blur only inside the wheel, blur strength and dim
- Screenshots gain a "remove status bar" option and are saved to the Screenshots album folder
- Sharing an image from the flow bar can open a floating window by dwelling on the floating-window target

### Changed
- Collapsible settings rows expand by tapping the whole row, with no seam inside the card
- Card spacing is unified across the app; section titles no longer stack with cards, and the first card no longer sticks to the title
- Bottom bar icons are refreshed, and the classic bar uses a filled icon for the selected tab
- "Background keep-alive" moves below "Privilege channel"
- The top bar's progressive blur now stops at the bar by default
- The link dispatch settings page uses a tip card for its top description
- All icons become variable-weight symbols for more consistent weight
- The widget picker's tab row becomes a horizontally scrollable capsule
- Cloned apps' floating windows follow the same launch chain as the main instance, calling directly on root and falling back on failure
- Text targets in the flow bar show the matching search engine icon, and image targets prefer the current app's icon
- The widget panel add page title becomes "Add to panel"

### Fixed
- Fixed widget panel content disappearing beyond the third column when the column count shrinks (for example 5 to 2); items now reflow to lower rows instead of overlapping
- Fixed the corner wheel not showing app-level custom icons
- Fixed auto-filled corner wheels stuttering and failing to launch on release
- Fixed long-pressing for more than 2 seconds losing the release and freezing the quick wheel across the screen
- Fixed quick launcher panel order reverting after leaving the list
- Fixed the global long-press drag switch not taking effect immediately and dragging failing after unlocking
- Fixed native physical-key grabbing crashing the helper process repeatedly
- Fixed the clipboard floating window crashing when submitting a background task after being hidden
- Fixed the global copy toolbar turning black in dark mode
- Fixed text/image conversion not working when dragging from clipboard, quick notes, screen drawing and text picking
- Fixed the widget panel add page not recording the page id and always opening the first page with multiple panels
- Fixed screenshots including floating panels
- Fixed uninstalled apps leaving entries in the search panel's pinned apps
- Fixed the top-bar back button doing nothing on message pages opened directly from Extensions
- Filled in missing English, Japanese, Arabic, Spanish and Russian strings

## [1.88.0] - 2026-12-02

### Added
- New long screenshot action: starts scrolling and capturing automatically
- New Move Screen action: freezes the screen and pans it with your finger; the top loupe aims and release performs a tap, double-tap, or long-press at the crosshair, with adjustable move rate, hover menu, and hover delay
- New Xiaomi mini window action: pins the current app into a MIUI mini window at the top right, top left, or automatically by trigger side (requires Shizuku)
- New Global touch switch action: turns the Global touch master switch on, off, or toggles it, with an overlay showing the current state (requires root or Shizuku)
- New Wait action for composite steps, with a 0–10 second delay
- The composite action library now has a dedicated editor page for adding actions, inserting waits, reordering, deleting steps, and saving
- Global settings search in the home top bar: searches settings pages and individual settings, with full path subtitles and cross-tab navigation
- New brightness response setting with Linear (legacy feel) and Gamma (perceptually uniform) options
- New "Show adjustment panel" switch; when off, sliding to adjust brightness only shows the indicator
- The stash panel gains a height setting: full screen, compact, or custom height
- The image editor gains a "gradient background from the image" switch
- The search panel gains "Show pinned apps": when the query is empty, the engine area shows a pinned-app grid of up to 20 apps
- The search panel gains "Follow trigger side", aligning the panel to the side that triggered the gesture
- Corner wheel gains horizontal and vertical offsets; empty slots can show a "+" placeholder, stay transparent, or auto-fill with apps, and all empty slots can be filled at once
- The drag-drop wheel gains a base style, ring count, text labels, ring center (screen center / follow touch), and vertical offset
- The copy preview overlay supports long-press dragging, position memory, left/right mirroring, and a glass style
- Edge cards and side bubbles gain a glass style
- Side bubbles support a maximum width, size and edge-side segmented controls, content scrolling, and tap-to-expand
- New "Move bubble" action: long-press a side bubble and drag to reposition, then release to snap and save
- Message small windows can anchor to the bubble or card position
- The pick result panel gains a Custom placement with an adjustable bottom inset; when the inset is above zero it becomes a four-corner rounded card
- Pick result source chips support Pill and Plain styles
- Cloud translation supports a custom prompt saved per provider, with a generic template to load
- Multi-finger gestures gain a global "avoid screen edges" switch and an edge width setting
- The honeycomb panel now uses free placement: neighbors move aside while dragging, and a Tidy button is available
- Quick launcher slots can now add a quick wheel, while quick wheel slots still cannot nest wheels
- The quick launcher follows native reading order and paging in RTL languages
- Backup now covers link dispatch, composite actions, icon theme, shortcut icons and data sources, physical keys, search aliases, action detail settings, auto-update, and quick menu storage; the import preview shows per-source counts and sensitive-data hints
- Long-pressing and moving the floating ball now leaves it where you release instead of snapping to an edge; the appearance page gains a Custom position mode and a Horizontal position slider

### Changed
- The default "Panel opacity" for the overlay panel material changes from 30% to 61%
- The adjustment panel's enter duration changes from 180ms to 240ms
- The long screenshot toolbar becomes a bottom glass bar with status and controls on two rows, collapsing to one row when idle
- The long screenshot preview and seam pages use Miuix top bars and confirm dialogs, and gain a top-bar edit entry
- Action configuration for open link, composite action, macro, shell, key event, and shortcut now uses real pages, restoring normal back and transition behavior
- Expand panel slot editing moves to a dedicated page and restores the panel on return
- Quick wheel and quick launcher configuration pages move into in-app navigation
- Settings dialogs use the adaptive glass dialog and play their full exit animation
- The side bubble "marquee" setting is renamed "Content scroll", now described as one-line horizontal scrolling and multi-line slow scrolling, and moved before tap-to-expand
- Honeycomb editing drops the long press; moving past the touch threshold starts a drag, and preview icons are larger
- The quick wheel's bitmap, built-in vector, and text-icon transparency switches become independent peers
- Bottom navigation insets and Snackbar placement use measured system values
- Link dispatch, rule, and extraction rule page titles are included in settings search
- The default search engines are trimmed to 7 with DuckDuckGo added, along with Bing and DuckDuckGo icons (new installs only)
- Missing strings are added for English, Japanese, Arabic, Spanish, and Russian

### Fixed
- Fixed the Xposed input-layer takeover stealing the input filter slot, which broke click-through and delayed pointer injection by about one second
- Fixed settings search results returning to the wrong page
- Fixed settings search missing row titles on 44 settings pages and row indexes for link dispatch pages
- Fixed settings search indexing dialog rows and format strings as searchable text
- Fixed the right-anchored copy preview overlay being encoded as -0.0, which broke mirroring and glass layering
- Fixed the copy preview overlay sliding in from the top-left on its first appearance
- Fixed the copy preview overlay drifting when triggered again after a drag, and allowed dragging it to the edge
- Fixed side bubble content scrolling being forced to full width
- Fixed the search panel input behavior failing when opened, and the cursor landing at the end of retained text
- Fixed search panel candidate cards being cut off by the engine dock's top edge, replaced with a soft edge fade
- Fixed the quick wheel's grid, hit testing, and drag coordinates disagreeing in RTL languages
- Fixed the quick launcher's paging direction and hit coordinates disagreeing in RTL languages
- Fixed the quick wheel's pill group flickering when dragged to Delete, and locked the width during the drag
- Fixed honeycomb deletions pushing other icons and swapping icon identities, and removed the white backing and the white stroke on action icon plates
- Fixed honeycomb opening hold-to-slide from entries without a continuous pointer stream, which caused no response, freezes, or drift
- Fixed physical keys losing JNI to R8 in release builds, and action encode/decode mismatches
- Fixed composite action rows showing the default name instead of the composite library name
- Fixed the shake menu's menu picker dialog not appearing
- Fixed the screen drawing toolbar, option panel, and floating ball becoming transparent after panel blur was turned off, and the alphabet bar turning into a black bar
- Fixed the long screenshot confirm dialog missing a page backdrop, and the edit page's image scale and bottom spacing
- Fixed long screenshots failing without a message when the page cannot scroll or capture fails
- Fixed settings dialogs disappearing before their exit animation, and open-link and composite action dialogs closing early
- Fixed some settings dialogs falling back to the system dialog style without a page backdrop
- Fixed the home search layer animation and capsule material not matching the Miuix example
- Fixed edge triggers capturing gestures outside their configured range
- Fixed the expand panel not restoring after closing, and not dismissing immediately after a tap
- Fixed the action add page missing its secondary configuration dialog and misclassifying actions
- Fixed composite actions failing silently when a referenced library item no longer exists

## [1.86.0] - 2026-11-28

### Added
- Trigger settings can preview the trigger layout and show each trigger's position and index
- The quick wheel list supports a sort mode: enter it from the top-bar sort button, drag to reorder, and long-press for an edit / duplicate / delete menu
- The quick launcher list supports sorting and a long-press menu, and rows show custom panel icons

### Changed
- The create buttons in the quick wheel and quick launcher lists are now glass floating buttons, and the list leaves room for them
- Deleting a quick wheel or a quick launcher panel now asks for confirmation first
- The backdrop scrim default drops from 35% to 15%, and the density label is now "Panel opacity"
- Settings parsing moves off the main thread, so changing a setting no longer stutters
- Dialogs finish their exit animation, so content no longer disappears first
- Missing strings are added for English, Arabic, Spanish, Japanese, and Russian

### Fixed
- Fixed the quick launcher editor selecting the first panel after creating one, which added items to the wrong panel
- Fixed new quick launcher panels auto-filling default apps; new panels stay empty
- Fixed an empty panel remaining after creating one and going straight back
- Fixed the quick launcher editor waiting and spinning after a panel is created
- Fixed a new panel being removed as unmodified when only its custom icon was set
- Fixed quick wheel drag reordering jumping on release and stuttering before release
- Fixed the edge text-pick hint not following the selection's text or screenshot
- Fixed drag text picking in WeChat articles failing to select web text and falling back to screenshots
- Fixed the screen drawing toolbar showing only its first row after collapsing and expanding
- Fixed nested glass dialogs animating and rendering wrongly, plus lag in the icon picker
- Fixed the quick launcher list not showing custom panel icons on rows

## [1.85.0] - 2026-11-27

### Added
- Added a floating navigation action that shows a draggable back / home / recents button bar, expands toward the screen center, and follows light and dark themes
- Added composite actions that run several actions in order
- Added an action combo library with named save, reuse, edit, and delete, plus combo references that apply to every bound gesture when a combo changes
- Corner wheel ring sizes are now configurable per ring with a variable total, and slots support long-press drag reordering and sorting
- Corner wheel second-level menus can hold actions and apps
- Ring launcher slots can now be set to transparent (always empty) or auto-fill (recent apps) from the "None" menu
- Trigger button settings offer manual edge passthrough with Xposed module status hints
- Cycle input method supports a target input method and a rotation exclusion list that can skip voice input
- The floating clipboard, the Stash clipboard page, and the flash note page support multi-select batch deletion
- The search panel supports app aliases, and chosen apps can be hidden from a settings page
- Gesture macros support a global scope and an empty target app, and keep playing after switching apps
- Gesture macro steps support back, home, and recents
- Physical keys support separate action sets for screen on and screen off
- Pin controls sit in a fixed bottom bar, and pinned images can be rotated
- Text picking can auto-translate after choosing a language, and long-press switches pick granularity
- The pick panel adds a flat layout toggle
- A second finger can step back to text picking, and cancels selection during drag-pick
- Screen drawing adds a default tool setting that can remember the last used tool
- Quick wheel adds a "show top hint" toggle
- Global touch supports per-gesture names, enable and hint toggles, and long-press drag sorting
- The quick launcher is now a list page with a create button, and the panel limit is raised to 30
- Widget panels now support composite actions, open link, macros, and shell commands
- Custom shortcut icons are kept in corner wheel, ring launcher, and widget panel entries
- Overlay material settings split into "Panel material" and "Full-screen backdrop & scrim" cards, with separate panel glass, panel blur, backdrop blur, and backdrop scrim controls
- Global icon shape can be unified, and each launcher can still override it

### Changed
- A second finger on the floating ball and floating pointer now cancels and turns red
- The screen recording bar follows light and dark theme colors
- Screenshot restore delay is raised from 0.8 s to 2 s
- Quick launcher keeps drawing its action bar while the panel exit animation runs
- Quick wheel top-level containers support up to 64 items
- Corner wheel snaps into place on release
- Screenshots no longer include trigger buttons or the Stash docked handle
- Bottom sheets and bottom panels leave room for the three-button navigation bar
- The three-button navigation bar is fully transparent again
- Corner wheel and ring launcher highlights follow icon shapes, and hint plates are removed
- Search panel candidate icons follow the global icon shape, and search engine shapes are simplified
- Volume and brightness indicator bars draw their glass separately and read better in light mode
- Quick launcher page indicator aligns to the bottom of the last row
- Region pick restores its drag cursor after accessibility reconnects
- Open link, composite action, and macro pickers use adaptive glass dialogs with two buttons per row
- The search panel drops type prefixes, and aliases take priority over hiding
- Update dialog buttons support two-line labels
- Macro recording no longer requires choosing a target app first

### Fixed
- Fixed short presses on the corner wheel and global touch gestures triggering the wrong action
- Fixed message reminders intercepting every notification when no allowed app was configured
- Fixed transparent or unconfigured ring launcher slots still vibrating on hover and long press, and auto-filling after choosing "None"
- Fixed the full-screen capture window still taking touches after the corner wheel closes
- Fixed releasing normally on the input layer closing a pinned corner wheel
- Fixed the quick launcher editor container not opening, and stutter when the top bar enters or layout caches refresh
- Fixed the collapsed top bar state not syncing after programmatic scrolling, and the ring launcher slot page not locating the target category
- Fixed the floating ball being restored by self-healing during a screenshot
- Fixed broadcast timeouts from accessibility rebinding after an in-place update
- Fixed composite action separators conflicting with trigger button rules, which decoded two or more actions as no action
- Fixed macros without a target app failing the test run
- Fixed shortcut icons falling back to the app icon or the XGesture icon in some entries
- Fixed tapping blank space below text in the pick editor not showing the cursor, and a second finger failing to step back to picking
- Fixed glass warm-up and first-frame delay when the volume indicator bar expands its secondary bar
- Fixed Link Radar reporting the same link again when one region was contained in another
- Fixed screen drawing not following UI scaling
- Fixed the About top bar backdrop fading with the collapsed state
- Fixed the corner wheel editor panel being too tall with blank taps not focusing, and the pin bar being too tall with mismatched drag hint colors

## [1.80.0] - 2026-11-23

### Added
- Added link dispatch and Link Radar with short-link redispatch, direct app links, extraction rules, browser selection, simulation tests, and dispatch history
- Added import support for Gevo, LinkGo, and Yimo dispatch and extraction rules, plus Yimo search engine configs, with a preview before choosing what to import
- Moved search engine data management to the search panel, with JSON backup and restore for text engines, image engines, search groups, and members
- Added search groups that combine multiple search engines and support custom group icons
- Added dynamic shortcuts that pin activity shortcuts as system shortcuts
- Added global long-press drag and drop for images and text
- Added text-to-image and image-to-text actions
- Added a dedicated link extraction rules page with live testing, copy, and open result actions
- Added physical-dp free windows with compensation for Xiaomi system scaling so window sizes stay consistent across devices
- Added an "Installed apps" access entry to the Background & Permissions page
- Unified Miuix cards, glass containers, and elastic overscroll effects

### Changed
- Rule editor now uses a glass top bar and shows the rule icon beside its name
- Action search now matches action names and keywords only, not descriptions
- Sound mode is split into separate toggle, ring, vibrate, and silent actions
- Multi-touch trigger areas are now configured per gesture
- Ring launcher synchronizes recent apps on the first frame to reduce list jumps
- Alternative browser picker supports long-press to reverse the free window
- Action and slot pickers now use Miuix large cards with adaptive columns
- Reduced APK size by compressing DEX and native libraries and trimming unused resources
- Ring launcher auto-fill now uses system usage records to improve suggestions without elevated privileges
- Notification card menus and quick launcher icon selection now use glass popups
- Link dispatch rules are grouped into redispatch and jump sections, with long-press multi-select and drag reordering
- Extraction rule cards now use the standard card style

### Fixed
- Fixed activity image and file shortcuts failing with an operation error when launched from the quick launcher
- Fixed extraction tests still finding ordinary URLs when all extraction rules were disabled
- Fixed link redispatch simulation not showing the resolved link
- Fixed landscape trigger duplication, reappearing buttons, and delayed refreshes (thanks @Nihility)
- Fixed clipboard monitoring and module state detection after Xposed module hot reloads (thanks @Nihility)
- Fixed the search overlay back gesture not closing the panel or hiding the keyboard first (thanks @Nihility)
- Fixed search group imports creating duplicate members
- Fixed deleted or duplicated dispatch rules being restored by an old list snapshot
- Fixed ring launcher slots failing to unbind or losing the None action
- Fixed double indentation in activity shortcut sheets and misaligned margins on image and file editors
- Fixed top-level panels still using a light background in dark mode
- Fixed inconsistent card, tab bar, and background colors in the AMOLED black theme

## [1.70.0] - 2026-11-19

### Added
- Added Physical Key Assistant with single-press, double-press, long-press, and chord gesture mapping for Power, Volume Up, and Volume Down keys
- Magnifier supports independent full-screen follow-hand and local viewport zoom ratios with inline adjustments
- Floating pointer adds pinch-to-zoom (two-finger visuals) and smooth scrolling (flowing trajectory lines and axis lock)
- Floating pointer joystick adds a "tap on release, keep joystick" interaction mode
- Pick panel adds an image Edit button, tap actions, and in-panel language switching on long press
- Added Microphone Control action with toggle, mute, and unmute modes alongside a global floating indicator
- Added Cycle Keyboards action to switch between enabled input methods
- Added Portable Hotspot action with toggle, turn on, and turn off modes
- Added image and file shortcuts to activity shortcuts with direct opening and preview
- Long-press gestures support a continuous trigger mode
- Added trigger area constraints and keyboard avoidance policies to multi-touch gestures
- Added task list source and close behavior settings to the task switcher
- Quick wheel adds transparent containers, tint/intensity/feather background controls, text colors, and touch anchors (thanks @looper-w)
- Smart screenshot upgrades to drag-to-select free-form selection (thanks @susan8991)
- Upgraded UI components with liquid glass materials and bouncy overscroll effects
- Added Spanish (Español) language localization (thanks @Leostrange)

### Changed
- Merged privilege management and keep-alive settings into a dedicated Background & Permissions page
- Floating ball supports long-press dragging to any screen location with automatic edge snapping
- Added expandable search to the built-in Action Center
- Redesigned the ring launcher slot picker into a full-page glass list
- Shell actions deliver execution feedback strictly according to configured display policies
- Decoupled haptic feedback from the system tactile feedback toggle (thanks @looper-w)

### Fixed
- Fixed screen brightness slider failing to adjust system brightness
- Fixed layout clipping and overlaps in the text selection panel on landscape screens
- Fixed the search bar in the icon picker being covered by the category tab row
- Fixed occasional Root daemon deadlocks and cold-start race conditions on certain devices
- Fixed crosshair position offset when triggering text selection away from screen edges
- Fixed duplicate screenshot entries in the clipboard history (thanks @looper-w)
- Fixed pointer pinch-to-zoom and scrolling gesture interrupts

## [1.66.0] - 2026-11-13

This release rolls up the changes since 1.64.1 and fixes the brightness slider jumping back after a change.

### Added
- Toggle actions offer three modes: Toggle / Turn on / Turn off; Sound mode offers Cycle / Ring / Vibrate / Silent
- Added four toggles: Airplane mode, Location, Auto-sync and Dark mode
- Added a Volume bar (same as volume keys) action that shows the bar without changing volume
- The pick panel adds a Read Aloud button that speaks the text with the system voice
- Pick panel sharing can set a default app and send directly
- The pick panel adds a merge-links switch that keeps a whole link as one word
- Haptics are split into eight independent switches, including a long-swipe threshold, on a dedicated page
- Smart screenshot adds a free-form lasso selection
- The widget panel adds a show-icon-labels switch
- The open-widget-panel action can target a specific page
- Quick launcher and widget panel entry icons can be picked from the icon library
- The back capsule can be dragged to the screen edge
- Handles support custom appearance and images open full screen
- Shell command actions show their action name in the action catalog

### Changed
- The notification box becomes a timeline list, with channel IDs moved into a menu
- Add entry is now a full page shared by quick launcher, ring launcher and widget panel
- Ring launcher slot editing uses the same full page as the corner wheel
- The none ring slot is now the first entry in the action catalog
- Long swipe distance rises from 240dp to 320dp and is decoupled from the short swipe limit
- Pointer speed can reach 100% and shares one card with the travel range preview
- The shake settings page is regrouped
- Volume actions are renamed and share one icon set
- Home gesture, in-app shortcut and keep-alive entries use standard icons
- Liquid glass bottom bar and wide-screen nav bar icons are unified

### Fixed
- Fixed the brightness slider jumping back to the previous brightness right after a change
- Fixed alarm and media volume being swapped in the expanded panel
- Fixed volume up/down hitting an unrelated audio stream
- Fixed a crash from oversized clipboard entries
- Fixed a crash on first launch after upgrading from an older version
- Fixed restoring an old backup replaying every data migration
- Fixed memory spikes when decoding and drawing very large images
- Fixed the pick panel capturing itself into the result image
- Fixed a crash from duplicate entries in the Activity picker
- Fixed the media button flickering between volume and app icons in quick tools
- Fixed a crash on long-pressing page 2 of the widget panel
- Fixed quick reply giving no feedback after a successful send
- Fixed haptic feedback feeling muddy
- Fixed reversed Arabic text in picked words and OCR results
- Fixed the image share panel closing right after it opens
- Fixed the built-in share panel switch having no effect
- Fixed page index corruption after returning from quick launcher
- Fixed ring launcher radio rows not showing selection
- Fixed custom action icons not applying on the corner wheel
- Fixed triggers not coming back after rotating from landscape to portrait
- Fixed the ring shrinking when the float ball is not ready
- Fixed the free-form hint swallowing the first touch
- Fixed the centered pick panel being too short and clipping the search grid
- Fixed the file browser window staying open after handing off to another app
- Fixed some actions always running through Shizuku
- Fixed side notification cards never appearing again after an over-install
- Fixed screen-capture actions showing a toast capsule and including overlays in the screenshot

## [1.64.1] - 2026-11-11

This release fixes the 1.64.0 crash and summarizes that release's main changes.

### Added
- Added NFC and Bluetooth toggle actions that open system settings when unprivileged
- Global touch supports the Type A protocol, so older devices and some ROMs can read fingers
- Global touch can select the touch device and protocol manually
- Global touch status is now a diagnostics panel
- Added a pure-icon bottom bar to the pick panel, with buttons that can be reordered, hidden and reset
- Pick panel offers word granularity (words / characters) and text state options
- Activity shortcut icons can be selected from third-party icon packs
- Float ball slideshow intervals are now fixed steps from 10 seconds to 7 days

### Changed
- Settings pages follow Miuix conventions: two-option rows use segments, three-option rows use dropdowns
- Shake, swipe, corner wheel, global touch and floating pointer pages are merged into single cards
- The pick bar supports classic and pure-icon styles and applies the change immediately
- Settings section icons are drawn as vectors, so the package no longer bundles an icon font
- Single and double tap slots no longer list actions that can only be held
- Notification history grouping by app is off by default
- Triggers and the float ball now appear together, removing the roughly 9-second startup delay
- Resident graphics memory drops from about 205MB to 83MB and physical memory from about 511MB to 263MB

### Fixed
- Fixed the pick panel crashing with the pure-icon bar when no image share engine is configured
- Fixed back gestures and all overlays failing after the accessibility service dropped
- Fixed a cold-start crash from a null handler in the message overlay
- Fixed overlapping trigger windows after reconnect that broke tap-through
- Fixed the volume bar being covered by the float ball so the slider missed touches
- Fixed the whole shortcut list disappearing when system shortcuts are redacted
- Fixed a crash when opening image search from the pick panel
- Fixed a crash when editing a ring launcher slot

## [1.64.0] - 2026-11-11

### Added
- Added NFC and Bluetooth toggle actions that open system settings when unprivileged
- Global touch supports the Type A protocol, so older devices and some ROMs can read fingers
- Global touch can select the touch device and protocol manually, with auto mode sniffing the real event stream
- Global touch status is now a diagnostics panel showing the device, protocol and candidates, with a restart action
- Added a pure-icon bottom bar to the pick panel, with buttons that can be reordered, hidden and reset
- Pick panel offers word granularity (words / characters) and text state options
- Activity shortcut icons can be selected from third-party icon packs
- Float ball slideshow intervals are now fixed steps from 10 seconds to 7 days, using the system photo picker
- Settings backup now covers macros, clipboard, custom gestures, action icons and quick menus
- Added accessibility link diagnostics showing drop counts and recovery results
- Macro targets and macro tiles show the target app icon with a macro badge
- Corner wheel slot icons support multiple shapes

### Changed
- Settings pages follow Miuix conventions: two-option rows use segments, three-option rows use dropdowns
- Shake, swipe, corner wheel, global touch and floating pointer pages are merged into single cards
- The pick bar supports classic and pure-icon styles and applies the change immediately
- The hover duration slider on the trigger page moved to the bottom of the card
- Single and double tap slots no longer list actions that can only be held
- Notification history grouping by app is off by default
- Triggers and the float ball now appear together, removing the roughly 9-second startup delay
- Resident graphics memory drops from about 205MB to 83MB and physical memory from about 511MB to 263MB
- Accessibility re-binding no longer rewrites the system master switch
- Settings section icons use a thin-line style

### Fixed
- Fixed back gestures and all overlays failing after the accessibility service dropped, with automatic recovery
- Fixed a cold-start crash from a null handler in the message overlay
- Fixed overlapping trigger windows after reconnect that broke tap-through
- Fixed triggers and panels missing right after the host starts
- Fixed the volume bar being covered by the float ball so the slider missed touches
- Fixed the DND icon in the volume panel not following the real state
- Fixed a crash when opening image search from the pick panel
- Fixed the pick panel not hiding during image search
- Fixed the whole shortcut list disappearing when system shortcuts are redacted
- Fixed the selection toolbar appearing in non-tap mode
- Fixed clone badges missing on some surfaces, with macro icons and badges completed for honeycomb and wheel launchers
- Fixed a crash when editing a ring launcher slot
- Fixed global touch misreading gesture directions in landscape
- Fixed the NFC toggle blocking the main thread

## [1.62.0] - 2026-11-06

### Added
- The index panel's opacity now ranges from 0 to 100%, with five marks on the slider
- New "shake menu": bind a menu to one direction, then shake that direction again to run an action from it
- Shake work modes are now multi-select, so unlocked, screen-on and screen-off can be combined
- New actions: read message, read in a floating window and clear notifications
- Images can join the system "open with" list and reuse the text picking and image editing entries
- Long-press the share button in the text panel to drag the current text or image into another app
- Search engine icons can follow a chosen app's icon, including icon-pack overrides
- New search engine icon shape that switches between rounded rectangle, circle, squircle and slightly rounded square
- Shortcuts can be scanned and run for testing from the extensions page over root or Shizuku
- Built-in drag actions can be tiled directly, with a new "show built-in actions directly" switch
- The idle opacity of the page scroll control bar is adjustable
- A second finger cancels the current text selection
- Global touch reports where the hand lands, so panels open from any side without edge triggers and appear at the finger's height
- The carousel app switcher gains a fading swipe-up menu with adjustable distance, plus direction reversal and sensitivity settings

### Changed
- Carousel app switching now follows the finger continuously and scales with distance, matching the floating menu
- The shake sensitivity slider is re-scaled so level 1 matches the old level 5 and low levels are no longer unreachable
- The search panel's engine layout moves into the "layout and behavior" page, with an in-page preview
- The shortcut create section can be collapsed, and types share one badge
- Execution mode options now list Shizuku first
- All pickers share one shortcut catalog, so text picking, gestures and slots show the same shortcuts
- The settings page drops the unused scroll mode, background presets and accent switch, explaining them in a card at the top
- The add entry is titled "add shortcut" everywhere
- Recent tasks remember the query plan and open in tens of milliseconds

### Fixed
- The back gesture width slider no longer raises ADB authorization dialogs while dragging
- Apps tapped in the index panel now launch while "instant trigger" is on
- Shake menus now bind correctly, flip without a stall and no longer crash the overlay
- Dragging text to share targets such as QQ now works
- Adding several image search engines no longer overwrites the previous one
- Shortcut and search engine icons now follow icon-pack overrides
- The app picker tab row no longer doubles its horizontal inset
- Choosing an app icon in the floating editor no longer crashes, and floating commands run in their own execution mode
- The command panel can be opened again after it went to the background
- Unexported shortcut targets are no longer flagged when privileged access is available
- Drawn gestures can keep several entries with the same finger count
- The contact point dialog for pinch, spread and rotate no longer offers one finger
- Panels opened from the top or bottom edge trigger are no longer pushed off screen
- Panels opened from outside triggers can now reach the top of the screen
- Panels on a side whose trigger is hidden now open again without a restart
- Missing Arabic, Japanese and Russian strings are filled in


## [1.60.0] - 2026-11-04

### Added
- New "global touch": trigger custom actions with one to five fingers anywhere on screen (needs root or Shizuku)
- Global touch supports swipes, taps, long press, pinch, rotate and drawn gestures, and its observer mode never intercepts the original touch
- Global touch has a dedicated gesture list and recording page, so gestures can be re-recorded, sorted by finger count and bound to actions one by one
- Global touch reports whether it runs on root or Shizuku and warns when another touch tool is enabled at the same time
- In-app shortcuts gain an edit page for package, class, intent link, label and icon
- New "show back chip after reading": a back chip appears on the left edge after a message is opened, with a configurable dwell time
- Edge cards show the sender name to the right of the group chat title
- The carousel app switcher gains split screen, floating window, close app and close all, and sliding past the edge cancels it
- New "X shake" quick settings tile that toggles shake gestures
- Widget panel gains an "after tapping a widget" setting with three options: collapse only for external apps / always collapse / never collapse

### Changed
- Global touch moves to "Featured" on the home screen, and "record gesture" becomes "draw gesture"
- Tapping a row in in-app shortcuts now opens the editor, and adding moves into the "+" button at the bottom right
- Text picking now uses the system segmenter; the bundled engine and dictionary are removed, cutting the APK by about 7 MB and removing the first-use preparation step
- Brightness dragging writes through two channels at once, following the finger better and applying immediately on more devices
- Gesture preview and macro entry icons now match the action list icons

### Fixed
- Fixed trigger buttons only vibrating on taps inside the capture area
- Fixed volume dragging jumping back and forth between adjacent steps and stuttering
- Fixed auto-brightness dragging only applying after release, and the screen not following on some devices
- Fixed touches being swallowed by the full-screen window during the trigger button exit animation
- Fixed the app switcher firing on an upward swipe too easily
- Fixed the back chip collapsing about one second after jumping from the side bar
- Fixed edge cards never showing again after their window failed to build
- Fixed the expanded edge card opening the app when its tap action was set to "ignore"
- Fixed reversed selection when swiping right on the long-press selection bar, and nothing happening when releasing in place
- Fixed widget panel taps doing nothing after reopening, and calendar or note widgets only opening the app
- Fixed the widget panel hit position being off and the next tap doing nothing
- Fixed the widget panel entering edit mode while scrolling
- Fixed widget scrolling fighting with panel scrolling
- Fixed widget size being reported too small and landing on the compact layout
- Fixed the keyboard not opening in the app underneath after turning on screen draw passthrough
- Fixed a crash from blur in the widget panel under software rendering, now falling back to a solid color
- Fixed some systems treating the idle full-screen overlay as a black-screen overlay and killing the service
- Fixed the float ball turning transparent after switching GIF styles and not refreshing after the image changed
- Fixed the quick launcher leaving its panel behind, where text picking then framed the panel itself, when global copy fires
- Fixed a crash when opening global touch from its home entry
- Added the missing zh / ja / ar / ru strings for global touch, the app switcher and the widget panel


## [1.55.5] - 2026-11-02

### Added
- Text-pick panel overflow menu gains "handle with another app"
- Text-pick panel overflow menu can generate a QR-code overlay
- New "drag the float ball to pick text" switch
- Global copy and drag translation now goes through the configured translation engine instead of always opening Google
- Russian locale entry added

### Changed
- Top and bottom trigger-button wave animation now uses the upstream formula: hugging the edge, bulging inward, depth following the finger, icon returning inside the shape
- Float ball is drawn on the display layer again, fixing the double-line hit area and the position when dragging out from a line
- Idle Compose layer disabled: the ball and lines are fully native now, so no ComposeView is created while idle

### Fixed
- Fixed a ticker leak in the retract animation that caused endless main-thread recomposition
- Fixed missing grow animation of the capsule and bubble under the top and bottom trigger buttons
- Fixed the reversed hint arrow when swiping down-left on the top trigger button, and completed the system arrow hints for top and bottom buttons
- Fixed repeated vibration while sliding the top and bottom trigger buttons
- Fixed a missing line when both sides are lines, and an extra ball appearing while idle
- Fixed the text-pick crosshair anchor not sharing the ball baseline and a leftover sideways override
- Restored the float ball drag dead zone so a long press is not interrupted by tiny movements
- Text-pick share search now uses the in-house PROCESS_TEXT list, avoiding the ROM picker
- Share-based text-pick search now writes into the search panel input and search history
- Fixed the missing leading dot in the component name of the copied am command for external invocation
- File browser back now exits multi-select first, with swipe-to-select and range selection
- Added the missing Russian language entry strings for zh / ja / ar, fixing Translation Check


Release pages are published with the English notes first, then the Chinese ones. In-app update
notes follow the system language: `notesEn` is shown to non-Chinese locales and `notes` to
Chinese ones, each falling back to the other when a version is missing.

## [1.55.0] - 2026-10-31

### Added
- New file browser overlay, opened from the quick menu, with three read tiers: Root, Shizuku and all-files access
- Tabs, favourites and a quick bar in the file browser, with per-tab sessions and the last path restored automatically
- Multi-select, copy, move, batch delete and new folder in the file browser, with a choice of overwrite or keep on name conflicts
- Deleted files go to a cache trash and can be undone from the hint bar, restoring them to their original location (latest batch only)
- Recursive search in the current folder, folder details, long-press rename and jump-to-path in the file browser
- Multiple storage volumes plus Android/obb entry points, with on-demand thumbnails for images, videos, APKs and PDFs
- An album-style media grid and image viewer with GIF playback, previous/next switching and an entry to the image editor
- Long-press a file in the file browser and drag it to another app to share it
- New global icon packs: pick an icon pack installed on the phone and override app icons across the launcher and all running screens
- New icon theme settings page to manage which screens an icon pack applies to and its override switch
- The floating share sheet now uses the built-in panel: grid layout, pinnable targets, drag and drop plus search-result drops, off by default
- New share panel settings page to reorder targets and manage pinned entries
- System share entries for OCR text, image search and image editing
- The floating ball and its touch window now share one window for smoother dragging, and the line lives in its own narrow window
- New idle hiding and idle GIF pausing for the floating ball, with 38% idle opacity by default
- New "Toggle floating ball" action, bindable to gestures, external calls and a desktop long press
- New separate vibration switch for the back gesture, on by default
- Colour picking from a frozen full-screen frame, with an adjustable cursor speed
- New "Actions" hub on the transfer bar: long press for 400 ms to open the action menu, and image sharing starts right from the bar
- Long-press a search result to drag it into the transfer bar
- Shake gesture modes now split into always, unlocked only, screen-on locked only and screen-off only, with locked-screen actions routed as one
- Direction animations and press warm-up for the touch buttons, starting at 3 dp with a 100 ms entrance
- The red-cross text-picking cursor now enters from off-screen, with a speed-up start zone
- The bottom-edge transition zone is now a closable "upper limit release area", off by default
- New vivo small-window sharing mode, using the system small-window share shell
- A yellow clone badge on clone entries in the freezer grid

### Changed
- Action icons now use the Material Symbols thin weight, aligned to a 1.5 stroke
- The ring launcher uses its own half-ring double icon, and the extensions page entry matches
- The share target list keeps a process-wide cache and loads icons for visible items only, so it opens faster
- The app picker grid drops the grey backing and enlarges icons to 58 dp
- Favourites in the file browser dodge live while dragging and settle with a spring animation
- The file browser quick bar scrolls horizontally, so reordering no longer moves the viewport
- The liquid-glass bottom bar is back to a single driver, so the slider no longer snaps back when switching tabs
- Shake icon strokes are unified at 2 dp to match the rest of the bottom bar
- Edge cards size their height to the body line limit, and settings changes apply at once
- The recording dock is smaller, and a saved video can be opened directly
- Content panels now close before going home or to recents
- File details drop the copy-path button; tapping the path copies it

### Fixed
- Long-pressing the ring launcher now auto-selects by the touch-down point
- Vertical swipes on edge cards were treated as taps, so up/down swipe actions never fired
- Edge card badges counted the whole notification bundle, and now count this conversation only
- Edge cards were misplaced after rotation, unlock and multi-card restacking
- Notification rule edits could be lost, historical timestamps were judged wrongly, and advanced matching defaults did not match their documented meaning
- Shortcut targets missing the intent: prefix made the tap engine report "action failed"
- In-app global copy skipped the current app and left the previous app's selection behind
- The share panel still showed an app after it was uninstalled
- Sharing an app failed the FileProvider grant; the package is now copied into the cache first
- While the ring took over touches, slots fired by mistake and the ball jumped to the top-left corner
- Releasing after a continuous ring trigger let the session take the hosted panel away
- The floating toolbar covered text after selecting all in the text picker
- Full-screen text picking missed QR codes, and text arriving late showed an out-of-sync copy
- File browser dialogs crashed inside the overlay window
- Trailing spaces in file names were stripped, so folders with spaces would not open
- Moving across volumes could lose the source file; it is now copied first, then deleted
- The quick bar stayed visible when favourites were empty
- Root folder size probing could hang; sizes are now computed on demand
- The last path and display preferences were not restored after a cold start
- Missing Japanese and Arabic strings in the file browser, share entries and the actions hub were filled in

## [1.52.0] - 2026-10-27

### Added
- New "Edge card" message style: one card pinned to the screen edge, showing only the avatar while collapsed and expanding for new messages, collapsed by swiping right, expanded by swiping left, dismissed by swiping up or down, with several conversations stacked at once
- New recording dock: pause, resume and stop while recording, plus a direct entry to screen drawing
- New "Gallery image editor" action: pick a photo from the gallery and open it in the built-in editor
- New app clone support: clones can be bound to gestures, the quick launcher, gesture macros, the holographic launcher and the widget panel, and clones are marked in the task switcher and search
- New per-clone hiding of apps, and clones in the freezer can be frozen and paused on their own
- New module-by-module restore for settings backups: pick the modules to restore before importing, and only those are overwritten
- New multi-select for share targets, so several handlers can be added at once
- New "Show icon labels" and "Mirror layout on right side" switches for the quick launcher
- New "Show as original" mode for custom floating-ball images: keeps the image's aspect ratio, with no crop and no round mask
- New vibration switch for floating-ball gestures, and a single tap now fires right away when double-tap has no action
- The ring launcher now pre-selects the first slot below the ball on long press, so releasing launches it
- New left margin setting for each page of the widget panel
- New "Toggle shake gestures" action

### Changed
- App pickers now share one grid layout and mark frozen, paused and cloned apps
- The app index keeps frozen and paused apps listed with badges, and tapping a frozen app unfreezes it first
- Freezing and unfreezing now run for every user, so clones are handled along with the main app
- The icon library lists apps per tab on demand and loads icons asynchronously, so long lists stay smooth
- The share target picker is grouped by app with expand animations, and searches by pinyin and initials
- The text picker's plus-button speed sliders now start at 0% and step in 1% increments
- The top bar blur stays on, so programmatic positioning no longer flashes it transparent first
- Icon rows match the column width when labels are off, making the quick launcher more compact
- The message ball and screen control panel draw their own shadows instead of using system elevation
- App pickers show real icons without the uniform background plate
- The side message style is now called "Side bubble"

### Fixed
- Fixed clone launches hanging on the trampoline, ignoring the confirmation, or swallowing the next tap
- Fixed clone entries being duplicated in the index or dropped from the widget panel by de-duplication
- Fixed a crash when the hidden apps list lists clones
- Fixed paused clones being resumable only with Root, now with a clear message
- Fixed two taps in a row doing nothing in tap-through mode
- Fixed the clipboard link marquee stealing swipe gestures
- Fixed duplicate callbacks for the same copy stacking several smart action buttons
- Fixed the floating ball's full-screen touch window not shrinking back, leaving an invisible full-screen layer
- Fixed edge cards not sitting flush after a rotation or a content update
- Fixed edge cards showing no icon when the notification has no large image
- Fixed back double-tap misfiring on the home screen, while riding and on a flat lit screen, and cut its sampling drain while idle and with the screen off
- Fixed the brightness range and lower bound being read wrong on some devices
- Fixed reading in a small window falling back to a plain free window on Meizu and Nubia
- Fixed the text engine reusing the draft left by the image share editor
- Fixed two-stage gestures on the right edge line
- Fixed the floating ball vibrating twice for Back, Home and Recents
- Fixed a white flash when the app cold-starts in dark mode
- Completed missing Arabic and Japanese strings

## [1.50.5] - 2026-10-23

### Added
- New "Ring compass" flow bar: targets sit around a circle and the one nearest your finger's angle is picked, while the centre and the outside of the ring do not respond
- New target configuration for the text flow bar: drag an icon from the text search engine page onto the flow bar card to add it, and remove an entry on its own
- The note body shows a scrollbar on the right when it runs past one screen

### Changed
- The image flow bar now orders its targets as image search, share to apps, copy image, share image, and no longer follows the hidden switch in the text picker
- The ring flow bar applies its blur to each target's own plate, so the centre is no longer blurred along with it
- Double-tapping the back of the phone now only wakes the screen by default, and the settings page notes the battery cost while the screen is off
- The accelerometer, gyroscope, proximity and light sensors are registered once, cutting duplicate listeners and standby drain

### Fixed
- Fixed custom gestures triggered from the line strip opening the panel on the wrong side of the ball
- Fixed new voice or image blocks being pushed off screen when inserted at the top of a note
- Fixed a crash when handing external files to another app; unreadable files now show a message instead
- Fixed images whose file names are purely numeric not being recognised in the gallery
- Fixed the flow bar target card staying empty, which made drops look like they did nothing
- Fixed intent links in picked text being treated as unopenable
- Fixed intent links with component information losing their target, and startup failures going unreported
- Fixed shake sensors not throttling to the configured interval
- Completed missing Arabic and Japanese strings

## [1.50.0] - 2026-10-22

### Added
- New "Global drag & drop flow": drag an image or text in any app and a frosted flow bar slides in from the screen edge, ready to hand the content to another app or save it to Ideas
- New separate "File share engine" setting, configured independently from the drag & drop flow
- New "Floating touchpad" action: a porcelain-white double-layer frame with 1:1 rounded square keys for directions, navigation and recents, and it can shrink into a ball that docks at the edge
- New "Block touches" action: swallows every touch on screen and is dismissed by drawing a circle, double-tapping to turn the screen off, or a five-minute timeout
- New payment actions: WeChat Scan, WeChat Pay Code, Alipay Pay Code and Alipay Scan
- New screen drawing tools: mosaic redaction, dashed lines, text, numbering and marquee selection, with the toolbar rebuilt as symmetric frosted capsules
- New "Smart screenshot" entry in Global Copy that switches between the accessibility and OCR engines at any time, plus support for receiving the system web search intent
- New "Icon library": three offline font icon sets (Lucide / Remix / Tabler); action icons and app icons can each be replaced
- New "Overlay icon plate" mode: dark, light or follow system, applied to the quick launcher, ring launchers and other panels
- New hand-drawn "Custom gestures" for the floating ball: match actions by trajectory, with mirrored gestures generated alongside
- New "Pin" action for the quick launcher: tapping an entry keeps the panel open, apps underneath stay usable outside the panel, and pinning can be limited to the current app
- New long-press countdown ring in the ring launcher and corner wheel, showing whether the target will open in a small window or full screen, plus a picture-in-picture badge on the icon
- New edge handle for the side panel: press and drag to resize 1:1 and snap to a standard width; Ideas favourites can be filtered by any/all
- New background blur for the clipboard popup, following the global overlay blur switch, with an adjustable radius
- New Bento two-column grid in the extension hub, with the Shell command panel moved up next to the quick wheel
- New "Keyboard trigger behaviour" setting on the home page: narrow area or full screen, configured separately for portrait and landscape
- New "Recognition & positioning" subpage holding swipe distance, long-press duration and launcher position, bringing directional gestures back to the first screen
- New four-column grid for app and action pickers, matching the size of the action list
- New trailing chips in the Activity picker: "Needs privilege" for non-exported components and "Entry" for launcher activities

### Changed
- Quick menu action icons redrawn with a 1.5 dp line style, no longer blurry at small sizes or on icon plates
- The freezer's "Manage apps" now has "In freezer / All" views, frozen members can be unfrozen and removed, and a separate "Freezer settings" page was added
- The touchpad action is consistently named "Touchpad", with direction and navigation keys enlarged to 37 dp
- The "Quick actions" group in the extension hub moved below "Tools", and the icon library entry uses a palette icon
- The about page gained a version row with a unified vX.Y.Z (build) format and no duplicated "v" prefix
- The home entry for per-app profiles now shows only the first sentence, leaving the long explanation to the profile page
- Action grid titles may wrap to two lines, with larger icons and text, so long action names are no longer always truncated
- The side panel lost its close button; tapping the search field expands it to the full row and Back collapses the search first
- Gesture macros now show the "has parameters" dot in the action picker, and the macro picker marks the current macro
- The text toolbar in the pick panel reverted to Material icons to match the image section
- The "Default" trigger mode was removed: unset triggers fire on release, and actions that can only be sustained stay sustained
- Media notification refreshes and accessibility window events are throttled to reduce idle heat

### Fixed
- Fixed the liquid-glass bottom bar turning grey on the indicator and bar ends when overscrolling on the first or last page
- Fixed the global sensitivity slider on the shake page being undraggable after horizontal swiping returned to the native pager gesture
- Fixed "Toggle auto-rotate" and "Force portrait/landscape" failing on some devices by writing through three fallbacks and verifying the result by reading it back
- Fixed the slider in the trigger settings page swallowing touches and hanging the page, and the trigger preview disappearing after leaving
- Fixed expand panel slots storing empty templates (macros and links bound to dead actions, empty wheels); parameters are now picked before saving, and the keyboard no longer covers the panel
- Fixed the floating ball vanishing after picking text with built-in animations; the ring toolbar's "Move" now works, the keyboard button uses the shared entry point, and the redundant collapse button is gone
- Fixed the disclaimer and permission pages losing their bottom buttons on short screens or large fonts, which blocked onboarding
- Fixed the number and text panels in screen drawing being clipped, and upgraded the config sliders to Miuix capsules
- Fixed long danmaku filling the screen and the bottom track being clipped in landscape
- Fixed the clipboard popup appearing translucent before turning frosted; the first frame is frosted now
- Fixed the search engine editor giving no required-name hint and looking unresponsive when saving with an empty name
- Fixed overlay icons drawing black-on-black in system light mode and caches not refreshing after changing the icon plate mode
- Fixed "Choose app icon" overwriting itself because all rows shared one file, and wired global icon overrides into every runtime renderer
- Fixed phantom hot zones vibrating when the flow bar was dragged over empty space
- Fixed the long-press progress ring appearing even when the policy is always full screen or always small window
- Filled in missing Arabic and Japanese strings: 33 icon library entries, 27 screen control entries, plus file sharing and overlay visuals

## [1.42.0] - 2026-10-16

### Added
- New per-app gesture profiles: each app keeps its own full set of edge triggers, copied from the global set when the profile is created and no longer following it
- New "Restore from global" for a whole profile, which copies the current global set again
- New edge handle docking to either side: drag it up or down to move it, and drag past the middle of the screen to snap to the other side
- New three-card onboarding guide: one card each for gestures, edge triggers and the floating ball, shown as the fourth welcome step and replayable from the about page
- New hands-on practice in the guide: the real triggers light up on screen with a "hold here" marker and each step is ticked off once performed
- New action picker opens on the action already bound to the gesture and pulses it three times
- New long press on the edge handle opens the full editor window, with the same block editor, images, voice, tags and reminders as the panel
- New "Starred" filter in ideas: starring a card files it under Starred and unstarring removes it
- New long press on a quick slot in the expand panel shows a small bar for "Open in freeform / full screen" and "Edit mode"
- New "Show bottom action bar" switch for the quick launcher, and a long press on empty panel space enters edit mode
- New "Alphabet index position" slider: continuously adjustable, with five dots marking the quarters of its travel
- New vertical scrolling for images in the pick panel when the image is taller than the viewport

### Changed
- The floating ball, edge lines, gesture hints and quick menu now follow the app accent colour, so by default they match the blue of the main UI
- A short swipe up on the floating ball opens the quick menu by default; the alphabet index length defaults to 60% with a 75% maximum
- The holographic launcher now uses one app selection list with three modes (allow all, only selected, exclude selected); the duplicate "Hidden apps" entry is gone and existing settings are folded into the selection
- "Tap on release" for the floating pointer now defaults to off
- The edge handle touch area is narrowed to 24 dp and the unused "Bar width" setting is gone
- Profile pages are titled "Profile · <app>" and only the whole profile can be restored from global
- Profile rows and the "Add app" row now have 12 dp of space between them
- The pick panel body grows with its content, so picking a few characters no longer fills the screen
- Bottom and top trigger titles read "Bottom trigger · group N" instead of a random identifier
- The idea card buttons for copy, star and done are optically balanced and the ⋮ menu lines up with the right edge of the text
- Icons inside buttons use the Miuix set (Medium weight), with fill versus outline still marking state
- Accessibility event subscriptions and window change handling are trimmed, roughly halving idle CPU use

### Fixed
- Fix the quick launcher, task switcher, app index, volume and brightness doing nothing when opened from the corner wheel or the floating ball on a side with no triggers
- Fix the quick launcher panel list in floating ball gestures showing only one panel
- Fix edge gesture back failing after the predictive back setting was turned off
- Fix landscape triggers in a profile not staying deleted and an emptied side growing back
- Fix the first binding of a gesture wiping factory gestures such as short swipe back and swipe down for the app index
- Fix the gesture master switch still being off on a fresh install when the guide is opened
- Fix third-party apps reporting "Widget ID was not passed" when creating a shortcut
- Fix a binding showing as saved and then reverting to unconfigured
- Fix copy from the pick and search panels giving no feedback
- Fix white text on a white background in the quick tools panel on a light theme with window blur off
- Fix the pick panel body filling the screen first and then shrinking back
- Fix the edge handle being invisible on dark wallpapers
- Fix the app index position snapping to five fixed values instead of moving continuously
- Fix the clipboard overlay pin button not showing whether the window was pinned
- Fix onboarding buttons being greyed out while accessibility reconnects, the unbound row showing an initial value instead of the gesture to be bound, and trigger names not telling short from long distance
- Fix the gesture angle reset button using a history and recent icon
- Fix the left edge of the leading buttons on idea cards differing from clipboard cards

## [1.41.0] - 2026-10-13

### Added
- New "Page scroll" gesture action: opens a floating control bar that keeps the page scrolling smoothly, with direction, speed, pause and close
- New "Hold and drag" page scroll mode: hold the edge and move up or down to scroll page by page
- New page scroll settings: default speed and control bar colour (dark grey, black or white) or follow the app accent colour
- New "Gesture macros": record taps and swipes in another app as a sequence of steps, then replay them with a single gesture
- New macro recording bar: pause, resume, stop and save while recording, with a count of recorded actions
- New macro editing and test run: set the name and target app, review the steps, and run a macro without binding it to a gesture first
- New "Gesture macro" gesture action: bind a macro to a gesture
- New "Quick menu" gesture action: one entry that gathers 14 tools and 10 app feature entries, fully populated with no setup
- New quick menu tools: unit converter, currency converter, QR code generator, code scanner, text toolkit, translate, password generator, stopwatch, countdown, timer reminder, timer history, pomodoro, calculator, screen colour picker
- New quick menu app feature entries: foreground activity inspector, freezer, shell command panel, search panel, clipboard panel, pin to screen, ideas, page scroll, widget panel, run macro
- New quick menu search and a "Recently used" section
- New live camera scanning in the code scanner: recognises several codes at once so you can pick one from the candidates, and also reads codes inside images
- New QR code generator: turns text, a link or a Wi-Fi network into a QR code
- New freezer list multi-select: enter selection mode to select all, unfreeze in bulk or remove several apps from the list
- New freezer side panel "Panel width" options (standard or compact)
- New image pins get a notification title that recognises the text in the image
- New "Delay after unlock" setting: wait 0 to 1500 ms before opening a message, adjustable in 100 ms steps
- New freeform "Mi Window" mode: opens freeform through the Mi Window app and falls back to standard freeform when it is not installed
- New freeform "Follow trigger position": docks the window to the side the gesture came from and centres it on the trigger height
- New freeform bottom safe margin: the window no longer covers the gesture bar or the keyboard area
- New pick-and-translate target languages: Turkish, Brazilian Portuguese, European Portuguese and Indonesian

### Changed
- The page scroll control bar uses the M3 Expressive look, shows its level as a numeric badge and drops the handle
- The quick menu action toggles between "Open" and "Collapse"
- The pin drop targets are now half-hidden and always present: available whenever you drag, fading out on release
- Overlay hint bars use the dark background style
- Temporary Do Not Disturb can now last from 1 minute to 24 hours
- The "Delay after unlock" default is now 600 ms
- Freeform size and position are now computed from the real display size and orientation, which is more reliable in landscape
- The freeform settings page explains the reliable size range under the system's second scaling
- The third-party licences page uses structured cards and documents each project's origin and ported parts

### Fixed
- Fix clipboard monitoring failing to start in Shizuku mode and staying at "Not listening"
- Fix the floating action button covering the last row of the freezer grid and the shell command panel
- Fix the back key leaving freezer multi-select entirely instead of stepping back one level
- Fix the about page appendix stopping short of the bottom when flinging to the end
- Fix overflowing origin chips, duplicated titles and developer hints leaking to users on the licences page
- Fix the minute presets in the quick menu timer reminder not showing which one is selected

## [1.40.2] - 2026-10-11

### Fixed
- Fix the app crashing on launch after app notifications are turned off in system settings or clipboard monitoring is disabled
- Fix the floating ball and edge gestures disappearing after app notifications are turned off in system settings, requiring the app to be reopened
- Fix the default idea tag names not following the interface language

## [1.40.0] - 2026-10-11

### Added
- New "Quick wheel" gesture action: expands a custom wheel in place at the trigger point, with multiple wheels and per-container tap actions, long-press actions and icons
- New wheel setup and layout editing: two-level shapes (circle or rect), 90° sectors, summon position (follow the finger or snap to the screen edge), container size and gap, corner radius, icon and text size, text labels, horizontal and vertical offset, open animation and speed, background blur and dim; icons from the built-in library, installed apps, the gallery or text; hold a container to see the action it will run, drag to reorder containers and drop one on the delete area to remove it
- New cloud backup: WebDAV and S3-compatible object storage (AWS S3, MinIO, Cloudflare R2, Qiniu, Aliyun OSS)
- New storage backend management: add, edit and delete multiple profiles, test the connection and pick the active backup target
- New cloud backup and restore: upload now, refresh the remote list, download and restore, and delete a single backup
- New cloud retention policy: cap how many backups are kept, remove older ones automatically after each successful upload, and clean up on demand
- New cloud credentials are saved along with the settings backup
- New voice recording: tap the mic to start recording, keep the result as an audio block you can play in place, up to 5 minutes per clip
- New speech to text: long-press the mic to dictate, with the text written straight into the idea
- New idea reminders: set a reminder time for an idea, with common presets and custom date and time wheels
- New reminder notifications: a high-priority notification with vibration arrives on time, carrying "Done" and "Snooze 10 min"
- New reminder rescheduling: pending reminders are rescheduled after boot, an app update, or a clock or time-zone change
- New reminder status cues: an unhandled reminder glows along the edge handle, and an overdue one greys out as "Reminded"
- New idea tags: add, rename, recolour and delete tags, undo a deletion, and long-press to drag them into order
- New tag filtering: match all or any of the selected tags, combined with search
- New images in the composer: add several at once, inserted at the caret
- New image editing for ideas: open the built-in image editor and replace that block
- New star and mark-as-done actions on idea cards
- New clipboard tab filters: all, images, links, rich text, files
- New "tab opened from handle" setting: last used tab, always Ideas, or always clipboard
- New "Overlay blur" master switch: turning it off gives every overlay a solid panel
- New action toast inside overlays
- New "Force stop current app" gesture action: kills the foreground app process; needs Shizuku or root
- New landscape trigger "Copy portrait settings"
- New floating-ball quick launcher action can open a chosen page
- New floating-ball gesture setting "Align launcher with touch-down point"
- New long-press on an image in the pick panel copies the current page to the clipboard
- New freezer "Work mode" setting
- New freezer "Collapse all by mode"
- New corner wheel "Rings" option

### Changed
- The corner wheel's "Wheel outer diameter" becomes "Ring gap", with its range following the bubble diameter
- New triggers start with the factory-default actions
- Trigger slots no longer borrow actions from other groups, and a slot you never set falls back to the factory default only
- The freezer remembers whether each member was last frozen or paused, and batch collapse follows each member's own mode
- The freezer "Work mode" becomes the fallback for members with no record
- Freezer "Resume all" only resumes and keeps the mode records
- The side panel content stays resident, so pulling it out from the edge tracks your finger
- The side panel is redesigned: uniform cards, editing and composing in centred overlays, and a timeline grouped into today, yesterday and earlier
- The composer becomes a block editor; Enter adds a line break, and the body scrolls and follows new blocks
- Chinese strings unify on "闪念" and "侧边面板", and other languages on ideas
- The widget panel overlay and the add-widget page join the gesture-back path
- Overlays handle the back key the way the system actually dispatches it

### Fixed
- Fixed the app crashing on the back key on some devices
- Fixed gesture back doing nothing in the widget panel overlay and the add-widget page
- Fixed the turn-back slot still vibrating when no action is set
- Fixed the trigger vibrating twice in a row before the swipe threshold is reached
- Fixed the first press being ignored after the adjustment panel appears
- Fixed "Re-freeze apps" also freezing paused members
- Fixed mode records being lost when batch collapsing after "Resume all"
- Fixed the side panel not tracking the finger when pulled from the edge
- Fixed the side panel never opening again after the accessibility service is rebuilt or the panel is removed by the system
- Fixed the back key and gesture back failing to close an open panel
- Fixed back not dismissing the keyboard first when it is up
- Fixed the side panel being too wide in landscape
- Fixed idea cards having washed-out, inconsistent borders, and separators hugging the bottom buttons
- Fixed the result not coming back and the panel stalling after entering the built-in image editor
- Fixed voice playback not resetting when it finishes
- Fixed a reminder not firing on time, not firing after a restart, and not firing when the system rejects exact alarms
- Fixed "Snooze" leaving the card time unchanged, and the "yesterday" step degrading to an absolute date
- Fixed the keyboard being pushed away and the clipboard overlay sticking when it appears
- Fixed freeform windows always hugging the left edge on Xiaomi devices
- Fixed the volume slider snapping back and the volume not changing on some devices
- Fixed the edge triggers and the handle being captured in screenshots
- Fixed the keyboard yielding twice and the source chip disappearing in the pick panel's edit mode
- Fixed idea images looking soft
- Fixed the quick wheel binding without any wheel, crashing on an out-of-range container index, overlay window lifecycle defects, and missing screen-reader labels on sector rings
- Fixed the process being killed after a foreground service starts on some devices
- Fixed the external-invocation description in the English UI still naming the old panel
- Fixed missing Arabic plural forms

## [1.36.0] - 2026-10-06

### Added
- New "volume up" and "volume down" gesture actions
- New floating-ball "inward then down" and "inward then up" two-stage gestures; the gesture settings page is grouped by direction
- New freezer "Pause": the app stays installed and its launcher icon stays in place but turns grey, and tapping it shows a system dialog with a one-tap resume; the freezer list, batch actions, manager filter and search-panel quick actions can all pause and resume
- New inverted condition for the notification advanced-match JSON, with stricter JSON validation

### Changed
- The floating ball size limit is raised from 72dp to 96dp, with 1dp steps
- The first stage of the floating-ball two-stage gestures uses the short-swipe threshold
- The trigger gesture settings page is split into sections, with the slot list first
- Ring launcher settings and strings use the "ring launcher" naming; existing configuration migrates automatically on upgrade and gesture bindings are unaffected
- The ring launcher enters edit mode only when no slot is pinned and no app can fill in; otherwise it fills with recent apps
- The notification rule screen state becomes a three-way choice (any / screen on / screen off), and leaving all three charging states unchecked means no restriction
- "Floating window for the current app" first tries to move the window in place on Meizu devices and only relaunches when that fails
- In-app update notes follow the system language (Chinese or English)
- Freezer "Re-freeze" only affects apps in use and keeps paused apps paused; "Unfreeze all" no longer touches paused apps
- The freezer import also covers frozen and paused launcher apps
- Freezer pause and freeze both skip this app itself, system, SystemUI and the current launcher

### Fixed
- Fixed the trigger being drawn higher and shorter than its touchable area in the trigger settings preview
- Fixed a gesture slot losing its launch mode after saving, which still launched fullscreen when the floating window was selected
- Fixed ring launcher slots being cleared after editing
- Fixed charging states being re-checked when reopening a notification rule that had only one phone state selected
- Fixed the app-condition dropdown label and value being misaligned in notification rules
- Fixed the notification-access entry not opening this app's detail page
- Fixed occasional crashes when clipboard monitoring starts
- Fixed the flashlight action still opening the app info page when the permission was already granted
- Fixed four mojibake strings in the English UI

## [1.35.0] - 2026-10-05

### Added
- New floating-ball "lines on both sides" layout: the ball side and the opposite side share one
  line style; the ball appears on drag and the text-pick panel opens from the starting side
- New floating-ball "swipe down then inward" and "swipe up then inward" gestures, bindable to
  actions separately
- New "keep the floating-ball reminder after unlock" switch: reminders received while locked are
  retained and shown after unlock according to the auto-dismiss time
- New text-pick panel "panel position": docked to the bottom, or centered (92% width and 70% of
  screen height in portrait; the whole panel lifts with the keyboard)
- New text-pick "default pick mode" setting: remember the last used state, always on, or always
  off
- New per-app "launch mode" for bound apps: follow the global policy, always fullscreen, or
  always in a floating window, with the current mode shown on the bound row
- New "local app" text-pick translation engine: choose which translation app receives the picked
  text
- New app shortcut search: searches shortcuts declared by installed apps, matches full pinyin and
  initials, invoked with `sc` by default
- New clipboard search: searches text, links and images in clipboard history; tap to copy back to
  the clipboard, long-press to copy and paste into the focused input, invoked with `cb` by default
- New cloud OCR / translation providers Gemini, OpenAI, Claude, DeepSeek, Groq and Grok (xAI),
  bringing the cloud options to ten
- New one-tap presets for custom cloud endpoints: picking a vendor fills in the endpoint and a
  recommended model

### Changed
- The search panel is now always fullscreen: the "presentation" setting is gone, and candidates
  are organised into sectioned cards with filter chips
- Instant translation in the text-pick panel now defaults to on, including for existing users who
  never changed the switch
- With instant translation off, webpage translation becomes "jump translation": the selected
  translation app takes priority, and the web page opens only when none is selected
- Reduced stutter when dragging the edge handle or the floating ball

### Fixed
- Fixed repeated flashing caused by the overlay being rebuilt over and over when opening the
  search panel
- Fixed search panel candidates not sticking to the bottom and the bottom card being covered by
  the engine area
- Fixed "floating window for the current app" snapping back to the app home page
- Fixed the text-pick panel not being width-limited when centered or docked to the bottom in
  landscape
- Fixed the right-edge line being pushed off screen when the keyboard opens
- Fixed the selected provider mark and badge not refreshing immediately after switching the cloud
  provider

# Changelog

All notable changes to this project will be documented in this file.

The format is simplified version of [Keep a Changelog](https://keepachangelog.com/en/1.1.0/):
- `Additions` - New features
- `Changes` - Behaviour/visual changes
- `Fixes` - Bugfixes
- `Other` - Technical changes/updates

## [Unreleased]

## [2.0.3]

### Fixes
- Checking for updates no longer shows "Unexpected JSON token at offset 0". When GitHub refuses the check (most often its hourly limit for a network, common on mobile data), the app now says so and when to try again, instead of trying to read the refusal as the list of releases

### Changes
- New default font for every text in the new look: Zen Kaku Gothic New for titles and numbers, in place of Shippori Mincho, and Zen Maru Gothic for everything else, in place of the system font. Both are cut to the Latin letters, accents and punctuation the app shows (about 100 KB in all); Japanese titles keep the system font

## [2.0.1]

### Changes
- Source status dots are saved and show at once. Each source is checked again only after 12 hours, and real use (browsing, searching, opening a series, reading, updating) keeps its dot current: an answer under 3 seconds is online, a slower one is slow, a failure is offline

### Fixes
- Sources that report an HTTP error no longer crash the app, for example while migrating from the update errors screen. The release build had dropped the error constructor that extensions call
- Tapping a source no longer closes the app on some images. Image files the bundled decoder can't read safely (any HEIF/AVIF-style file it doesn't recognise) now go to the system decoder, which shows an error image instead of crashing
- The year in review no longer loads forever, and leaving it no longer freezes the app. Its history query, and the History tab's, scanned every saved series for each chapter read: minutes on a large database, holding the database the whole time. They now look each series up directly; if the review still fails or takes too long, it says so and offers to try again
- Migration: the selected card no longer clips on narrow screens, and a target that fails to load ends as "not found" instead of spinning forever
- "Update errors" in More counts only series still failing in the library. A series fixed by a later update, a manual refresh, a migration or a removal drops off the count
- Smoother ink navigation bar, lighter page scrub previews and correct covers in update notifications

## [2.0.0]

### Additions
- Year in review (More menu, from November 1 to December 31): stories of your reading year with ink transitions, marathons, faithful series, genres, a reader type to scratch off, a 3D booster pack that tears open to new picks, and summary cards to share
- Library: advanced search by status, counts, genre, author, source and type, and a search for more by the same author or genre
- Reader: hold the page slider to preview pages before jumping
- Backup to Google Drive with a Google sign-in, made and uploaded on its own
- Update notifications show the new covers fanned out; failed and skipped series get a mark in the library, and skipping series with unread chapters is a library setting
- Alternative covers from catalogues and installed sources
- Extensions: trust several at once
- "For you" in Releases, built from your top series, leaving out what you already read
- Sumi theme (Washi in light mode): ink on paper with a shu-red seal accent and Shippori Mincho headings. It is the default theme on new installs; an existing theme choice is kept
- TRAWL as a second Cloudflare solver (Settings → Advanced → TRAWL URL), asked through its FlareSolverr-compatible API after FlareSolverr when the WebView can't clear a challenge

### Changes
- Dialogs under the Sumi theme sit on the raised ink surface, with Mincho titles; settings group headers use the theme's title face
- New logo: the crow before the sun, on the launcher icon, the alternate icons and the themed (monochrome) icon
- The logo on onboarding, About and the "more" menu follows the theme's colours
- Under Sumi: unread/download counts are hanko seals, library covers give slightly under a finger, and section titles (library categories, recents, series details, chapter transitions, release calendar and details, update errors) use Mincho; stats numbers use the display face; the bottom bar is a sheet with rounded top corners
- Under Sumi: chips are pills with an ink hairline, the search bar has a hairline border, snackbars read as paper on ink, and Compose cards, dialogs and chips take the Sumi surfaces and softer corners instead of Material's violet-grey defaults; group titles in sources, downloads, reader settings, filter and category sheets use Mincho
- Under Sumi, the main screens follow the Sumi layouts: the library opens with a summary, a "continue" card for the last read series and category tabs; series details show a large Mincho title over the cover, a stats row (chapters, pace, read), a round "continue" button and chapters on an ink timeline; recents become a journal with a digest of new chapters and a timeline of what you read; browse shows sources as tiles with an extension-updates card; the reader has a floating title pill, round buttons and a thin progress line on the side; the bottom bar is a floating pill with a release calendar tab
- Loading indicators are a turning ensō brush stroke in the theme's colour: it paints the circle from a heavy head and lifts off the tail, with bristle grooves, dry fibres, a wet halo and, on Android 13 and up, a paper grain. The reader's page loading grows the stroke with its progress
- The Compose theme is read once per screen instead of on every recomposition, including inside list items
- The default user agent follows the installed WebView's Chrome version (Chrome 149 at least) instead of a fixed Chrome 135, so it never falls behind. Leave the setting empty for this; a user agent of your own is kept (from Mihon)
- WebViews send client hints that agree with their user agent, as Chrome does, instead of naming "Android WebView" next to a Chrome user agent (from Mihon)

### Fixes
- FlareSolverr requests now send their `cmd`, which FlareSolverr refuses a request without, and ask for the cookies alone
- Pages read from archives (CBZ/CBR/7z) are no longer corrupted when the reader asks for them in pieces (from Mihon)
- A WebView renderer that dies no longer takes the app down, in the WebView screen and while solving Cloudflare (from Mihon)
- The WebView screen uses the source's user agent again
- The WebView screen only sends a source's headers to that source, not to every site a link leads to, and leaves out an `Origin` header, which got the page killed (from Mihon)
- Requests that hit the same Cloudflare challenge together wait for one WebView instead of each opening its own; challenges are also told apart by Cloudflare's `cf-mitigated` header (from Mihon)
- Two backups made in the same minute no longer share a name, and backup and log names use English digits in every language (from Mihon)
- Cancelling a download no longer reports its pages as failed (from Mihon)
- A failed extension update no longer leaves the installed one broken (from Mihon)
- Editing a text setting of an extension no longer crashes on some extensions (from yokai)
- An extension filter in an unknown state is shown unchecked instead of crashing (from Mihon)

## [1.15.0]
### Additions
- Scanlator priority per series (chapter sort sheet): one row per chapter number, from the preferred group, falling back to the others. Read marks carry across groups, and updates and auto-download follow the choice
- Duplicate finder (Settings): series that appear twice in the library, by shared id or by title, to merge into one or remove
- Auto-scroll for reading in bed (reader settings): fixed time per page or timed by the text on screen. A tap only pauses; scrolling back turns it off. It stops at the end of each chapter, only then marks it read after you answer, and lets the phone lock. Optional sleep timer
- Auto-scroll learns your pace from pages you turn early or go back to, offers the way back to where you fell asleep, and dims the screen as the sleep timer runs out
- Personal notes per series, shown on its page. They are in backups (Mihon's notes are read), follow a migration and are sent along with Yatagarasu sync (the server does not store them yet)
- Bookmark a page by long pressing it, with an optional note. *Saved pages* (More menu, or a series' menu) is a gallery that opens each one without moving your reading progress back
- Notify after N chapters (a series' menu): stay quiet until 3, 5 or 10 unread chapters have piled up
- Update errors screen (Settings, or tap the error notification): every series that failed in the last library update, with migration one tap away
- Add several series at once: *Select* in a source's or global search's menu; categories are asked once and series already in the library are skipped
- Skip ad pages: long press one and choose *Always skip this page*; look-alikes in other chapters are passed over. Manage the list in reader settings
- New home screen widgets: *Continue reading* (the next chapter with a Resume button, sized from 1×1 to tablet), *Shortcuts* (library, search, last source, downloads) and *Your week* (chapters and about how long you read over the last 7 days)
- The updates and release widgets were redone: unread count on each cover, a refresh button and the last update time, the whole week side by side on a tablet, and colours that follow the app's theme, AMOLED included. A failed load says so instead of spinning, and a locked app shows no covers


### Fixes
- Changing the excluded scanlators refreshes the chapter list right away (from yokai)
- A source that fails to give the details no longer takes the chapter list down with it, and browsing and global search ask for details the same way the rest of the app does (from yokai)
- Excluding a scanlator now also hides its chapters that came from a merged source, in the list, the reader and update notifications
- Restoring a backup over a series with excluded scanlators no longer duplicates their chapters

### Other
- Excluded scanlators moved to their own table (from yokai)
- Sources may now implement only what they use of `HttpSource` (from yokai)
- Update voyager to 2.2.21-1.10.3 and jsoup to 1.23.2 (from yokai)

## [1.14.2]

### Additions
- Bidirectional **Tracking & Tracker Account sync** with Yatagarasu Companion: syncs per-manga tracking records (MyAnimeList, AniList, Kitsu, MangaUpdates, etc.) and logged-in tracker sessions across devices and Suwayomi

## [1.14.1]

### Additions
- Sync manga cover URLs (`thumbnailUrl`) bidirectionally with Yatagarasu/Suwayomi so newly synced library entries display covers immediately before a manual refresh
- Show active **Visual Translate** mode alongside Suwayomi and LLM Translate in *Settings → Yatagarasu → Test connection*
- Live WorkManager progress indicator (`Syncing…`) and detailed library sync summary on *Sync now* in *Settings → Yatagarasu*, plus full Brazilian Portuguese (`pt-rBR`) localization for Yatagarasu Companion settings

### Fixes
- Fix manual *Sync now* being silently ignored on mobile data when *Only sync over Wi-Fi* is enabled or when a previous sync attempt was waiting in WorkManager retry backoff (`ExistingWorkPolicy.REPLACE` + `NetworkType.CONNECTED` for manual runs, capped retries)
- Fix wake-on-request reverse proxies (`HTTP 502/503/504/521–524` and container boot timeouts) failing immediately instead of waiting for Yatagarasu to finish waking up, and replace raw HTML error dumps with clean `<title>` status messages
- Fix library sync summary always showing *"nothing to do"* when no manga are marked for the KOReader shelf, and ensure shelf and library sync run independently so a failure in one does not skip the other

## [1.14.0]

### Additions
- Unified **Yatagarasu Companion v2** integration in *Settings → Yatagarasu* with Dual-Origin connectivity (LAN primary URL + automatic Tailscale/VPN fallback) and live route/latency/capability test
- Bidirectional library sync (Karasu ↔ Yatagarasu ↔ Suwayomi): categories, new manga, remote removals, chapter read/bookmark/page progress, merged sources, extension repos, and automatic sync on closing the reader
- Smart CBZ downloader: streams chapters already downloaded on Yatagarasu/Suwayomi over LAN (with optional server-side acquisition via Suwayomi/FlareSolverr) and transparent web fallback
- New **Yatagarasu (companion server)** translation engine + shared chapter translation (`<chapter>.json`) and series glossary (`SeriesNotes`) cache across devices
- Remote `.tachibk` cloud backups: upload latest backup, automatic upload of scheduled backups, and direct restore from Yatagarasu in *Settings → Data and storage*
- Assisted installation of missing extensions reported by the companion server

## [1.13.1]

### Additions
- Releases settings (Browse settings, or "Releases settings" in the window's menu): how many series
  the list holds (50 to 200), how often it is fetched again (1 to 14 days), and whether the window
  opens with "Hide what is in my library" already on
- A release the library already has (found by catalogue id or by name) carries the "In library"
  badge, without having to hide it

### Changes
- Releases show their English name when AniList has one among the synonyms, rather than the
  romanised title (two in three new series have no English title of their own yet). A list saved
  by 1.13.0 is fetched again once, to pick the names up
- Release genres are shown in the app's language, in the filter and on a release's page
- One-shots are left out of Releases, on AniList and on MangaDex: the window lists series to follow

### Fixes
- Release covers no longer show a red "0" and a dimmed cover: a release has no chapters by design
- The Popular button in Browse could stay unchecked and seem to do nothing on a source whose filters
  change after the screen opens (the releases' genres, which arrive with their list); filters are
  now compared with the source's current defaults by name
- The releases' genre filter is there on the first open, before any list was fetched, and keeps the
  same genres across refreshes (AniList's own list, plus any a MangaDex list adds)
- A release's cover follows the list when a refresh changes it
- Coming back from the releases settings reloads the list and its filters with them

## [1.13.0]

### Additions
- "Releases" (experimental), next to Recommendations in Browse: the 100 most popular manga, manhwa
  and manhua that started in the last 6 months, from AniList, or from MangaDex when AniList cannot
  be reached. The list is fetched again once a week when the source is opened, or from "Refresh"
  in its menu; nothing runs in the background. Every filter works on the saved list without asking
  the network again: period (1, 3 or 6 months), type, genres, status, "Hide what is in my library",
  and sorting by popularity, release date, score or title, both ascending and descending. Covers
  come straight from where the list came from
- Tapping a release opens a page of its own instead of a manga page, since there are no chapters to
  list until a source has it: cover and banner, every name, synopsis, status, start, chapter and
  volume counts, genres and tags, story and art, score, popularity, related series (sequels,
  prequels, spin-offs) and links, the official platform among them. "Search my sources" runs the
  global search with all of its names, Portuguese ones first, and says so when none of your
  sources has it
- Publication status from MangaDex and MangaUpdates, the two catalogues that actually mark hiatus
  and cancellation: it becomes the entry's status in the library, over AniList, Kitsu and
  MyAnimeList when they disagree, and a status you edited by hand is never overwritten. It is
  checked at the end of a library update, for the entries that update covered, each at most once
  a week and within two minutes per update
- Entries are matched on those catalogues by the ids of the trackers you bound first, then by an
  exact name, the source's Portuguese title included; same-named series are told apart by type
  (manga, manhwa, manhua) and by the year of the chapters, and an ambiguous match applies nothing.
  Their other names and tags join what the trackers and MangaBaka already provided
- Tracker search shows each result's other names under its title, and when the title finds
  nothing it tries up to five other names the entry is known by
- "Keep downloaded ahead" (Settings › Downloads, under "Download new chapters"): new chapters are
  downloaded on their own only up to that many unread chapters past the last one read (2 by
  default; "All chapters" keeps the old behaviour), and the reader tops it up as you finish
  chapters. Downloads you start yourself, from any menu, are never cut

### Changes
- "Remove after read" keeps the last N read chapters downloaded and removes every older read
  chapter of the entry, not just one, including those read in earlier sessions; unread chapters
  are never touched. Installs that never changed the setting now keep the last 2 read
- Download ahead delivers in reading order: the next chapters jump to the front of the queue,
  the one being read goes back to the end, and inside a chapter each page's address is looked up
  as its turn comes, so page 1 arrives first
- What the trackers say about publication status now reaches the library status, not only the
  calendar and the stats

### Fixes
- The download queue never started again after a download failed while it was stopped
- A failed page address lookup failed the whole chapter; it is retried like the images are
- Two requests for the same chapter at the same moment queued it twice
- Asking the reader for a chapter that was already queued at the back, or had failed, left it
  there; it now moves to the front and is retried
- MangaUpdates' "completely scanlated" was read as the series being finished; its status text is
  read instead ("Suspended" is a hiatus, "Dropped" and "Axed" are cancelled)
- An interrupted recommendations build could freeze an entry's status as if you had edited it
- Cancelling a library update did not stop its status lookups
- The download job started after a library update that had queued nothing
- Releases that were refreshed kept the title, status and genres they were first listed with

### Other
- What the trackers and catalogues know about an entry is written one entry at a time, re-read
  before each change, instead of all at the end from a copy taken at the start

## [1.12.0]

### Additions
- Translation engine "Google AI Studio (Gemini)", for the free API keys from aistudio.google.com.
  It sends a whole chapter in one request where the other engines send four or five, because
  Gemini's free tier is counted in requests a day; safety filters are turned down so fights and
  blood do not come back blocked, and running out of the day's requests says so instead of
  retrying
- "Gemini reads the pages" (on by default with Gemini): the page images go to Gemini, which finds
  the balloons, reads and translates them in one go — far better than on-device recognition on
  stylised lettering, balloons split line by line and vertical Japanese. About one request per 16
  pages; long strips are sent in overlapping bands. The colour behind the text and the balloon
  outline are still measured on the device
- Backups carry the extension repos, numbered as Mihon numbers them, so a Mihon backup brings its
  repos along too
- The library is identified on MangaBaka (which maps AniList, MyAnimeList, MangaUpdates, Kitsu,
  Anime-Planet and Shikimori) during the recommendations build: every entry, tracked or not, gets
  its ids elsewhere, its other names (Portuguese release names included), genres, defining tags
  and status. Migration and merged-source search use the names, the release calendar the status,
  the taste profile the tags. Bound tracks are looked up by id; anything else only on a
  near-identical title or a close one the author confirms
- Global search also tries a series' other names (from MangaBaka) on a source where the name you
  typed found nothing, the way merge search already did
- The manga page says when your sources are about N chapters behind the count MangaBaka reports,
  with a shortcut to look for it on other sources; once per count
- "Remove chapters read long ago" (Settings › Downloads): downloaded chapters read more than 7 to
  90 days ago are deleted, at most once a day, with the same category and bookmark exclusions as
  "Remove after read"
- "Check sources weekly" (Settings › Browse): once a week on Wi-Fi, each source the chosen
  categories read from is asked for one chapter list; what fails shows in Broken sources and in a
  notification — for categories library updates leave out
- Translation after download can wait for Wi-Fi (on by default): Gemini reading the pages uploads
  several megabytes per chapter. Chapters downloaded on mobile data are translated as soon as
  there is Wi-Fi, instead of being skipped
- Entries added to the library are identified on MangaBaka at the end of the next library update,
  instead of waiting for the next recommendations build

### Changes
- Settings: translation has a screen of its own (Settings › Translation), split into display,
  engine, languages, automatic and cache, instead of a dozen rows at the bottom of the reader's
  settings; the release calendar's options have their own category in Library, apart from the
  update ones; "Check sources weekly" sits with the other source options; and the descriptions
  there were shortened, with two that had gone wrong fixed (translating needs no download any more,
  and chapters downloaded on mobile data are translated later rather than skipped)
- Recommendations lean on what readers of your own series recommend: AniList is asked about up to
  40 of your favourites by id (ten per request) instead of 5 by title search, each suggestion is
  weighed by how many people backed it and how much you like the series it came from, and that
  is now the largest term in the score. Tags are weighed by how rare they are among the
  candidates, so broad ones like "Action" no longer decide everything, and AniList's
  best-of-genre catalogue is a milder lift. Anything already in the library — by id or by any of
  its names — is no longer suggested
- A batch Gemini blocks, or whose reply runs out of room or comes back as broken JSON, is split in
  half and retried instead of losing every line in it
- Restoring a Mihon backup writes the entries' notes into the restore log, since this app has
  nowhere to keep them, instead of dropping them silently

### Fixes
- The weekly source check is scheduled again on start, so it survives a reinstall or a restored
  backup; the translation privacy note and "Fit text to the balloon" were untranslated in pt-BR
- Stats: the status chart and filter use what the trackers and MangaBaka say when they know it,
  not only the source's own status (often "unknown", or "ongoing" years after the series ended);
  the tags chart merges the same genre spelled differently ("Ação", "Action", "action") and leaves
  out scanlation credits; and each entry's tracks and reading time are read once per visit
  instead of once per bar, which made the tags chart crawl on big libraries
- The recommendations' sort arrow did nothing: every order now follows it (↓ most first, ↑ least
  first), entries with no date or chapter count stay at the end either way, and the options are
  named for what they sort by ("Start date", "Chapters") instead of one direction

### Other
- What MangaBaka and the trackers found about each entry moved from one big preference into its
  own table, and into the backup with the entry it belongs to — so it survives a restore onto a
  fresh install, where every entry gets a new id

## [1.11.1]

### Changes
- Settings › Reader › Translation says what leaves the device: pages are read here, a cloud engine
  is sent the recognised text and never the images, and a chapter that is not downloaded is
  fetched from the source before it can be translated
- The translation cache forgets lines it has not used in a year instead of only ever growing

### Fixes
- A source that lists the same chapter twice — a repost under a new url, the same upload served by
  two of its endpoints — now shows one row. Same name, same scanlator and same number is what
  counts as a duplicate, so two scanlators' releases of chapter 5 both stay, and read state,
  bookmark and page progress follow the row that is kept
- Several screens could crash with a bare "NullPointerException" when a queued callback ran after
  the screen had already been left; migrating a batch of entries was the quickest way to hit it.
  Those callbacks now check the screen is still there before touching it
- Updating extensions could fail the whole job with "Can't toast on a thread that has not called
  Looper.prepare()". A message shown from background work now always reaches the main thread
- "Translate downloaded chapters" froze the app on a long series while it looked every chapter up
  on disk, and two chapters could end up translating at once — which on a metered engine spent
  twice the day's allowance
- A model id the provider does not have now says so and points at the settings field, instead of
  failing with "HTTP error 400"
- Merged sources: clearing the database deleted the hidden rows a merged source keeps its chapters
  on, and nothing put them back — the merge stayed listed and quietly stopped bringing chapters.
  Those rows are now left alone, and a merge whose row goes missing any other way rebuilds it on
  the next update
- Merged sources: chapters with no recognisable number — oneshots, extras, specials — were dropped
  from the merged source's contribution and are now listed, one row per title

### Other
- Tests for the chapter deduplication, for the merged sources' extras, and for the database
  cleanup sparing merged rows

## [1.11.0]

### Additions
- **Recommendations**, as a source of its own under "For you" in Browse. Learns a taste profile
  from what you read (reading is the driver; tracker scores only scale it; a dropped series counts
  against its tags; what you read long ago fades), then asks four public catalogues — AniList,
  MangaUpdates, Kitsu and MyAnimeList — for the best-rated and most-read series under every tag
  you are into, merges what they agree on (a series all four name scores highest), and finds each
  one in the sources your library uses, with MangaDex alternative titles as a fallback for pt-BR
  names. Your sources' own genre filters are searched too, deeper for stronger tags, and the
  trackers' "similar to" suggestions for your strongest seeds round it out. Everything is read in
  detail before it is shown and ranked on its full tags, tag pairs you like together, and the
  community's score
- Recommendations learn from you: long-press a cover for *Not interested* (its tags lose weight,
  relative to how much your library backs them) or *Already read*; adding to the library from the
  window reinforces the tags it was recommended for. Verdicts can be forgotten on the tags screen
- "Your tags" screen: every learned tag with its weight and how many series back it; drag a
  slider to fix a weight, add a tag, strike one that is not a genre, long-press to select and
  merge tags you consider the same. Merges, bans and weights are yours and are backed up
- Recommendations are built in batches of fifty up to the number you choose (25 to 500; Settings ›
  Browse › Recommendations), on a schedule (every week to every six months, at your hour, Wi-Fi
  only) that carries on the next day by itself when a big target needs more than one night, or on
  demand: "Fetch 50 more" adds a batch, "Rebuild from scratch" starts over. Stage-by-stage
  progress, a notification when done, and the list refreshes itself when the library grows by ten
  or more. How far back a "recent start" may go in the catalogues is a setting too
- Recommendation filters: only with these tags (only tags something in the list carries), include
  saved-but-unread, sort by best match / newest / fewest chapters, and "hide sources with
  unreliable dates" (on by default). A long-press on a cover says why it is there: tags or "like
  X", chapter count, last chapter, community score, and whether it is new, gone quiet or a bit
  outside your usual
- Trackers enrich the library overnight: their genres and tags join the entry's own (as a custom
  edit, so a refresh keeps them), and every other name they know feeds migration and merged-source
  search — which is where a scanlator's own Portuguese title finally finds the series elsewhere
- Merged sources: the app looks overnight for library entries on your other sources and offers a
  one-tap merge on the entry's page
- Release calendar: month view (toggle in the app bar), "Arrived today", "On hiatus", a "Only what
  I'm caught up on" filter (also honoured by the widget and the morning digest), a "probably"
  estimate for entries too new to have a rhythm (borrowed from the source's other series), and
  tracker status (AniList, MAL, Kitsu, MangaUpdates) overriding a source that never updated its own
- Webtoon reader: "continue reading" returns to the exact spot on a tall page, a tenth of a
  screen early, instead of the top of the page
- Dracula / Alucard theme (follows the system: Alucard light, Dracula dark)
- Category rules, "Your tags" and the release calendar share the app's standard app bar

### Changes
- "Hide library items" in Browse is now on by default: what you already have on a source no
  longer shows up when browsing that source
- Recommendations skip one-shots (by tag, title or chapter names), series with no chapters, and
  series gone quiet for longer than their size allows (three months for a new one, up to two years
  for a long one; finished series are exempt). Series from sources that report no real dates are
  ranked lower and hidden by default, and their chapter count does not make them "new". Every
  rebuild starts from nothing: the previous list and the rows it left behind are discarded first
- Tag names are unified across languages (Ação / Action / Acción), and source metadata dressed as
  a genre ("Classificação: Sugestivo", scanlator names, years) is dropped
- Merged-source search no longer offers the entry's own source or sources already merged in, and
  tries the series' other names on a source that found nothing under the library title
- A weekly series that posted late once keeps expecting its usual weekday
- One slot in five on the recommendation list goes to something a little outside your usual, so
  the list keeps surprising instead of narrowing on the same five tags

### Fixes
- Tapping an extension group header did nothing: the row's ripple was on a child view, and a
  clickable child swallows the touch before it reaches the row the click listener is on
- Sources that report every chapter as uploaded "0 minutes ago" no longer rewrite every chapter on
  each update, pollute "recently updated", or fool the release calendar and the recommendations:
  such dates are treated as unknown, and the calendar learns from when chapters actually arrive
- Release calendar: a source that stamps a date as midnight UTC no longer lands a day early west
  of Greenwich; webtoon "current page" was one behind when the image was taller than the screen
- Release estimates are recalculated once when the estimator changes, instead of staying wrong
  until each series' next fetch
- Recommendations: a stale list could survive a rebuild that finished while the screen was
  covered; a re-rank could overwrite a batch the build had just written; looking a title up in the
  sources ran one source at a time with no timeout, so one silent source could hold a build for
  an hour; "Fetch 50 more" did nothing once the target was met
- Tag names from sources and from your own typing are sanitised before they are sent to AniList
  or Kitsu

### Other
- Chapter memo is treated as source-owned; per-chapter reading offsets live in a preference

## [1.10.3]

### Additions
- DeepSeek as a translation engine. The API key and the model are now kept per engine, so switching
  between OpenRouter and DeepSeek no longer means typing the key back in
- Translation notes grow on their own: the engine reports the names and terms it settled on, and
  later chapters of the series are told to reuse them
- Extension list: tap a group header to roll it up or open it again; what is rolled up is remembered
- Reader › Translation › "Fit text to the balloon" (experimental, off by default) — measures the
  speech balloon off the page instead of guessing it from the text, so translations letter larger

### Changes
- An extension carried by several repos at the same version is listed once instead of once per repo
- Only the glossary terms a batch actually mentions are sent to the engine, instead of all of them
  with every batch of every chapter

### Fixes
- Sources that keep their own id on a chapter failed to open every chapter with "Refresh chapter
  list", refreshing included — Asura Scans is the one that brought it up. That metadata
  (extensions-lib 1.6 `memo`) was thrown away when the chapter was stored, and is now kept, backed
  up and restored
- A merged source that only implements the combined 1.6 chapter-list call could not serve as a
  fallback
- The merged-source fallback never ran in the reader: it asked about the borrowed chapter's own
  row, which has no merges, instead of the manga being read
- A chapter borrowed from a merged source had its translation filed in one place when downloaded
  and another when read online, so neither could find the other's
- The chapter translator asked the manga's own source for the pages of a borrowed chapter, and
  translated nothing

## [1.10.2]

First Karasu release. Based on [yokai 1.10.2](https://github.com/null2264/yokai/releases/tag/v1.10.2) — everything below under "From yokai" is inherited from upstream.

### Karasu
- Rebrand to Karasu (own `applicationId`, icons, widgets)
- KOReader shelf sync: push selected manga as CBZ to a self-hosted container, read back finished chapters, filter conditions
- Release calendar with schedule/interval and grace period per manga, plus missing-chapter detection
  - Set a manga's release frequency by hand from its ⋮ menu when the measured one is wrong
  - Fix a series that skipped a week being shown next week instead of today
  - Fix several scanlators (or merged sources) posting the same chapter being counted as several releases, which made weekly series look stalled
  - Finished series (completed, cancelled, licensed) no longer sit under "stalled"
- Merged sources on manga details
  - Fix chapters read through a merged source missing from History and "continue reading"
  - Merged sources now follow the manga through a source migration
  - Merging a series that is already in the library as its own entry folds that entry in (categories kept)
  - Per source: keep only as a fallback (no updates, no chapters listed), or make it the primary source
  - Marking a chapter read also marks its other-language rows
- FlareSolverr support for Cloudflare bypass
- Disk caching for Coil images
- Chapter translation (OCR + ML Kit / OpenRouter)
  - Translate a chapter without downloading it (pages go through the reader's image cache)
  - Translations are cached per line, so re-translating and recurring lines cost no requests
  - Per-manga translation notes (names, honorifics, terms) handed to the LLM engine
  - Long-press a page → "Translated bubbles" to see the original text and correct a translation
  - "Translate downloaded chapters" on the manga menu
  - Fix the OpenRouter API key being written into backups
- Remove Firebase Crashlytics/Analytics (crash logs stay local: crash screen + "Dump crash logs")
- Remove Shikimori tracker
- Vendor FlexibleAdapter (JitPack no longer builds it)

### From yokai

#### Additions
- Add random library sort
- Add the ability to save search queries
- Add toggle to enable/disable hide source on swipe (@Hiirbaf)
- Add the ability to mark duplicate read chapters as read (@AntsyLich)
- Add option to zoom into full covers (@Hiirbaf)
- Add APNG support for Android 9+ (@lalalasupa0)
- Add markdown support to entry description (@luigidotmoe)
  - Fix text disappeared when it's surrounded by `<>` (@lalalasupa0)

#### Changes
- Temporarily disable log file
- Categories' header now show filtered count when you search the library when you have "Show number of items" enabled (@LeeSF03)
- Chapter progress now saved everything the page is changed
- Adjust sorting order to be more consistent (@Astyyyyy)
- Improve Local Source when loading from `android/data` (@lalalasupa0)
- Refresh available extensions list when an extension repo is added or removed
- Replace filter FAB with Floating Toolbar when browsing source
- Show FAB button to read/resume chapter when start/continue reading button is off-screen
- LocalSource entries no longer auto-refresh when opened (@lalalasupa0)
- Long tap chapters on Reader now mark it as read (@lalalasupa0)

#### Fixes
- Allow users to bypass onboarding's permission step if Shizuku is installed
- Fix Recents page shows "No recent chapters" instead of a loading screen
- Fix not fully loaded entries can't be selected on Library page
- Fix certain Infinix devices being unable to use any "Open link in browser" actions, including tracker setup (@MajorTanya)
- Fix source filter bottom sheet unable to be fully scrolled to the bottom
- Prevent potential "Comparison method violates its general contract!" crash
- Fix staggered grid cover being squashed for local source (@AwkwardPeak7)
- Fix GPU crash when setting cover from downloaded chapters (@Angrevol)
- Fix crashes when handling certain sources' deep links (@Hiirbaf)
- Properly filter sources by extension (@Hiirbaf)
- Fix crashes caused by RecyclerView stable id (@MuhamadSyabitHidayattulloh)
- Fix paused download notification is not shown (@MuhamadSyabitHidayattulloh)
- Disable auto refresh entry from Local Source (@lalalasupa0)
- Fix extension download stuck on pending state
- Only solve Cloudflare with WebView if it's not geoblock (@AwkwardPeak7)
- Fix cover from LocalSource sometimes didn't load (@lalalasupa0)

#### Translation
- Update translations from Weblate

#### Other
- Refactor Library to utilize Flow even more
- Refactor EmptyView to use Compose
- Refactor Reader ChapterTransition to use Compose (@arkon)
- [Experimental] Add modified version of LargeTopAppBar that mimic J2K's ExpandedAppBarLayout
- Refactor About page to use Compose
- Adjust Compose-based pages' transition to match J2K's Conductor transition
- Resolve deprecation warnings
  - Kotlin's context-receiver, schedule for removal on Kotlin v2.1.x and planned to be replaced by context-parameters on Kotlin v2.2
  - Project.exec -> Providers.exec
  - Remove internal API usage to retrieve Kotlin version for kotlin-stdlib
- Move :core module to :core:main
  - Move archive related code to :core:archive (@AntsyLich)
- Refactor Library to store LibraryMap instead of flatten list of LibraryItem
  - LibraryItem abstraction to make it easier to manage
  - LibraryManga no longer extend MangaImpl
- Update dependency gradle to v8.12
- Update user agent (@Hiirbaf)
- Update serialization to v1.8.1
- Update dependency io.github.fornewid:material-motion-compose-core to v2.0.1
- Update lifecycle to v2.9.0
- Update dependency org.jsoup:jsoup to v1.21.2
- Update dependency org.jetbrains.kotlinx:kotlinx-collections-immutable to v0.4.0
- Update dependency io.mockk:mockk to v1.14.2
- Update dependency io.coil-kt.coil3:coil-bom to v3.4.0
- Update dependency com.squareup.okio:okio to v3.12.0
- Update dependency com.google.firebase:firebase-bom to v33.14.0
- Update dependency com.google.accompanist:accompanist-themeadapter-material3 to v0.36.0
- Update dependency com.github.requery:sqlite-android to v3.49.0
- Update dependency com.getkeepsafe.taptargetview:taptargetview to v1.15.0
- Update dependency androidx.window:window to v1.4.0
- Update dependency androidx.webkit:webkit to v1.13.0
- Update dependency androidx.sqlite:sqlite-ktx to v2.5.1
- Update dependency androidx.sqlite:sqlite to v2.5.1
- Update dependency androidx.recyclerview:recyclerview to v1.4.0
- Update dependency androidx.core:core-ktx to v1.17.0
- Update dependency androidx.core:core-splashscreen to v1.2.0
- Update dependency androidx.compose:compose-bom to v2026.02.00
- Update aboutlibraries to v13.1.0
- Update plugin kotlinter to v5.1.0
- Update plugin gradle-versions to v0.52.0
- Update okhttp monorepo to v5.0.0-alpha.16
- Update moko to v0.25.1
- Update dependency org.jetbrains.kotlinx:kotlinx-coroutines-bom to v1.10.2
- Update dependency me.zhanghai.android.libarchive:library to v1.1.5
- Update dependency io.insert-koin:koin-bom to v4.0.4
- Update dependency com.android.tools:desugar_jdk_libs to v2.1.5
- Update dependency androidx.work:work-runtime-ktx to v2.10.1
- Update dependency androidx.constraintlayout:constraintlayout to v2.2.1
- Update plugin firebase-crashlytics to v3.0.3
- Update null2264/actions digest to 363cb9c
- Update dependency io.github.pdvrieze.xmlutil:core-android to v0.91.1
- Improve X-Requested-With spoof to support newer WebView versions (@Hiirbaf)
- Update agp to v8.12.2
- Update activity to v1.11.0
- Update lifecycle to v2.9.4
- Update sqldelight to v2.2.1
- Update dependency com.google.android.material:material to v1.14.0-alpha09
- Update dependency androidx.compose.material3:material3 to v1.5.0-alpha14
- Minimize memory usage by reducing in-memory cover cache size (@Lolle2000la)

## [1.9.7.5]

### Fixes
- Add missing ProtoBuf singleton definition to the DI for extensions

## [1.9.7.4]

### Other
- Prioritize extension classpath over app
- Update kotlin monorepo to v2.3.10
- Update dependency gradle to v8.14.4

## [1.9.7.3]

### Fixes
- More `Comparison method violates its general contract!` crash prevention

## [1.9.7.2]

### Fixes
- Fix MyAnimeList timeout issue

## [1.9.7.1]

### Fixes
- Prevent `Comparison method violates its general contract!` crashes

## [1.9.7]

### Changes
- Adjust log file to only log important information by default

### Fixes
- Fix sorting by latest chapter is not working properly
- Prevent some NPE crashes
- Fix some flickering issues when browsing sources
- Fix download count is not updating

### Translation
- Update Korean translation (@Meokjeng)

### Other
- Update NDK to v27.2.12479018

## [1.9.6]

### Fixes
- Fix some crashes

## [1.9.5]

### Changes
- Entries from local source now behaves similar to entries from online sources

### Fixes
- Fix new chapters not showing up in `Recents > Grouped`
- Add potential workarounds for duplicate chapter bug
- Fix favorite state is not being updated when browsing source

### Other
- Update dependency androidx.compose:compose-bom to v2024.12.01
- Update plugin kotlinter to v5
- Update plugin gradle-versions to v0.51.0
- Update kotlin monorepo to v2.1.0

## [1.9.4]

### Fixes
- Fix chapter date fetch always null causing it to not appear on Updates tab

## [1.9.3]

### Fixes
- Fix slow chapter load
- Fix chapter bookmark state is not persistent

### Other
- Refactor downloader
  - Replace RxJava usage with Kotlin coroutines
  - Replace DownloadQueue with Flow to hopefully fix ConcurrentModificationException entirely

## [1.9.2]

### Changes
- Adjust chapter title-details contrast
- Make app updater notification consistent with other notifications

### Fixes
- Fix "Remove from read" not working properly

## [1.9.1]

### Fixes
- Fix chapters cannot be opened from `Recents > Grouped` and `Recents > All`
- Fix crashes caused by malformed XML
- Fix potential memory leak

### Other
- Update dependency io.github.kevinnzou:compose-webview to v0.33.6
- Update dependency org.jsoup:jsoup to v1.18.3
- Update voyager to v1.1.0-beta03
- Update dependency androidx.annotation:annotation to v1.9.1
- Update dependency androidx.constraintlayout:constraintlayout to v2.2.0
- Update dependency androidx.glance:glance-appwidget to v1.1.1
- Update dependency com.google.firebase:firebase-bom to v33.7.0
- Update fast.adapter to v5.7.0
- Downgrade dependency org.conscrypt:conscrypt-android to v2.5.2

## [1.9.0]

### Additions
- Sync DoH provider list with upstream (added Mullvad, Control D, Njalla, and Shecan)
- Add option to enable verbose logging
- Add category hopper long-press action to open random series from **any** category
- Add option to enable reader debug mode
- Add option to adjust reader's hardware bitmap threshold (@AntsyLich)
  - Always use software bitmap on certain devices (@MajorTanya)
- Add option to scan local entries from `/storage/(sdcard|emulated/0)/Android/data/<yokai>/files/local`

### Changes
- Enable 'Split Tall Images' by default (@Smol-Ame)
- Minor visual adjustments
- Tell user to restart the app when User-Agent is changed (@NGB-Was-Taken)
- Re-enable fetching licensed manga (@Animeboynz)
- Bangumi search now shows the score and summary of a search result (@MajorTanya)
- Logs are now written to a file for easier debugging
- Bump default user agent (@AntsyLich)
- Custom cover is now compressed to WebP to prevent OOM crashes

### Fixes
- Fix only few DoH provider is actually being used (Cloudflare, Google, AdGuard, and Quad9)
- Fix "Group by Ungrouped" showing duplicate entries
- Fix reader sometimes won't load images
- Handle some uncaught crashes
- Fix crashes due to GestureDetector's firstEvent is sometimes null on some devices
- Fix download failed due to invalid XML 1.0 character
- Fix issues with shizuku in a multi-user setup (@Redjard)
- Fix some regional/variant languages is not listed in app language option
- Fix browser not opening in some cases in Honor devices (@MajorTanya)
- Fix "ConcurrentModificationException" crashes
- Fix Komga unread badge, again
- Fix default category can't be updated manually
- Fix crashes trying to load Library caused by cover being too large

### Other
- Simplify network helper code
- Fully migrated from StorIO to SQLDelight
- Update dependency com.android.tools:desugar_jdk_libs to v2.1.3
- Update moko to v0.24.4
- Refactor trackers to use DTOs (@MajorTanya)
  - Fix AniList `ALSearchItem.status` nullibility (@Secozzi)
- Replace Injekt with Koin
- Remove unnecessary permission added by Firebase
- Remove unnecessary features added by Firebase
- Replace BOM dev.chrisbanes.compose:compose-bom with JetPack's BOM
- Update dependency androidx.compose:compose-bom to v2024.11.00
- Update dependency com.google.firebase:firebase-bom to v33.6.0
- Update dependency com.squareup.okio:okio to v3.9.1
- Update activity to v1.9.3
- Update lifecycle to v2.8.7
- Update dependency me.zhanghai.android.libarchive:library to v1.1.4
- Update agp to v8.7.3
- Update junit5 monorepo to v5.11.3
- Update dependency androidx.test.ext:junit to v1.2.1
- Update dependency org.jetbrains.kotlinx:kotlinx-collections-immutable to v0.3.8
- Update dependency org.jsoup:jsoup to v1.18.1
- Update dependency org.jetbrains.kotlinx:kotlinx-coroutines-bom to v1.9.0
- Update serialization to v1.7.3
- Update dependency gradle to v8.11.1
- Update dependency androidx.webkit:webkit to v1.12.0
- Update dependency io.mockk:mockk to v1.13.13
- Update shizuku to v13.1.5
  - Use reflection to fix shizuku breaking changes (@Jobobby04)
- Bump compile sdk to 35
  - Handle Android SDK 35 API collision (@AntsyLich)
- Update kotlin monorepo to v2.0.21
- Update dependency androidx.work:work-runtime-ktx to v2.10.0
- Update dependency androidx.core:core-ktx to v1.15.0
- Update dependency io.coil-kt.coil3:coil-bom to v3.0.4
- Update xml.serialization to v0.90.3
- Update dependency co.touchlab:kermit to v2.0.5
- Replace WebView to use Compose (@arkon)
  - Fixed Keyboard is covering web page inputs
- Increased `tryToSetForeground` delay to fix potential crashes (@nonproto)
- Update dependency org.conscrypt:conscrypt-android to v2.5.3
- Port upstream's download cache system

## [1.8.5.13]

### Fixed
- Fix version checker

## [1.8.5.12]

### Fixed
- Fixed scanlator data sometimes disappear

## [1.8.5.11]

### Fixed
- Fixed crashes caused by Bangumi invalid status

## [1.8.5.10]

### Fixes
- Fixed scanlator filter not working properly

## [1.8.5.9]

### Changes
- Revert create backup to use file picker

## [1.8.5.8]

### Other
- Separate backup error log when destination is null or not a file
- Replace com.github.inorichi.injekt with com.github.null2264.injekt

## [1.8.5.7]

### Fixes
- Fixed more NPE crashes

## [1.8.5.6]

### Fixes
- Fixed NPE crash on tablets

## [1.8.5.5]

### Fixes
- Fixed crashes caused by certain extension implementation
- Fixed "Theme buttons based on cover" doesn't work properly
- Fixed library cover images looks blurry then become sharp after going to
  entry's detail screen

### Other
- More StorIO to SQLDelight migration effort
- Update dependency dev.chrisbanes.compose:compose-bom to v2024.08.00-alpha02
- Update kotlin monorepo to v2.0.20
- Update aboutlibraries to v11.2.3
- Remove dependency com.github.leandroBorgesFerreira:LoadingButtonAndroid

## [1.8.5.4]

### Fixes
- Fixed custom cover set from reader didn't show up on manga details

## [1.8.5.3]

### Additions
- Add toggle to enable/disable chapter swipe action(s)
- Add toggle to enable/disable webtoon double tap to zoom

### Changes
- Custom cover now shown globally

### Fixes
- Fixed chapter number parsing (@Naputt1)
- Reduced library flickering (still happened in some cases when the cached image size is too different from the original image size, but should be reduced quite a bit)
- Fixed entry details header didn't update when being removed from library

### Other
- Refactor chapter recognition (@stevenyomi)
- (Re)added unit test for chapter recognition
- More StorIO to SQLDelight migration effort
- Target Android 15
- Adjust manga cover cache key
- Refactor manga cover fetcher (@ivaniskandar, @AntsyLich, @null2264)

## [1.8.5.2]

### Fixes
- Fixed some preference not being saved properly

### Other
- Update dependency co.touchlab:kermit to v2.0.4
- Update lifecycle to v2.8.4

## [1.8.5.1]

### Fixes
- Fixed library showing duplicate entry when using dynamic category

## [1.8.5]

### Additions
- Add missing "Max automatic backups" option on experimental Data and Storage setting menu
- Add information on when was the last time backup automatically created to experimental Data and Storage setting menu
- Add monochrome icon

### Changes
- Add more info to WorkerInfo page
  - Added "next scheduled run"
  - Added attempt count
- `english` tag no longer cause reading mode to switch to LTR (@mangkoran)
- `chinese` tag no longer cause reading mode to switch to LTR
- `manhua` tag no longer cause reading mode to switch to LTR
- Local source manga's cover now being invalidated on refresh
- It is now possible to create a backup without any entries using experimental Data and Storage setting menu
- Increased default maximum automatic backup files to 5
- It is now possible to edit a local source entry without adding it to library
- Long Strip and Continuous Vertical background color now respect user setting
- Display Color Profile setting no longer limited to Android 8 or newer
- Increased long strip cache size to 4 for Android 8 or newer (@FooIbar)
- Use Coil pipeline to handle HEIF images

### Fixes
- Fixed auto backup, auto extension update, and app update checker stop working
  if it crash/failed
- Fixed crashes when trying to reload extension repo due to connection issue
- Fixed tap controls not working properly after zoom (@arkon, @Paloys, @FooIbar)
- Fixed (sorta, more like workaround) ANR issues when running background tasks, such as updating extensions (@ivaniskandar)
- Fixed split (downloaded) tall images sometimes doesn't work
- Fixed status bar stuck in dark mode when app is following system theme
- Fixed splash screen state only getting updates if library is empty (Should slightly reduce splash screen duration)
- Fixed kitsu tracker issue due to domain change
- Fixed entry custom cover won't load if entry doesn't have cover from source
- Fixed unread badge doesn't work properly for some sources (notably Komga)
- Fixed MAL start date parsing (@MajorTanya)

### Translation
- Update Japanese translation (@akir45)
- Update Brazilian Portuguese translation (@AshbornXS)
- Update Filipino translation (@infyProductions)

### Other
- Re-added several social media links to Mihon
- Some code refactors
  - Simplify some messy code
  - Rewrite version checker
  - Rewrite Migrator (@ghostbear)
  - Split the project into several modules
  - Migrated i18n to use Moko Resources
  - Removed unnecessary dependencies (@null2264, @nonproto)
- Update firebase bom to v33.1.0
- Replace com.google.android.gms:play-services-oss-licenses with com.mikepenz:aboutlibraries
- Update dependency com.google.gms:google-services to v4.4.2
- Add crashlytics integration for Kermit
- Replace ProgressBar with ProgressIndicator from Material3 to improve UI consistency
- More StorIO to SQLDelight migrations
  - Merge lastFetch and lastRead query into library_view VIEW
  - Migrated a few more chapter related queries
  - Migrated most of the manga related queries
- Bump dependency com.github.tachiyomiorg:unifile revision to a9de196cc7
- Update project to Kotlin 2.0 (v2.0.10)
- Update compose bom to v2024.08.00-alpha01
- Refactor archive support to use `libarchive` (@FooIbar)
- Use version catalog for gradle plugins
- Update dependency org.jsoup:jsoup to v1.7.1
- Bump dependency com.github.tachiyomiorg:image-decoder revision to 41c059e540
- Update dependency io.coil-kt.coil3 to v3.0.0-alpha10
- Update Android Gradle Plugin to v8.5.2
- Update gradle to v8.9
- Start using Voyager for navigation
- Update dependency androidx.work:work-runtime-ktx to v2.9.1
- Update dependency androidx.annotation:annotation to v1.8.2

## [1.8.4.6]

### Fixes
- Fixed scanlator filter not working properly if it contains " & "

### Other
- Removed dependency com.dmitrymalkovich.android:material-design-dimens
- Replace dependency br.com.simplepass:loading-button-android with
  com.github.leandroBorgesFerreira:LoadingButtonAndroid
- Replace dependency com.github.florent37:viewtooltip with
  com.github.CarlosEsco:ViewTooltip

## [1.8.4.5]

### Fixes
- Fixed incorrect library entry chapter count

## [1.8.4.4]

### Fixes
- Fixed incompatibility issue with J2K backup file

## [1.8.4.3]

### Fixes
- Fixed "Open source repo" icon's colour

## [1.8.4.2]

### Changes
- Changed "Open source repo" icon to prevent confusion

## [1.8.4.1]

### Fixes
- Fixed saving combined pages not doing anything

## [1.8.4]

### Additions
- Added option to change long tap browse and recents nav behaviour
  - Added browse long tap behaviour to open global search (@AshbornXS)
  - Added recents long tap behaviour to open last read chapter (@AshbornXS)
- Added option to backup sensitive settings (such as tracker login tokens)
- Added beta version of "Data and storage" settings (can be accessed by long tapping "Data and storage")

### Changes
- Remove download location redirection from `Settings > Downloads`
- Moved cache related stuff from `Settings > Advanced` to `Settings > Data and storage`
- Improve webview (@AshbornXS)
  - Show url as subtitle
  - Add option to clear cookies
  - Allow zoom
- Handle urls on global search (@AshbornXS)
- Improve download queue (@AshbornXS)
  - Download badge now show download queue count
  - Add option to move series to bottom
- Only show "open repo url" button when repo url is not empty

### Fixes
- Fix potential crashes for some custom Android rom
- Allow MultipartBody.Builder for extensions
- Refresh extension repo now actually refresh extension(s) trust status
- Custom manga info now relink properly upon migration
- Fixed extension repo list did not update when a repo is added via deep link
- Fixed download unread trying to download filtered (by scanlator) chapters
- Fixed extensions not retaining their repo url
- Fixed more NullPointerException crashes
- Fixed split layout caused non-split images to not load

### Other
- Migrate some StorIO queries to SQLDelight, should improve stability
- Migrate from Timber to Kermit
- Update okhttp monorepo to v5.0.0-alpha.14
- Refactor backup code
  - Migrate backup flags to not use bitwise
  - Split it to several smaller classes
- Update androidx.compose.material3:material3 to v1.3.0-beta02

## [1.8.3.4]

### Fixes
- Fixed crashes caused by invalid ComicInfo XML

  If this caused your custom manga info to stop working, try resetting it by deleting `ComicInfoEdits.xml` file located in `Android/data/eu.kanade.tachiyomi.yokai`

- Fixed crashes caused by the app trying to round NaN value

## [1.8.3.3]

### Changes
- Crash report can now actually be disabled

### Other
- Loading GlobalExceptionHandler before Crashlytics

## [1.8.3.2]

### Other
- Some more NullPointerException prevention that I missed

## [1.8.3.1]

### Other
- A bunch of NullPointerException prevention

## [1.8.3]

### Additions
- Extensions now can be trusted by repo

### Changes
- Extensions now required to have `repo.json`

### Other
- Migrate to SQLDelight
- Custom manga info is now stored in the database

## [1.8.2]

### Additions
- Downloaded chapters now include ComicInfo file
- (LocalSource) entry chapters' info can be edited using ComicInfo

### Fixes
- Fixed smart background colour by page failing causing the image to not load
- Fixed downloaded chapter can't be opened if it's too large
- Downloaded page won't auto append chapter ID even tho the option is enabled

### Other
- Re-route nightly to use its own repo, should fix "What's new" page

## [1.8.1.2]

### Additions
- Added a couple new tags to set entry as SFW (`sfw` and `non-erotic`)

### Fixes
- Fixed smart background colour by page failing causing the image to not load

### Other
- Re-route nightly to use its own repo, should fix "What's new" page

## [1.8.1.1]

### Fixes
- Fixed crashes when user try to edit an entry

## [1.8.1]

### Additions
- (Experimental) Option to append chapter ID to download filename to avoid conflict

### Changes
- Changed notification icon to use Yōkai's logo instead
- Yōkai is now ComicInfo compliant. [Click here to learn more](https://anansi-project.github.io/docs/comicinfo/intro)
- Removed "Couldn't split downloaded image" notification to reduce confusion. It has nothing to do with unsuccessful split, it just think it shouldn't split the image

### Fixes
- Fixed not being able to open different chapter when a chapter is already opened
- Fixed not being able to read chapters from local source
- Fixed local source can't detect archives

### Other
- Wrap SplashState to singleton factory, might fix issue where splash screen shown multiple times
- Use Okio instead of `java.io`, should improve reader stability (especially long strip)

## [1.8.0.2]

### Fixes
- Fixed app crashes when backup directory is null
- Fixed app asking for All Files access permission when it's no longer needed

## [1.8.0.1]

### Additions
- Added CrashScreen

### Fixes
- Fixed version checker for nightly against hotfix patch version
- Fixed download cache causes the app to crash

## [1.8.0]

### Additions
- Added cutout support for some pre-Android P devices
- Added option to add custom colour profile
- Added onboarding screen

### Changes
- Permanently enable 32-bit colour mode
- Unified Storage™ ([Click here](https://mihon.app/docs/faq/storage#migrating-from-tachiyomi-v0-14-x-or-earlier) to learn more about it)

### Fixes
- Fixed cutout behaviour for Android P
- Fixed some extensions doesn't detect "added to library" entries properly ([GH-40](https://github.com/null2264/yokai/issues/40))
- Fixed nightly and debug variant doesn't include their respective prefix on their app name
- Fixed nightly version checker

### Other
- Update dependency com.github.tachiyomiorg:image-decoder to e08e9be535
- Update dependency com.github.null2264:subsampling-scale-image-view to 338caedb5f
- Added Unit Test for version checker
- Use Coil pipeline instead of SSIV for image decode whenever possible, might improve webtoon performance
- Migrated from Coil2 to Coil3
- Update compose compiler to v1.5.14
- Update dependency androidx.compose.animation:animation to v1.6.7
- Update dependency androidx.compose.foundation:foundation to v1.6.7
- Update dependency androidx.compose.material:material to v1.6.7
- Update dependency androidx.compose.ui:ui to v1.6.7
- Update dependency androidx.compose.ui:ui-tooling to v1.6.7
- Update dependency androidx.compose.ui:ui-tooling-preview to v1.6.7
- Update dependency androidx.compose.material:material-icons-extended to v1.6.7
- Update dependency androidx.lifecycle:lifecycle-viewmodel-compose to v2.8.0
- Update dependency androidx.activity:activity-ktx to v1.9.0
- Update dependency androidx.activity:activity-compose to v1.9.0
- Update dependency androidx.annotation:annotation to v1.8.0
- Update dependency androidx.browser:browser to v1.8.0
- Update dependency androidx.core:core-ktx to v1.13.1
- Update dependency androidx.lifecycle:lifecycle-viewmodel-ktx to v2.8.0
- Update dependency androidx.lifecycle:lifecycle-livedata-ktx to v2.8.0
- Update dependency androidx.lifecycle:lifecycle-common to v2.8.0
- Update dependency androidx.lifecycle:lifecycle-process to v2.8.0
- Update dependency androidx.lifecycle:lifecycle-runtime-ktx to v2.8.0
- Update dependency androidx.recyclerview:recyclerview to v1.3.2
- Update dependency androidx.sqlite:sqlite to v2.4.0
- Update dependency androidx.webkit:webkit to v1.11.0
- Update dependency androidx.work:work-runtime-ktx to v2.9.0
- Update dependency androidx.window:window to v1.2.0
- Update dependency com.google.firebase:firebase-crashlytics-gradle to v3.0.1
- Update dependency com.google.gms:google-services to v4.4.1
- Update dependency com.google.android.material:material to v1.12.0
- Update dependency com.squareup.okio:okio to v3.8.0
- Update dependency com.google.firebase:firebase-bom to v33.0.0
- Update dependency org.jetbrains.kotlin:kotlin-gradle-plugin to v1.9.24
- Update dependency org.jetbrains.kotlin:kotlin-serialization to v1.9.24
- Update dependency org.jetbrains.kotlinx:kotlinx-serialization-json to v1.6.2
- Update dependency org.jetbrains.kotlinx:kotlinx-serialization-json-okio to v1.6.2
- Update dependency org.jetbrains.kotlinx:kotlinx-serialization-protobuf to v1.6.2
- Update dependency org.jetbrains.kotlinx:kotlinx-coroutines-android to v1.8.0
- Update dependency org.jetbrains.kotlinx:kotlinx-coroutines-core to v1.8.0
- Resolved some compile warnings
- Update dependency com.github.tachiyomiorg:unifile to 7c257e1c64

## [1.7.14]

### Changes
- Added splash to reader (in case it being opened from shortcut)
- Increased long strip split height
- Use normalized app name by default as folder name

### Fixes
- Fixed cutout support being broken

### Other
- Move AppState from DI to Application class to reduce race condition

## [1.7.13]

### Additions
- Ported Tachi's cutout option
- Added Doki theme (dark only)

### Changes
- Repositioned cutout options in settings
- Splash icon now uses coloured variant of the icon
- Removed deep link for sources, this should be handled by extensions
- Removed braces from nightly (and debug) app name

### Fixes
- Fixed preference summary not updating after being changed once
- Fixed legacy appbar is visible on compose when being launched from deeplink
- Fixed some app icon not generated properly
- Fixed splash icon doesn't fit properly on Android 12+

### Other
- Migrate to using Android 12's SplashScreen API
- Clean up unused variables from ExtensionInstaller

## [1.7.12]

### Additions
- Scanlator filter is now being backed up (@jobobby04)

### Fixes
- Fixed error handling for MAL tracking (@AntsyLich)
- Fixed extension installer preference incompatibility with modern Tachi

### Other
- Split PreferencesHelper even more
- Simplify extension install issue fix (@AwkwardPeak7)
- Update dependency com.github.tachiyomiorg:image-decoder to fbd6601290
- Replace dependency com.github.jays2kings:subsampling-scale-image-view with com.github.null2264:subsampling-scale-image-view
- Update dependency com.github.null2264:subsampling-scale-image-view to e3cffd59c5

## [1.7.11]

### Fixes
- Fixed MAL tracker issue (@AntsyLich)
- Fixed trusting extension caused it to appear twice

### Other
- Change Shikimori client from Tachi's to Yōkai's
- Move TrackPreferences to PreferenceModule

## [1.7.10]

### Addition
- Content type filter to hide SFW/NSFW entries
- Confirmation before revoking all trusted extension

### Changes
- Revert Webcomic -> Webtoon

### Fixes
- Fix app bar disappearing on (scrolled) migration page
- Fix installed extensions stuck in "installable" state
- Fix untrusted extensions not having an icon

### Other
- Changed (most) trackers' client id and secret
- Add or changed user-agent for trackers

## [1.7.9]

### Other
- Sync project with J2K [v1.7.4](https://github.com/Jays2Kings/tachiyomiJ2K/releases/tag/v1.7.4)

## [1.7.8]

### Changes
- Local source now try to find entries not only in `Yōkai/` but also in `Yokai/` and `TachiyomiJ2K/` for easier migration

### Other
- Changed AniList and MAL clientId, you may need to logout and re-login

## [1.7.7]

### Changes
- Hopper icon now changes depending on currently active group type (J2K)

### Fixes
- Fixed bookmarked entries not being detected as bookmarked on certain extensions

## [1.7.6]

### Additions
- Shortcut to Extension Repos from Browser -> Extensions page
- Added confirmation before extension repo deletion

### Changes
- Adjusted dialogs background colour to be more consistent with app theme

### Fixes
- Fixed visual glitch where page sometime empty on launch
- Fixed extension interceptors receiving compressed responses (T)

### Other
- Newly added strings from v1.7.5 is now translatable

## [1.7.5]

### Additions
- Ported custom extension repo from upstream

### Changes
- Removed built-in extension repo
- Removed links related to Tachiyomi
- Ported upstream's trust extension logic
- Rebrand to Yōkai

### Other
- Start migrating to Compose

## [1.7.4]

### Changes
- Rename project to Yōkai (Z)
- Unread count now respect scanlator filter (J2K)

### Fixes
- Fixed visual glitch on certain page (J2K)

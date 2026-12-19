<div align="center">

<a href="https://github.com/clevim/Karasu">
    <img src="./.github/readme-images/app-icon.webp" alt="Karasu logo" height="200px" width="200px" />
</a>

# Karasu

</div>

> [!IMPORTANT]
> **Disclaimer**
>
> The developer(s) of this application does not have any affiliation with the content providers available, and this application hosts zero content.

<div align="center">

A free and open source manga reader

[![Discord: Mihon](https://img.shields.io/discord/1195734228319617024.svg?label=&labelColor=6A7EC2&color=7389D8&logo=discord&logoColor=FFFFFF)](https://discord.gg/mihon)

[![CI](https://github.com/clevim/Karasu/actions/workflows/build_push.yml/badge.svg?labelColor=27303D)](https://github.com/clevim/Karasu/actions/workflows/build_push.yml)
[![License: Apache-2.0](https://img.shields.io/github/license/clevim/Karasu?labelColor=27303D&color=0877d2)](/LICENSE)

<img src="./.github/readme-images/screens.gif" alt="Karasu screenshots" />

## Download

[![Karasu Stable](https://img.shields.io/github/v/release/clevim/Karasu?maxAge=3600&label=Stable&labelColor=06599d&color=043b69&filter=v*)](https://github.com/clevim/Karasu/releases)
[![Karasu Nightly](https://img.shields.io/github/v/release/clevim/Karasu-nightly?maxAge=3600&label=Nightly&labelColor=2c2c47&color=1c1c39&filter=r*)](https://github.com/clevim/Karasu-nightly/releases)

*Requires Android 6.0 or higher.*

## About Fork

This fork was created for personal usage, the name Karasu is chosen in theme of my "paranormal" fork collection, all of them are made for personal purposes, to explore the language used to made them, explore new tech, or simply want to add my own twists that may not accepted by upstream as a PR.

Updates are sporadic, sometime fast, sometime slow.

As of the time of writing, this fork is currently focusing on migrating to a much more modern infrastructure, some features may be added, but most changes are happening behind the scene.

## Features

<div align="left">

<details open="">
    <summary><h3>From Karasu</h3></summary>

* **Release calendar.** Karasu learns each series' rhythm from the chapter list its source already
  returned, and shows what your library is expected to release — on its own screen and on a home
  screen widget. A series that misses its window says so instead of quietly disappearing, and one
  with too few chapters to guess from admits it has no estimate.
* **Updates that ask about the right entries.** Background updating checks what is actually due
  rather than walking the whole library on a timer, so a weekly series is asked once a week instead
  of six times for the same answer. A separate, cheap pass catches the handful whose window is open
  right now. Manual updates always ask, so an estimate can never be why you cannot see a chapter.
* **Missing chapter detection.** Gaps in the numbering are surfaced as ranges, so you can tell a
  source that is incomplete from a series that skipped a number.
* **[Yatagarasu](docs/koreader-sync.md) — KOReader sync.** Push chapters as CBZ to a self-hosted
  shelf server and read back what you finished on the e-reader. Mark what gets sent from the manga
  page.
* **Merged sources.** Read one entry across several sources at once. When a merge is not working,
  the UI names the reason — extension missing, entry gone, or chapter numbers that do not line up
  with the other source, which usually means the wrong entry was matched.
* **Category rules.** An IF / AND / THEN editor that moves entries out of a category on their own.
  Rules can be exported and imported.
* **FlareSolverr support.** Optional fallback for Cloudflare challenges the WebView cannot solve.
* **Its own tracker credentials.** MyAnimeList and AniList authenticate against OAuth apps
  registered to Karasu on a `karasu://` callback, so the login cannot be captured by another
  Tachiyomi fork installed on the same device. Shikimori and Bangumi were dropped rather than kept
  on upstream's credentials.
* **Protobuf extension index**, with a fallback to the older JSON one.
* Disk-cached covers.
* NSFW/SFW library filter (taken from [TachiyomiSY](https://github.com/jobobby04/TachiyomiSY)).
* Fix backup incompatibility with upstream.
* New theme.
* Local Source chapters now reads ComicInfo.xml for chapter title, number, and scanlator.

</details>

<details open="">
    <summary><h3>From upstream (Tachiyomi/Mihon)</h3></summary>

* Local reading of downloaded content.
* A configurable reader with multiple viewers, reading directions and other settings.
* Tracker support:
  [MyAnimeList](https://myanimelist.net/),
  [AniList](https://anilist.co/),
  [Kitsu](https://kitsu.app/explore/anime),
  and [Manga Updates](https://www.mangaupdates.com/) support.
* Categories to organize your library.
* Light and dark themes.
* Schedule updating your library for new chapters.
* Create backups locally to read offline or to your desired cloud service.

</details>

<details>
    <summary><h3>From J2K</h3></summary>

* UI redesign.
* New Manga details screens, themed by their manga covers.
* Combine 2 pages while reading into a single one for a better tablet experience.
* An expanded toolbar for easier one handed use (with the option to reduce the size back down).
* Floating searchbar to easily start a search in your library or while browsing.
* Library redesigned as a single list view: See categories listed in a vertical view, that can be collasped or expanded with a tap.
* Staggered Library grid.
* Drag & Drop Sorting in Library.
* Dynamic Categories: Group your library automatically by the tags, tracking status, source, and more.
* New Recents page: Providing quick access to newly added manga, new chapters, and to continue where you left on in a series.
* Stats Page.
* New Themes.
* Dynamic Shortcuts: open the latest chapter of what you were last reading right from your homescreen.
* [New material snackbar](.github/readme-images/material%20snackbar.png): Removing manga now auto deletes chapters and has an undo button in case you change your mind.
* Batch Auto-Source Migration (taken from [TachiyomiEH](https://github.com/NerdNumber9/TachiyomiEH)).
* [Share sheets upgrade for Android 10](.github/readme-images/share%20menu.png)
* View all chapters right in the reader.
* A lot more Material Design You additions.
* Android 12 features such as automatic extension and app updates.

</details>

</div>

## Contributing

Pull requests are welcome. For major changes, please open an issue first to discuss what you would like to change.

<div align="left">

<details><summary>Issues</summary>

**Before reporting a new issue, take a look at the [FAQ](https://mihon.app/docs/faq/general), the [changelog](https://github.com/clevim/Karasu/releases) and the already opened [issues](https://github.com/clevim/Karasu/issues).**

</details>

<details><summary>Bugs</summary>

* Include version (**Settings → About → Version**).
  * If not latest, try updating, it may have already been solved.
  * Dev version is equal to the number of commits as seen in the main page.
* Include steps to reproduce (if not obvious from description).
* Include screenshot (if needed).
* If it could be device-dependent, try reproducing on another device (if possible).
* For large logs use [Pastebin](https://pastebin.com/) (or similar).
* Don't group unrelated requests into one issue.
- **DO**: [Example #1](https://git.mihon.tech/tachiyomi/tachiyomi/issues/24), [Example #2](https://git.mihon.tech/tachiyomi/tachiyomi/issues/71).
- **DON'T**: [Example #1](https://git.mihon.tech/tachiyomi/tachiyomi/issues/75).

</details>

<details><summary>Feature Requests</summary>

* Write a detailed issue, explaning what it should do or how.
  * Avoid writing just "like X app does"
* Include screenshot (if needed).

</details>

</div>

### Credits

Thank you to all the people who have contributed!

<a href="https://github.com/clevim/Karasu/graphs/contributors">
    <img src="https://contrib.rocks/image?repo=clevim/Karasu" alt="Karasu app contributors" title="Karasu app contributors" width="600"/>
</a>

The screenshots at the top of this page show artwork from [Pepper&Carrot](https://www.peppercarrot.com) by David Revoy, licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), and from *Hokusai Manga* by Katsushika Hokusai (public domain, digitized by the National Diet Library of Japan).

### Disclaimer

The developer(s) of this application does not have any affiliation with the content providers available, and this application hosts zero content.

### License

<pre>
Copyright © 2015 Javier Tomás
Copyright © 2024 null2264
Copyright © 2026 clevim

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
</pre>

#### Bundled third-party code

`core/injekt` is a vendored copy of [injekt-koin](https://github.com/null2264/injekt-koin) by
null2264, itself derived from [Injekt](https://github.com/kohesive/injekt) by Jayson Minard and
Collokia. It is MIT licensed and distributed under its own terms — see
[core/injekt/LICENSE](core/injekt/LICENSE).

`core/flexible-adapter` is a vendored copy of [arkon/FlexibleAdapter](https://github.com/arkon/FlexibleAdapter)
(commit `c8013533`, modules `flexible-adapter` and `flexible-adapter-ui` merged) by Davide Steduto.
It is Apache-2.0 licensed — see [core/flexible-adapter/LICENSE](core/flexible-adapter/LICENSE).

Everything else third-party is a regular dependency and is credited in the app under
*More → About → Open source licenses*.
</div>

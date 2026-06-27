# Bootstrap Prompt — paste into a fresh Claude Code session

Copy everything in the fenced block below as your **first message** to a new Claude Code session (opened in the directory where you want to rebuild SimpMusic). It points the session at this documentation set and the exact way to work.

> The docs in `docs/reconstruction/` are self-contained. The fresh session does NOT need this repo’s source — only this folder. If you’re rebuilding into a *new* empty repo, copy `docs/reconstruction/` there first.

---

```
You are rebuilding SimpMusic — a FOSS YouTube Music client for Android + Desktop (Compose Multiplatform, Kotlin, Clean Architecture + MVVM, Koin DI). A complete reconstruction specification already exists in `docs/reconstruction/`. Use it as your single source of truth.

START HERE — read these two first, in full, before writing any code:
1. docs/reconstruction/README.md            (overview, module map, tech stack, table of contents)
2. docs/reconstruction/RECONSTRUCTION-ROADMAP.md  (the phased, dependency-ordered build plan with milestones + acceptance criteria)

Then work milestone by milestone, in order (Milestone 0 → 13). For each milestone:
- Open the numbered docs it references (00-overview … 22-wear-app). Each doc has a "Reconstruction checklist" at the end — follow it — and "Cross-references" to related docs.
- Implement the modules for that milestone only, respecting the strict dependency rule:
      common → service/* → data → domain → composeApp → apps
  (higher layers depend on lower, never the reverse; composeApp reaches data only through domain interfaces).
- Stop at the milestone's acceptance criterion and confirm it before moving on.

HARD RULES:
- Build BOTTOM-UP. Do not start with UI. Domain contracts (Milestone 2) and at least one service + the data layer must exist before any ViewModel/screen.
- Keep the media-engine seam clean: nothing in commonMain may import ExoPlayer or VLCJ. Playback goes through the domain `MediaPlayerInterface`/`MediaPlayerHandler`, and the engine is plugged in via `expect/actual loadMediaService()` (Media3 on Android, VLCJ on Desktop). See docs 12, 13, 18.
- DI is Koin, NOT Hilt. The whole graph is brought up by `loadAllModules()` + `viewModelModule` in `startKoin`. See doc 18.
- Use EXACT library versions from `gradle/libs.versions.toml` as documented in doc 04. Don't upgrade/guess versions.
- VERIFY WITH IDE DIAGNOSTICS, NOT FULL BUILDS: use JetBrains MCP `get_file_problems` / `getDiagnostics` while coding. Only run Gradle at the explicit "build/run the app" acceptance steps (Milestones 6, 7, 10) or when I ask.

ORIENTATION (so you know the shape before reading):
- 21 Gradle modules. Apps: :androidApp, :wearApp, :composeApp (shared KMP UI), :desktopApp. Core: :common, :domain, :data. Services: :ktorExt, :kotlinYtmusicScraper, :spotify, :aiService, :lyricsService, :kizzy. Media: :media3/:media3-ui (Android/ExoPlayer), :media-jvm/:media-jvm-ui (Desktop/VLCJ). Crash: :crashlytics (Sentry/Full) + :crashlytics-empty (FOSS).
- Data comes from the YouTube Music hidden InnerTube API (doc 07), plus Spotify (08), LRCLIB/SimpMusic Lyrics (09), OpenAI/Gemini (10), Discord gateway (11), SponsorBlock + Return YouTube Dislike.
- Targets: Android, JVM/Desktop (Win/macOS/Linux x64), iOS at the shared layer, Wear OS companion.

The single best definition of "done" is the "Definition of Done" checklist at the bottom of RECONSTRUCTION-ROADMAP.md (it maps to docs/reconstruction/01-features.md).

Begin now: read README.md and RECONSTRUCTION-ROADMAP.md, then give me a short plan for Milestone 0 (project skeleton + build wiring) and start on it. Pause at each milestone's acceptance criterion for my confirmation.
```

---

## Tips for driving the rebuild
- **Go one milestone per working session** if context is tight — each milestone is self-contained and the docs are re-readable, so a fresh session can resume at any milestone by reading the roadmap + that milestone’s docs.
- **The two biggest efforts** are the YouTube Music scraper (Milestone 4, doc 07) and the now-playing UI (Milestone 7, doc 14). Budget accordingly.
- **The riskiest seams** are: the InnerTube stream extraction (doc 07), the WebView cookie capture for login (doc 19), and the media-engine `loadMediaService()` swap (doc 18). Get these right early.
- If a doc’s cross-reference number looks off (docs 00–09 were written in an earlier pass), trust the filenames in `README.md`’s table of contents.
- Keep `gradle/libs.versions.toml` open beside doc 04 — it is the authoritative version list.

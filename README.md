# OrbitLog — Offline-First Stargazing Observatory, Sky Dome & Space Weather Tracker

**Zero telemetry · Zero ads · Offline-First (Opt-In CelesTrak & NOAA SWPC) · 410 Bright Stars + 110 Messier Marathon + 36 Constellations · Starlight Indigo `#818CF8` OLED Pure Black + Astronomer Night-Vision Red `#FF1744` · Pure-Kotlin Meeus Ephemeris & 57°N Baltic White Nights Solver · NORAD TLE Pass Predictor · Baltic Aurora Oval & Kp Simulator · NPF / 500-Rule & Calibrated Relative SQM Lab · LogHub Auto-Updater**

[English](#english) · [Latviešu](#latviešu) · [Research & Architecture](docs/RESEARCH_AND_DESIGN.md) · [Privacy Policy](PRIVACY.md)

> Native Android application (**10th app in the Log Suite**) built with **Kotlin 2.0**, **Jetpack Compose (Material 3 + OLED Pure Black `#000000` + Starlight Indigo `#818CF8` + Astronomer Night-Vision Red `#FF1744`)**, **Room SQLite 2.7.1 (WAL mode + schema export)**, **Jetpack Glance (`1.1.1`)**, **DataStore (`1.1.1`)**, and **WorkManager (`2.10.0`)**. Targeting **Android 16 (`compileSdk / targetSdk 36`)** down to **Android 8.0 (API 26)**, with runtime **English (`en`) + Latvian (`lv`)** localization.

---

## English

### Why OrbitLog?
Most astronomy and satellite apps require cloud accounts, bombard field observers with bright white screens that ruin dark adaptation, break without cellular coverage at dark-sky sites, or hide basic ephemeris tools behind subscriptions. **OrbitLog v1.0.0** is an **offline-first, privacy-respecting astronomical observatory** engineered specifically for real night-sky sessions — including high-latitude Northern European & 57°N Baltic conditions (Riga `56.9496°N, 24.1052°E` default).

### Core Scientific & Astronomy Capabilities

#### 1. Bundled Offline Astronomy Catalogs (`app/src/main/assets/`)
- **410 Bright Naked-Eye Stars (`bright_stars.tsv`)** — accurate J2000 `(RA, Dec)`, visual magnitude (`Vmag`), B-V color index, constellation code, and bilingual EN/LV star names.
- **Complete 110 Messier Objects (`M1`–`M110`) + 10 Premier NGC/Caldwell Targets (`messier_dso.tsv`)** — 120 deep-sky objects with type classification, J2000 coordinates, visual magnitude, angular size (`arcmin`), and bilingual names.
- **36 Northern & Southern Constellation Stick Figures (`constellation_lines.tsv`)** — 254 star-to-star segments for crisp zenith dome rendering.
- **7 Bundled NORAD TLEs (`default_tles.txt`)** — ISS (ZARYA), Tiangong CSS (TIANHE), Hubble Space Telescope (HST), NOAA-20, Sentinel-2A, Starlink-1008, and Envisat with verified modulo-10 checksums and epoch staleness tracking.

#### 2. Pure-Kotlin Meeus Ephemeris & 60fps Interactive OLED Sky Dome
- **Julian Date (`JD`), GMST/LST, and Equatorial → Horizontal (`Alt/Az`)** transform with Bennett atmospheric refraction near the horizon.
- **Sun & Twilight Windows** — Civil (`-6°`), Nautical (`-12°`), and Astronomical (`-18°`) twilight boundaries + True Dark Sky Duration, gracefully handling **57°N Baltic White Nights** (when the June Sun never descends below `-18°`), Arctic Midnight Sun, and Polar Night.
- **Moon & 7 Major Planets** — lunar illumination `%`, lunar age, waxing/waning phase, sky-interference rating, and JPL J2000 Keplerian positions + elongation + visibility badges for Mercury through Neptune.
- **60fps Interactive Stereographic Sky Dome** — B-V temperature-colored stars, constellation lines, ecliptic arc, Sun/Moon/Planets, Messier targets, touch rotation/zoom, **±24h Time-Scrub Slider**, optional live **Device Compass (`TYPE_ROTATION_VECTOR`)**, and 1-tap **Astronomer Night-Vision Red Mode (`#FF1744` monochrome on `#000000`)**.

#### 3. NORAD TLE Validator & 72-Hour Satellite Pass Predictor
- Strict **Line 1 & Line 2 modulo-10 checksum verification**, epoch extraction, and honest **TLE Staleness Decay Badge** (`Fresh <7d`, `Aging 7–14d`, `Stale >14d — refresh recommended`).
- Pure-Kotlin **J2 secular orbital propagator** (nodal precession, perigee advance, iterative Kepler solver, TEME→ECEF→SEZ topocentric Alt/Az/Slant-Range, and cylindrical Earth-shadow sunlight test).
- Predicts next 72h passes with AOS/Max El/LOS times, compass bearings, polar mini-tracks, and **Visibly Sunlit Pass** badges.
- Supports **Opt-In CelesTrak GP Refresh** (OFF by default) AND **Manual TLE Paste/Import** 100% offline.

#### 4. 57°N Baltic Aurora Oval & Space Weather Radar
- Computes tilted-dipole geomagnetic latitude (`IGRF-13`) and models equatorward auroral oval expansion across **Kp `0.0–9.0`** (calibrated so Riga `56.95°N` clearly maps `Kp ≥ 5` Horizon Glow, `Kp ≥ 6` Active Arcs, and `Kp ≥ 7` Overhead Corona).
- Interactive **Offline Kp Storm Simulator Slider (`0–9`)**, polar geomagnetic oval canvas, darkness-gating indicator, and **Opt-In NOAA SWPC Kp Fetch**.

#### 5. Astrophotography Planner & Calibrated Relative Camera2 SQM/Bortle Lab
- **Refined NPF Rule (pinpoint `k=1` & relaxed `k=2`) + Crop-Adjusted 500-Rule** max trail-free exposure calculator with celestial-pole safety clamping.
- **Sensor/Lens FOV Framing Simulator** comparing angular sizes of Messier/NGC targets against your camera sensor's `deg × deg` field of view and pixel scale (`"/px`).
- **Calibrated Relative Sky Quality (Bortle 1–9 / Relative SQM `mag/arcsec²`) Lab** — honestly framed as a *Calibrated Relative Estimator* with user zero-point calibration offset, manual Bortle reference selector, and optional Camera2 Y-plane luminance sampler.

#### 6. Room Observation Logbook, Messier Marathon (`X/110`), Card PNG, Widget & Demo Mode
- **Room 2.7.1 SQLite** (`exportSchema = true`, WAL mode) storing observations (target, coordinates, Bortle, seeing 1–5, transparency 1–5, optics, notes), cached TLEs, and space weather snapshots.
- **Messier Marathon (`X / 110`)** tracker with real-time altitude/azimuth, type filters, and "Above Horizon" filter.
- **JSON / RFC-4180 Formula-Safe CSV / Markdown** logbook export, **`1080×1350` OLED Observatory Brief Card PNG**, **`OrbitLogGlanceWidget`** home-screen widget, **1-Tap Riga Astronomy Demo Mode** (10 clear-night observations + Kp `6.3` Baltic Aurora Storm), and **LogHub** suite updater integration.

### Building & Testing
```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

---

## Latviešu

**OrbitLog** ir 10. lietotne **Log Suite** ekosistēmā — bezsaistes pirmās prioritātes astronomijas observatorija, debesu kupols un satelītu/polārblāzmas plānotājs ar **Starlight Indigo `#818CF8`** OLED melno un **Astronomu Sarkanās Nakts Redzes (`#FF1744`)** tēmu:

- **Iebūvēti bezsaistes katalogi (EN + LV)** — **410 spožākās zvaigznes**, pilns **110 Mesjē objektu (`M1`–`M110`)** + 10 NGC/Caldwell katalogs, **36 zvaigznāju** līnijas un 7 pārbaudīti NORAD TLE (SKS, Tiangong, Habla teleskops, NOAA-20, Sentinel-2A u.c.).
- **Interaktīvs 60fps OLED Debesu Kupols un Meeus efemerīdas** — stereogrāfiska zenīta projekcija ar B-V zvaigžņu krāsām, `±24h` laika slīdni, kompasu, Saules/Mēness/7 planētu pozīcijām un precīzu **57°Z Baltijas Balto nakšu** aprēķinu (kad Saule jūnijā nenolaižas zem `-18°`).
- **Satelītu pārlidojumu prognozētājs (72h)** — stingra NORAD TLE mod-10 kontrolsummu pārbaude, TLE novecošanas brīdinājumi (`<7d`, `7–14d`, `>14d`), J2 orbitālā propagācija, Zemes ēnas tests un **Redzams saulē** pārlidojumu izcelšana.
- **57°Z Baltijas Polārblāzmas ovāls un Kp vētras simulators** — ģeomagnētiskais platums (Rīgai ~`54.8°Z`), Kp `0–9` bezsaistes simulators (`Kp ≥ 5` horizonts, `Kp ≥ 6` loki, `Kp ≥ 7` korona) un izvēles NOAA SWPC datu ielāde.
- **Astrofotogrāfijas NPF / 500-likuma plānotājs un kalibrēta relatīvā Camera2 SQM/Bortle laboratorija** — maksimālā bez-svītru ekspozīcija, kadra (FOV) salīdzinājums pret Mesjē objektiem un godīgi apzīmēts relatīvais Bortle 1–9 / SQM novērtētājs.
- **Novērojumu žurnāls (Room SQLite), Mesjē maratons (`X/110`), `1080×1350` karte, Glance logrīks un 1 klikšķa Rīgas Demo režīms** — JSON/CSV/Markdown eksports un atjauninājumi caur **LogHub**.

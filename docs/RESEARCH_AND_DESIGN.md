# OrbitLog v1.0.0 — Scientific Research & System Architecture

## 1. Design Philosophy & Dark Adaptation
Astronomical fieldwork imposes strict human-factors constraints:
1. **Scotopic Dark Adaptation Preservation:** Standard white or blue-heavy UIs bleach rhodopsin in retinal rod cells, destroying up to 30 minutes of dark adaptation in a single glance. OrbitLog ships with OLED Pure Black (`#000000`) + Starlight Indigo (`#818CF8`) as its default theme AND a 1-tap **Astronomer Night-Vision Red Mode (`#FF1744` monochrome on `#000000`)** that propagates into Material 3 surfaces, Compose `SkyDomeCanvas`, `AuroraOvalCanvas`, `PassPolarMiniCanvas`, `OrbitLogGlanceWidget`, and `OrbitCardRenderer` via `LocalNightVisionRed`.
2. **Offline-First Honesty:** Dark-sky observing sites frequently lack cellular service. OrbitLog bundles verified CC0 astronomy catalogs and performs all ephemeris, orbital propagation, aurora dipole geometry, and exposure math natively in pure Kotlin on-device. Optional CelesTrak / NOAA SWPC refreshes are strictly opt-in (OFF by default) and enforce an explicit HTTPS host allowlist.

## 2. Astronomical Ephemeris Engine (`AstronomyEphemerisEngine.kt`)

### 2.1 Sidereal Time & Coordinate Transforms
- **Julian Date:** `JD = 2440587.5 + epochMillis / 86_400_000.0` (exact `2451545.0` at J2000.0 `2000-01-01T12:00:00Z`).
- **GMST (Meeus Eq. 12.4):** `GMST = 280.46061837 + 360.98564736629 * (JD - 2451545.0) + 0.000387933 * T^2 - T^3 / 38710000.0` (mod `360°`).
- **Local Sidereal Time:** `LST = (GMST + lonDeg) mod 360°`.
- **Singularity-Free Equatorial `(RA, Dec)` → Horizontal `(Alt, Az)`:**
  - `H = LST - RA`
  - `sin(Alt) = sin(φ) sin(δ) + cos(φ) cos(δ) cos(H)`
  - `Az = atan2(-cos(δ) sin(H), sin(δ) cos(φ) - cos(δ) sin(φ) cos(H))` (mod `360°`), avoiding any division by `cos(Alt)` near zenith.
- **Atmospheric Refraction:** Bennett's formula `R_arcmin = 1.02 / tan(h + 10.3 / (h + 5.11))` smoothly tapered below `-0.5°`.

### 2.2 High-Latitude Twilight & 57°N Baltic White Nights
At Riga (`56.9496°N`), solar declination near the June solstice (`δ ≈ +23.44°`) limits minimum solar altitude at local solar midnight to `φ + δ - 90° ≈ -9.6°`. Thus the Sun never drops below the `-18°` Astronomical Twilight threshold.
- OrbitLog centers a 24-hour scan on the nearest local solar midnight (`5`-minute coarse scan + 6-iteration bisection refinement to ~10 s precision) to detect `-0.833°` (sunset/sunrise), `-6°` (civil), `-12°` (nautical), and `-18°` (astronomical) crossings.
- Explicitly classifies **White Nights** (`-18° < minSunAlt < -0.833°`), **Midnight Sun** (`minSunAlt >= -0.833°`), and **Polar Night** (`maxSunAlt < -0.833°`) without crashing or producing invalid negative durations.

### 2.3 Moon & Major Planets
- **Moon:** Truncated Meeus Chapter 47 periodic perturbation series for ecliptic longitude/latitude, phase illumination fraction `k = (1 - cos(ψ)) / 2`, synodic lunar age (`0..29.53 d`), 8-stage waxing/waning phase classification, and practical sky-interference tier.
- **Major Planets (Mercury–Neptune):** JPL Standish J2000 Keplerian elements + secular century rates, Newton-Raphson Kepler solver (`|ΔE| < 1e-9`), heliocentric → geocentric ecliptic → equatorial → horizontal projection, solar elongation, and visual magnitude estimation.

## 3. NORAD TLE Validator & Orbital Propagator (`SatellitePassEngine.kt`)
- **Strict Validation:** Every Line 1 & Line 2 is verified for length (`69` chars), line prefix (`1 ` / `2 `), matching 5-digit NORAD ID, physical orbital bounds, and official NORAD modulo-10 checksum (`digits + count('-') mod 10`).
- **Honest TLE Staleness Decay:** LEO atmospheric drag causes TLE prediction drift over 10–14 days. OrbitLog explicitly computes `ageDays = |now - epoch| / 86_400_000` and displays `Fresh (<7d)`, `Aging (7–14d)`, or `Stale (>14d — refresh recommended)`.
- **J2 Secular Propagation & Visibility:** Models Earth oblateness (`J2 = 1.08262668e-3`) secular nodal precession (`Ω̇`) and apsidal perigee advance (`ω̇`), mean motion drag drift, Keplerian anomaly, TEME/ECI → ECEF rotation by GMST, WGS-84 observer topocentric SEZ frame (`Alt`, `Az`, `Slant Range`), and cylindrical Earth-shadow sunlight testing (`isVisiblySunlit = isSunlit && sunAlt < -6°`).

## 4. 57°N Baltic Geomagnetic Aurora Oval (`AuroraEngine.kt`)
- Uses the IGRF-13 tilted dipole geomagnetic North Pole (`80.65°N, -72.68°E`) to convert geographic `(lat, lon)` to geomagnetic latitude (`mlat ≈ 54.75°N` for Riga).
- Equatorward auroral oval boundary: `mlat_oval = 68.2° - 1.95° * Kp` (clamped `[46°, 68.5°]`).
- Visibility tiers:
  - `delta = mlat_oval - |mlat| <= 0°` → **Overhead Corona** (`Kp ≥ 7.0` in Riga)
  - `0° < delta <= 2.0°` → **Active Arcs** (`Kp ≥ 6.0` in Riga)
  - `2.0° < delta <= 4.5°` → **Horizon Glow** (`Kp ≥ 5.0` in Riga)
  - `delta > 4.5°` → **Quiet**

## 5. Astrophotography & Calibrated Relative SQM/Bortle Lab (`AstroPhotoEngine.kt`)
- **Refined NPF Rule:** `t = k * (16.856 * N + 0.0997 * f + 13.713 * p) / (f * cos(δ))` with `|δ|` clamped to `80°` to prevent polar singularities, paired with the crop-factor-adjusted **500-Rule** (`500 / (f * crop)`).
- **FOV Framing Simulator:** Computes rectilinear `fovWidthDeg × fovHeightDeg` and plate scale (`206.2648 * p / f` arcsec/px), comparing directly against Messier/NGC object angular diameters (`arcmin`).
- **Calibrated Relative SQM / Bortle 1–9:** Smartphone cameras lack NIST-traceable absolute photometric calibration. OrbitLog explicitly discloses its estimator as a **Calibrated Relative Sky Quality Estimator**, offering a user zero-point calibration offset (`±3.0 mag/arcsec²`), manual Bortle 1–9 reference selector with NELM ranges, and an optional Camera2 Y-plane zenith ROI luminance sampler.

## 6. Persistence, Architecture & LogHub Integration
- **Room 2.7.1 SQLite (`orbitlog.db`, WAL mode, `exportSchema = true`)**:
  - `observations`: Astronomical logbook sessions (`targetId`, `timestampMs`, observer coords, Bortle, seeing 1–5, transparency 1–5, optics, notes, `isDemo`).
  - `cached_tles`: Bundled, manually pasted, or opt-in CelesTrak NORAD TLE elements.
  - `space_weather_snapshots`: Cached NOAA SWPC, simulated, or demo Kp snapshots.
- **DataStore 1.1.1**: Theme mode, observer location, opt-in network flag (default `false`), SQM offset, astrophotography defaults, and demo flag.
- **Jetpack Glance 1.1.1 + WorkManager 2.10.0**: 100% offline 30-minute widget refresh showing Dark Sky Window, Moon %, Kp Aurora tier, and next visible ISS pass.
- **LogHub Integration**: `<queries>` for `com.loghub.suite` (+ `.debug`) and `ACTION_CHECK_UPDATES`, plus CI-published signed Release APK, Debug APK, and `update.json`.

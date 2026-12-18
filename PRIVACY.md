# OrbitLog — Privacy Policy

**Last updated:** December 2026

OrbitLog is an **offline-first**, zero-telemetry Android astronomy observatory and observation logbook.

## 1. Zero Cloud Accounts, Zero Telemetry, Zero Ads
- OrbitLog does **not** require an account, email, sign-in, or cloud sync.
- OrbitLog contains **zero ads**, **zero analytics SDKs**, **zero crash-reporting trackers**, and **zero third-party telemetry**.
- All observation logs, Messier Marathon progress, custom TLEs, calibration offsets, and space weather snapshots stay strictly on your device in a private SQLite database (`orbitlog.db`) and DataStore preferences (`android:allowBackup="false"`).

## 2. Offline-First Operation & Strictly Opt-In Network
- Out of the box, OrbitLog operates **100% offline** using bundled star, Messier/NGC, constellation, and default TLE catalogs, plus manual coordinates (default Riga `56.9496°N, 24.1052°E`).
- **`INTERNET` and `ACCESS_NETWORK_STATE` are strictly gated behind an explicit user opt-in toggle that is OFF by default.**
- Even when enabled by the user, OrbitLog **never** connects in the background and connects **only** on manual tap to two hard-coded, HTTPS-only public astronomy endpoints:
  1. `https://celestrak.org/NORAD/elements/gp.php` — public NORAD satellite TLE orbital elements.
  2. `https://services.swpc.noaa.gov/products/noaa-planetary-k-index.json` — public NOAA SWPC planetary Kp space weather index.
- No personal data, coordinates, device identifiers, or observation logs are ever sent to these endpoints.

## 3. Optional Hardware Permissions
- **Location (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`):** Optional and only requested if you tap **Use GPS Now** in Settings. Used solely on-device to compute local sky coordinates, twilight windows, satellite passes, and geomagnetic latitude.
- **Camera (`CAMERA`):** Optional and only requested if you launch the **Camera2 Relative SQM Luminance Sampler** in the AstroPhoto Lab. Frames are processed purely in-memory to compute an average luminance value and are immediately discarded — no photos or video are ever stored or transmitted.
- **Motion / Orientation Sensors:** Used locally for live Sky Dome compass alignment when toggled on.

## 4. Data Export & Deletion
- You can export your observation logbook at any time in JSON, CSV, or Markdown, or render a `1080×1350` OLED Observatory Card PNG via Android's standard share sheet.
- Deleting entries or uninstalling OrbitLog permanently deletes all local app data.

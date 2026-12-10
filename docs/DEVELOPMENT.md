# Development (Android)

Requirements: JDK 17+, Android SDK 36.

Distribution: single F-Droid / Codeberg build. The former **`play` flavor is disabled**. See [`DISTRIBUTION.md`](DISTRIBUTION.md).

Contributor tiers and the day-to-day command table: [`CONTRIBUTING.md`](../CONTRIBUTING.md).

## WSL / Nix (devenv)

If you use home-manager with devenv and direnv (as on WSL2 Arch + Nix), the repo provides a project environment with JDK 17 and Android SDK 36:

```bash
cd Chompass
direnv allow          # first time only
devenv update         # first time only; downloads SDK (~1-2 GB without emulator)
devenv shell          # or rely on direnv auto-load after allow
# optional (also done on devenv enterShell): ./scripts/install_git_hooks.sh
```

`devenv shell` / direnv sets `core.hooksPath` to `scripts/git-hooks` (see `scripts/install_git_hooks.sh`). Packages include `uv` for parity/asset Python scripts.

Build (inside the devenv shell):

```bash
build-debug
install-debug    # assembleDebug + Windows adb install + common seed launch
build-release
```

Debug APK package: `app.chompass.debug` (`assembleDebug`).

Or from outside the shell (prefer **tasks** as the documented entry points):

```bash
devenv tasks run build:debug
devenv tasks run build:release
devenv tasks run ci:verify      # Android unit tests + parity
devenv shell -- build-debug
```

In shells where direnv does not load, run builds explicitly:

```bash
devenv shell bash -lc 'cd android && ./gradlew :app:assembleDebug'
```

For debug-scoped unit tests while iterating:

```bash
devenv shell bash -lc 'cd android && ./gradlew :app:testDebugUnitTest'
```

Reserve `debug2` (`assembleDebug2`) for side-by-side installs only.

If `platforms;android-36.1` is missing from nixpkgs, add the android-nixpkgs input:

```bash
devenv inputs add android-nixpkgs github:tadfisher/android-nixpkgs --follows nixpkgs
devenv update
```

## Generic Gradle build

```bash
cd android
./gradlew :app:assembleDebug
```

Install the debug APK (side-by-side package `app.chompass.debug`) and launch with the full power-user seed (year of food, 2y metrics, water, recipes, favorites, chat):

```bash
./scripts/install_debug.sh            # build + install + full-seed launch (WSL → Windows adb)
install-debug                         # same, inside devenv shell
./scripts/install_debug.sh --no-build # skip Gradle; install existing APK
./scripts/install_debug.sh --no-seed  # build + install + plain launch
./scripts/install_debug.sh --reseed   # skip build/install; force-stop + seed again
./scripts/install_debug.sh --slim     # old trio (year food + 30d metrics + keto)
./scripts/install_debug.sh --keto     # full seed in keto diet mode
./scripts/install_debug.sh --busy-home # full seed with extra Home cards
./scripts/install_debug.sh --wifi      # adb over Wi-Fi first (scripts/adb_wifi.sh); WSL adb owns the device
```

**Native Linux / macOS:** use host `adb` on the default port. The `ANDROID_ADB_SERVER_PORT=5038` setting and Windows `adb.exe` paths in this repo are only for the maintainer’s WSL2 + Windows USB split: ignore them if your device is visible to local `adb devices`.

First launch walks through onboarding. A free Gemini key is available at https://aistudio.google.com/apikey - configure any supported provider under **Settings -> AI Access**.

## Device testing from WSL (adb over Wi-Fi + Maestro)

Phone work can run natively in WSL — no Windows adb hop — once the device is connected to the WSL adb server (port 5038):

```bash
./scripts/adb_wifi.sh --tcpip          # preferred: cable plugged in once; switches adbd to TCP 5555
./scripts/adb_wifi.sh status           # WSL + Windows adb view, saved target, mDNS hints
./scripts/adb_wifi.sh pair IP:PORT CODE # alternative: Android 11+ wireless debugging pairing
./scripts/adb_wifi.sh connect IP:PORT  # then connect (port changes on every wireless-debugging toggle)
./scripts/adb_wifi.sh forget
```

`--tcpip` reads the phone's Wi-Fi IP over USB and saves it (`~/.config/chompass/adb-wifi`); the connection survives unplugging **until the phone reboots** — rerun with the cable in after a reboot. Everything downstream then works with plain `adb`: `install_debug.sh --wifi`, logcat, `screencap`, seed intent extras.

Automated device passes use [Maestro](https://maestro.dev) YAML flows (single binary, own JRE, auto-installed pinned to `~/.local/share/chompass/maestro` by `scripts/ensure_maestro.sh`):

```bash
devenv tasks run device:maestro           # build + install + seed_full + all flows
./scripts/device_pass_maestro.sh --no-build untracked   # reuse APK, one flow
./scripts/device_pass_maestro.sh --fresh  # pm clear first (fresh-state semantics)
./scripts/device_pass_maestro.sh --emulator            # same pass on the headless AVD, no phone
./scripts/device_pass_maestro.sh --serial emulator-5554 untracked   # pick one of several devices
```

- Flows live in `android/maestro/flows/*.yaml` (JUnit XML + failure screenshots land in `android/build/maestro/<ts>/`). Each flow maps to a device-pass item (`progress-range-chips`, `add-food-off-chip`, `untracked-day-mark`).
- Selectors are the German UI strings from `values-de/strings.xml` (maintainer device is de-DE). Debug builds expose Compose `testTag`s as resource-ids (`MainActivity` sets `testTagsAsResourceId` under `BuildConfig.DEBUG`), so id-based selectors are available for locale-proof flows.
- Caveats: Maestro sees only devices on the WSL adb server (not USB phones on the Windows adb). With no device the runner fails fast with the `adb_wifi.sh` and `--emulator` hints; with several online it requires `--serial`. Perf benchmarks keep running on the physical device per `docs/PERFORMANCE.md` (maintainer-local).

### Emulator device pass

`--emulator` runs the flows on a headless AVD through [`scripts/emulator.sh`](../scripts/emulator.sh) (Android 17 / API 37.1 x86_64 `google_apis` image, Pixel 9a panel geometry) and stops it again afterwards (`--keep-emulator` leaves it up):

- Needs x86_64 Linux with a usable `/dev/kvm` (WSL2 nested virtualization) and ~5 GB free RAM; the image forces a 4 GB guest.
- The emulator SDK is composed with nixpkgs `androidenv` at the `devenv.lock` nixpkgs pin, outside devenv, so the default shell stays emulator-free. First run: ~2.5 GB download, ~11 GB store, about half an hour; cached under `~/.local/share/chompass/emulator` afterwards. `scripts/emulator.sh ensure` pre-warms it.
- The pass installs the universal debug APK (the ABI splits are arm64-only), switches the app to German (per-app locale; the flow selectors are the `values-de` strings) and zeroes the animation scales. `start` boots from the quick-boot snapshot (~10 s; cold boot 30-70 s), `reset` wipes the AVD for fresh-install state.
- Not for the emulator: perf baselines, on-device LLM, BLE scale, published release screenshots.

### Release screenshots from the device

Published PNGs (README, chompass.app gallery, Codeberg attachments) are real
frames from the debug app on a phone — not JVM previews. The capture works with
WSL adb **or** the Windows `adb.exe` (auto-detected), so a USB phone is fine:

```bash
devenv tasks run device:screenshots        # capture release-screenshots/ + docs/screenshots/
devenv tasks run release:screenshots       # + refresh JVM preview references
./scripts/capture_device_screenshots.sh --no-build --no-seed --only home,progress
```

It builds/installs `app.chompass.debug`, seeds `seed_full`, pins the plum palette
+ dark/light (`screenshot_appearance`), forces the app locale to en-US for the
shot, drives tabs via `chompass://go/<dest>` and sheets via uiautomator text
selectors, crops the device status bar from every exported PNG, then restores
locale/animation scales. A full run also refreshes the F-Droid listing images
(`metadata/en-US/images/phoneScreenshots/`). See
[`RELEASE.md`](RELEASE.md) § Release screenshots.

## Project website (Codeberg Pages)

Hugo site sources live in [`website/`](../website/). Screenshots are mounted from [`screenshots/`](screenshots/) at build time. Live URL: [chompass.app](https://chompass.app/).

### Codeberg repo settings (manual)

In the Codeberg UI under **Settings**:

1. **Website** (or project description link): `https://chompass.app/`
2. **Description** (About; paste): `Free, open-source calorie tracker. No ads, no trackers. Android app and installable browser PWA (any modern browser; Chromium works best). Community fork of Fud AI with BYOK food logging, keto modes, and open exports.`
3. **Topics** (suggested): `pwa`, `web`, `android`, `calorie-tracker`, `privacy`, `foss`, `health-connect`, `keto`

Leave the site URL in the **Website** field only (do not repeat it in the description).

### Preview / build

```bash
site-serve   # http://localhost:1313/Chompass/
site-build   # writes website/public/
# or:
devenv tasks run site:serve
devenv tasks run site:build
```

Keep `website/hugo.toml` `params.version` in sync with `versionName` in `android/app/build.gradle.kts` (`devenv tasks run release:check-metadata` verifies this).

### One-time webhook (Codeberg UI)

1. Repo **Settings → Webhooks → Add webhook**
2. Type: **Forgejo**
3. Target URL: `https://chompass.app/`
4. Branch filter: `pages`
5. Save (do **not** use “Test delivery”; it fails by design)

### Deploy

Pushes use the SSH Host alias **`codeberg-fitguy`** (see `~/.ssh/config`) so Codeberg authenticates as **fitguy**, not KewLE (bare `codeberg.org` may pick the KewLE key first).

**On release:** [`publish_release.sh`](../scripts/publish_release.sh) redeploys Pages automatically after uploading APKs (pass `--skip-pages` to skip).

**Ad hoc** (copy/logo/content changes without a release):

```bash
./scripts/deploy_pages.sh          # build + force-push pages
./scripts/deploy_pages.sh --dry-run
# or: site-deploy / devenv tasks run site:deploy
```

Optional overrides: `PAGES_SSH_HOST`, `PAGES_PUSH_URL`, `PAGES_REMOTE`, `PAGES_BRANCH`.

For day-to-day git on this repo, prefer the same host in `origin`:

```bash
git remote set-url origin ssh://git@codeberg-fitguy/fitguy/nofud.git
```

Update product copy in `website/content/` when messaging changes, then run `deploy_pages.sh` again.

Regenerate the social card after logo changes:

```bash
uv run --with pillow python scripts/generate_og_image.py
```

## App icon

Chompass uses original launcher and splash artwork (distinct from Fud AI). The editable source is the SVG mark `scripts/assets/chompass_icon_mark.svg`. Regenerate themed variants with:

```bash
uv run --with pillow python scripts/generate_icons.py
```

Requires `resvg` on `PATH`, or `nix` so the script can run `nix shell nixpkgs#resvg -c resvg`. The script rasterizes the SVG at 2048px, builds a programmatic squircle mask, then writes:

- Density `mipmap-*` PNGs (legacy pre-masked fallbacks) and splash `ic_logo*` drawables
- Adaptive launcher layers: `drawable-nodpi/ic_launcher_foreground.png`, `ic_launcher_monochrome.png`, per-theme `drawable/ic_launcher_background_*.xml`, and `mipmap-anydpi-v26/ic_launcher_*.xml` (system icon shape + Material You themed icons)
- PWA / F-Droid / website store icons (still pre-shaped squircles)
- Generated brand preview `scripts/chompass_icon_master.png` (do not edit)

Edit the mark SVG (or regenerate it via `uv run python scripts/assets/build_icon_mark.py`) before running the command. See [ASSET_CREDITS.md](ASSET_CREDITS.md).

## On-device LLM

Gemma 4 E2B-it via LiteRT-LM. Tier A (text) and Tier B (photo) are wired into production dispatch behind a default-off Settings toggle; the model is an in-app download, not bundled. See [`ON_DEVICE_LLM.md`](ON_DEVICE_LLM.md).

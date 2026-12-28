# Chompass Privacy Policy

Chompass is an ad-free calorie tracker forked from [Fud AI](https://github.com/apoorvdarshan/fud-ai). Available as an Android app and a browser PWA.

## Summary

- **No ads** - Chompass does not include AdMob or any other advertising SDK.
- **No analytics** - No usage tracking, crash analytics, or telemetry SDKs are bundled.
- **No accounts** - There is no sign-in or central user database. Optional **user-hosted sync** (WebDAV / sync JSON) is configured by you against your own server; Chompass does not operate a sync backend.
- **Local storage** - Food logs, weight history, profile, and Coach chat are stored on your device (or in the browser for the PWA).
- **Bring your own AI key** - API keys are encrypted at rest on your device before storage. AI requests go from your device to the provider you choose, not through a Chompass server. What each feature sends is listed in [AI data sharing by feature](#ai-data-sharing-by-feature).
- **On-Device (Private)** - On Android, optional Gemma 4 is the **only fully private configuration**: food analysis, "What if?", and goal estimates run on the device and nothing is uploaded for those paths.

## API keys

| Client | How keys are stored |
|--------|---------------------|
| **Android** | EncryptedSharedPreferences with an AES-256 master key in the Android Keystore. The keychain file is excluded from cloud backup and device transfer. |
| **PWA** | Web Crypto AES-GCM with a non-extractable wrapping key; ciphertext is kept in IndexedDB. |

Keys are decrypted in memory when you use AI features, then sent only to the provider you configure. Encryption protects keys at rest on disk. It does not protect against malware, a rooted/jailbroken device, or a compromised browser page that can run as the app.

Clearing app data (Android) or site data (browser) removes stored keys. Reinstalling the Android app after a Keystore mismatch can also wipe keys.

## Data on your device

The app stores locally:

- Food entries, photos, favorites, and diary exports
- Weight and body-fat history
- Optional water intake log (also written to Health Connect if you enable sync and allow the hydration permission)
- Profile, goals, and settings
- Coach conversation history
- Widget snapshots (Android)

**Delete All Data** (Settings) wipes app storage only. It does not remove records you previously synced to Health Connect - manage those in the Health Connect app if needed.

## Network requests

Chompass may contact external services only when you use a feature that requires it:

| Feature | What is sent | Where |
|---------|----------------|-------|
| AI features (see [AI data sharing by feature](#ai-data-sharing-by-feature)) | Food photos, meal text, chat context, profile, and diary totals, depending on the feature | Your configured AI provider |
| Barcode scan | Scanned barcode. When Open Food Facts has a front product photo, it is also fetched from Open Food Facts' image CDN for display on your device | Open Food Facts public API / image CDN |
| Offline barcode packs (Android) | Nothing about your scans. A one-off download fetches a static pack file (barcode → name, brand, per-100g macros) from this project's Codeberg releases — only when you tap Download in Settings → Food & Entry → Offline product data, Wi-Fi-only by default. Scans themselves never query anywhere new | Codeberg release assets |
| Packaged-product search (Android) | The product or brand search string you type, while Open Food Facts search is on (on by default; switch it off in Settings or on the Add Food sheet's databases heading). Query only, never diary data | Open Food Facts public API |
| Food photos (barcode hint) | Barcodes decoded from food photos are looked up on Open Food Facts when the analysis runs on a cloud provider; on-device analysis skips the lookup | Open Food Facts public API |
| Weather widget | Your chosen city name and its coordinates | Open-Meteo (openweather-style forecast API, no account) |
| Voice entry (cloud STT providers) | The recorded audio clip, only when you select Whisper / Gemini / Deepgram / AssemblyAI in Settings | Your configured STT provider. **Default voice input is on-device and sends nothing.** |
| Health Connect | Nutrition, weight, body fat, height, water (write); bone mass, body water, lean body mass, sleep, resting heart rate, hydration, steps, energy (read) if you enable sync | Google Health Connect **on-device** (Android 14+: system module; Android 13 and lower: optional Play Store APK). No Chompass cloud. |
| User-hosted sync | Sync document (diary, metrics, water, favorites, recipes; not API keys; food photos only when you enable photo sync) | WebDAV URL you configure |
| Recipe import (Android, optional) | The host and API token you enter, sent only to that host to list and fetch recipes and meal plans. Nothing is sent until you enter both and tap Test connection or Import. The token is stored encrypted on device, excluded from sync and backups, and never logged | Mealie or Tandoor instance you configure |
| App update check | Nothing app-specific: one anonymous request for the latest release tag, compared locally. Runs at app start and when you open Settings → About | Codeberg releases API |

Optional **Health Connect background sync** (off by default, requires an explicit background-read permission) only reads from Health Connect on-device on a periodic schedule; it sends nothing off the device. User-hosted WebDAV sync runs when you tap **Sync now**, or optionally once per day when you open the app if you enable **Sync on open**. The Android local backup option writes a sync document without photo refs as Chompass-sync.json in a folder you choose; depending on the provider you pick, that folder can be on this device or in a cloud service, and that provider may upload the diary. It writes on demand or once per day when you open the app and does not import the file.

On Android 14+, Health Connect is a system/Mainline module. Chompass never requires installing the old Play Store Health Connect APK on those versions, and does not require sandboxed Play. If your ROM does not expose the Health Connect service to apps, use diary / body-metrics export/import (or WebDAV) instead.
Chompass does not sell or share your health data for advertising.

## AI data sharing by feature

Chompass routes all AI features to the provider you choose in **Settings → AI Provider**. With a **cloud provider** (Gemini, OpenAI, Anthropic, xAI, OpenRouter, Together AI, Groq, Hugging Face, Fireworks, DeepInfra, Mistral, Ollama pointed at a remote server, or a custom OpenAI-compatible endpoint), the following data leaves your device when you use each feature:

| Feature | What is sent to the cloud provider |
|---------|-------------------------------------|
| Food analysis (photo or note) | The food photo(s) and/or meal text you submit, and your custom AI instructions if you saved any. Fill missing and Recalculate on a saved entry send its name, serving, nutrients and ingredients. In the web app, a scanned barcode also sends the product data from Open Food Facts |
| "What if?" meal impact | The meal being reviewed, today's logged diary totals before/after, your profile, and your custom AI instructions if you saved any |
| Coach chat | Your message and any photo you attach, chat history, your profile, food/weight/body-fat logs, body measurements, fasting status, day-type targets with your average active calories, and your custom AI instructions. Active calories can come from Health Connect if you enable sync |
| AI goal estimation (onboarding plan, Settings → Recalculate) | Your profile (gender, age, weight, height, body fat, activity, goal, diet mode), logged food/weight trends, body measurements, day-type targets, and energy-burn averages. Energy burn can come from Health Connect if you enable sync. Your custom AI instructions are included if you saved any |
| Optional nutrient goals | Your profile, and your custom AI instructions if you saved any |
| Gemini Google Search (if enabled) | The AI request context is additionally sent to Google Search |

Your API key goes only to the provider you configured; Chompass has no server in between. Providers' own privacy policies govern how they store or train on data you send them.

**On-device Gemma 4 (Android) is the only fully private configuration.** Food analysis, "What if?", and goal estimates run on your phone and nothing is uploaded for those paths with cloud fallback off. Coach, meal ingredient breakdown, and grounded entry are not available on-device yet. The model file itself is downloaded from Hugging Face, a third-party host.

If you enable the **Fallback Provider** setting, failed requests are retried with a second provider, and the same data goes to whichever provider actually answers. Local Ollama (localhost) sends requests to your own machine, not a cloud provider.

## Meal sharing

Shared meals use a `chompass://` deep link with base64-encoded nutrition JSON. Links you send leave your device through the app or messenger you choose. Chompass can **import** meals shared from upstream Fud AI (`fudai://` links) but does not link outbound shares to third-party websites.

## Upstream

Chompass is based on open-source software by Apoorv Darshan (upstream portions previously MIT — see [NOTICE](NOTICE.md)). Chompass is licensed under the GNU GPL v3 or later ([LICENSE](../LICENSE)).

## Contact

Source and issues: https://codeberg.org/fitguy/chompass

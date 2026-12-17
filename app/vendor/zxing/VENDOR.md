# Vendored: zxing-wasm (reader-only build)

- Package: `zxing-wasm` v3.1.9 (https://github.com/Sec-ant/zxing-wasm)
- License: MIT (wrapper) / Apache-2.0 (embedded zxing-cpp)
- Files (downloaded 2026-12-14 from jsDelivr, pinned version):
  - `zxing-reader.js` — `https://cdn.jsdelivr.net/npm/zxing-wasm@3.1.9/dist/iife/reader/index.js`
    - sha256 `456a27a109cfc6019695f19de634e8aac9e92b0b984757036de467a3c4f31057`
  - `zxing_reader.wasm` — `https://cdn.jsdelivr.net/npm/zxing-wasm@3.1.9/dist/reader/zxing_reader.wasm`
    - sha256 `98354cd653ca45dd875673c34ab4b0e995672f3eda758d6ab79a1ed8b77811f1`

Why the IIFE build: the ES build (`dist/es/reader/`) is not self-contained (imports
`../share.js`, `../bindings/*`), which would mean vendoring a file tree and pulling
minified code into `tsc --checkJs` via the import graph. The IIFE build is a single
file exposing the `ZXingWASM` global (`readBarcodes`, `prepareZXingModule`), loaded
lazily via a `<script>` tag by `src/lib/barcode-detect.js` only when the native
BarcodeDetector API is missing or broken.

Single-threaded build: no SharedArrayBuffer, no COOP/COEP headers required.

To upgrade: bump the version in both URLs, re-download, update the hashes above,
and re-verify the fallback path on a browser without working BarcodeDetector
(Firefox desktop is the easiest).

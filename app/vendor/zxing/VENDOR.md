# Vendored: zxing-wasm (reader-only build)

- Package: `zxing-wasm` v3.1.8 (https://github.com/Sec-ant/zxing-wasm)
- License: MIT (wrapper) / Apache-2.0 (embedded zxing-cpp)
- Files (downloaded 2026-12-02 from jsDelivr, pinned version):
  - `zxing-reader.js` — `https://cdn.jsdelivr.net/npm/zxing-wasm@3.1.8/dist/iife/reader/index.js`
    - sha256 `7eae17ea3809796ea13b63d175a404dcea1e2f737697e90656fb374b16583758`
  - `zxing_reader.wasm` — `https://cdn.jsdelivr.net/npm/zxing-wasm@3.1.8/dist/reader/zxing_reader.wasm`
    - sha256 `8451d7fe72f3d8e9ced56c7b6805e8bab88a0c218bfcd25c47c0a999e8188f3d`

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

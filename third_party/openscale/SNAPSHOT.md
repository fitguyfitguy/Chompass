# Vendored openScale BLE drivers

Chompass vendors a driver-scoped slice of [oliexdev/openScale](https://github.com/oliexdev/openScale)
(GPL-3.0-or-later) for native in-app BLE scale sync. This file is the vendor
manifest: what was copied, from which commit, with which recorded deltas, and the
policies for touching any of it.

## Upstream pin

- Repository: `https://github.com/oliexdev/openScale`
- Commit: `3b044f2b394add1864555a0838130fad7ad83a49` (branch `master`, recorded 2026-12-12)
- Upstream license: GPL-3.0-or-later (same as Chompass; headers kept verbatim)
- BLE stack: [blessed-kotlin](https://github.com/weliem/blessed-kotlin) 3.1.0 (MIT, via JitPack) — NOT vendored, a Gradle dependency.

## Policies

(a) **Zero-delta.** Never reformat, refactor, lint-fix, or "modernize" vendored
files. The only permitted local change is the recorded delta below, applied
mechanically.

(b) **Upstream-first.** Any bug fix to vendored code goes to oliexdev/openScale
as a PR first, then is pulled back here at a new pin (update table + SHA + rerun
tests). Never diverge locally.

(c) **Sync procedure.** On an upstream release worth taking: rerun
`scripts/vendor_openscale_check.sh` at the old pin (sanity), swap the pin in this
file, re-copy changed files verbatim, re-apply the recorded deltas, rerun
`./gradlew :app:testDebugUnitTest` + `scripts/vendor_openscale_check.sh`, update
the table + SHA. Any new unresolved `com.health.openscale.*` import → vendor the
containing upstream file verbatim and add a table row (expansion rule).

(d) **Expansion rule.** If a vendored file imports something under
`com.health.openscale.*` that is not present in the vendored ring, copy the
containing upstream file at the same pin verbatim and add a table row here.
This is mechanical: no judgment, no adaptation.

## Recorded deltas

Only these deviations from upstream bytes are allowed:

1. **R-IMPORT** — `import com.health.openscale.R` → `import app.chompass.R`.
   Rows in the table marked `R-IMPORT` carry exactly this one-line change; the
   check script applies it to the fetched upstream copy before hashing.
2. **String closure** — all `R.string.*` keys referenced by vendored files are
   copied verbatim into `android/app/src/main/res/values/openscale-vendor.xml`
   (English-only). Exception: `gender_male` / `gender_female` reuse
   Chompass's existing keys (identical English text, already translated).
   The 2026-12-12 pin (`3b044f2b`) added 28 keys: the 23 `eval_formula_*`
   strings (`eval_formula_age_bmi`, `eval_formula_age_bmi_desc`,
   `eval_formula_asian_bmi`, `eval_formula_asian_bmi_desc`,
   `eval_formula_fat_gallagher`, `eval_formula_fat_gallagher_asian`,
   `eval_formula_fat_gallagher_asian_desc`, `eval_formula_fat_gallagher_desc`,
   `eval_formula_iotf_bmi`, `eval_formula_iotf_bmi_desc`,
   `eval_formula_lbm_ffmi`, `eval_formula_lbm_ffmi_desc`,
   `eval_formula_waist_idf_asian`, `eval_formula_waist_idf_asian_desc`,
   `eval_formula_waist_ncep`, `eval_formula_waist_ncep_desc`,
   `eval_formula_water_fat`, `eval_formula_water_fat_asian`,
   `eval_formula_water_fat_desc`, `eval_formula_weight_bmi`,
   `eval_formula_weight_bmi_desc`, `eval_formula_whtr_nice`,
   `eval_formula_whtr_nice_desc`), the four segmental body-composition labels
   (`measurement_type_segmental_fat_upper_body`,
   `measurement_type_segmental_fat_lower_body`,
   `measurement_type_segmental_muscle_upper_body`,
   `measurement_type_segmental_muscle_lower_body`) and
   `measurement_type_source`.
3. **Room annotations** — vendored entities reference `androidx.room.*`
   annotations; Chompass has no Room. Satisfied by the annotation-only artifact
   `androidx.room:room-common` 2.8.5 (no Room runtime, no code generation).
4. **Splits** (below) — verbatim declarations extracted from larger upstream
   files whose full contents would cascade in openScale's app layer.
5. **HOLD** — `deltas/standard-weight-profile-hold.patch`, applied after
   R-IMPORT on `StandardWeightProfileHandler.kt` only. The BF105 repeats the
   weight indication before the body-composition packet. Publishing on that
   repeat clears the buffer and drops fat. The patch holds the weight until
   composition arrives, or for 3 seconds. On a pin bump, re-apply this patch.
   If it fails, the check stops. Do not hand-merge the handler. Upstream the
   patch, then drop this delta.

   2026-11-11 refinement: upstream's own `StandardWeightProfileHandlerTest`
   caught the first HOLD version swallowing a genuine second weigh-in in one
   connection ("consecutive weigh-ins … stay separate measurements"). The
   repeat-suppression now only drops a weight packet that carries the published
   row's timestamp — or, when neither has one, only within the 3 s settle
   window. All 14 upstream tests pass on the patched handler.

   **Upstream PR prep (2026-11-11, not pushed):** branch
   `upstream/bf105-composition-hold` at the pin in the local checkout
   `~/dev/apps/openscale-upstream` (materialized file-by-file from
   raw.githubusercontent.com — bulk git fetch and the codeload tarball were
   both throttled off this network; 604/650 files, docs/custom_scale photos
   excluded; no git history, re-fetch from origin before any real push). The
   branch carries the patch applied to pristine upstream plus
   `PR_BF105_COMPOSITION_HOLD.md` (PR title + body: BF105 repeat-weight
   symptom, real captured frames as evidence). Push/fork/PR from there when
   the maintainer gives the go.

## Vendored files

Tree path = upstream path with the `android_app/` prefix → `android/`.
Hashes are of the **tree copy** after the recorded deltas. Verified by
`scripts/vendor_openscale_check.sh`.

| Upstream path | Delta | sha256 (tree copy) |
|---|---|---|
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/ScaleCommunicator.kt | - | d7428b46a84ca53a9e76da8214bcbabd044e4109af19f39871b5b30c188f5848 |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/data/ScaleMeasurement.kt | - | 20a7606591538d10bdc697e0ba6ed2d834392635bd537e96aff857d360627a49 |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/data/ScaleUser.kt | - | af75d82bb8b60cdb85091d746f4e0f9e4fcbb06a89371db36aeefae8e4513617 |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/libs/BeurerBf1000Lib.kt | - | 2e0ab8b5c61a5edae6f06402d689073e0c7634b17719d7c75c241939f55bd058 |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/libs/BodyMiScaleLib.kt | - | 4c76cef3864f3dc9d9368f0a48e636df93452c942f6f13baedada9f45af30a1e |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/libs/MiScaleLib.kt | - | 10250bd54da0e87e275fa8ee6641b3e64a4b31456457e687daa09234d52a1c6c |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/libs/RenphoBodyComposition.kt | - | 37d328429f440abca6cb5caeccaecf3fdba640501629a5c7fa70f1b5d7bf0372 |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/BeurerBF450Handler.kt | - | e30bcbe0e43a447a724f741084b38efce4422b67c4cd65e6391222a04d2d3324 |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/BeurerSanitasHandler.kt | R-IMPORT | 36fa74f9f658ae7b8c6070b912791942ad32b33489e8de4419aa0813e839fc07 |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/MGBHandler.kt | R-IMPORT | 43707842c13340cea49048c516e0cbaf53076341dec9d73ed53c38e441632deb |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/MedisanaBs44xHandler.kt | R-IMPORT | e9fdbe5715dc8622b450e6fdb2d3aca5bacc51ac8b204c761b7252f1481d9a23 |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/MiScaleHandler.kt | R-IMPORT | 6c2d178d39bcba827b824bc838ff21133df4b2066e2167c6d6d21ec647aff4c9 |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/PlainSigScaleHandler.kt | - | e0a772743b1cf7407896a9d722295043de04cdcba58424c714c82198a26158ed |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/RenphoHandler.kt | R-IMPORT | 91945f512f5667c921196e06b518281a2429a6d23df85625a15e77cf41b1db87 |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/ScaleDeviceHandler.kt | R-IMPORT | 10f78c0ff727162e21f2936762816ad73a9011bedab2180871bc42c826f5a548 |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/StandardBeurerSanitasHandler.kt | R-IMPORT | 32789127fd1715f95969b119427982583e6cec356ebbd6992e646f650de131c2 |
| android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/StandardWeightProfileHandler.kt | R-IMPORT+HOLD | 96e471ee83ce027fca914f7768674c6ddb934dba4425bbf878b639c611f8f5f8 |
| android_app/app/src/main/java/com/health/openscale/core/data/Enums.kt | R-IMPORT | 0043a0b409211af066e5fe7a00a40285e09e111d0540b0f24a63a99cb7ba3b41 |
| android_app/app/src/main/java/com/health/openscale/core/data/Evaluation.kt | R-IMPORT | db263a7f6d89e157d1df0eb16afa0d13f9d71fd82551f594cb9e123401484645 |
| android_app/app/src/main/java/com/health/openscale/core/data/Measurement.kt | - | f2998a0b9b9d1763e6b5c8220eb3efeb792f9962faab8914b1d91d25b8a6d218 |
| android_app/app/src/main/java/com/health/openscale/core/data/MeasurementSource.kt | - | d1f254ea108e5eb4bb64a47d1d819a4b53f0deb8af1fe64151263cb395077d69 |
| android_app/app/src/main/java/com/health/openscale/core/data/MeasurementType.kt | R-IMPORT | 8062fdae9ec72e6f1ecf9b70ebfbc1705e06d0b6424a2ca3a4a95594251ea299 |
| android_app/app/src/main/java/com/health/openscale/core/data/MeasurementValue.kt | - | 309c6ed189246a563bb1d2d6c6d7dc6fccd5dd160a020e64f45b1155757a4384 |
| android_app/app/src/main/java/com/health/openscale/core/data/User.kt | - | b41c55f59f8070e495318d2926c649a93f762d8f68c71afbf3d05955282c9f4e |
| android_app/app/src/main/java/com/health/openscale/core/model/MeasurementValueWithType.kt | - | 21db01b6b4538b9f4a04588b5f9005b3e7034701a3f7d23141cb557071989692 |
| android_app/app/src/main/java/com/health/openscale/core/model/MeasurementWithValues.kt | - | f98a35fb194379e82c867285b2b1b1ffc375da7025bac3d23e7112e54836a703 |
| android_app/app/src/main/java/com/health/openscale/core/utils/ConverterUtils.kt | - | 2f60c2c5a8a8588ecb4d1706197ab41654c79a0e1f5509c006d15f0ed42c71ce |
| android_app/app/src/main/java/com/health/openscale/core/utils/LocaleUtils.kt | - | 34826976cc50ba10e83205d41a7928925a3e8a059a848fbcccc97b352c0babbb |
| android_app/app/src/main/java/com/health/openscale/core/utils/LogManager.kt | - | 6c5bac81dd62ac407d6cfcf6e683ff3d43e3870e934ccfbe54b9d985f03e670d |
| android_app/app/src/main/res/drawable/ic_bmr.xml | - | e8e10a6e5cf657987853345a6a17390819af92369b4dd7231d51290af9657b84 |
| android_app/app/src/main/res/drawable/ic_bone.xml | - | e75da290d82834e4187f7b2e1bd2059bf4b56a20bff1a6e1805050459b8b472b |
| android_app/app/src/main/res/drawable/ic_caliper1.xml | - | f9a46177acd947d01430d17acdef147d4ebf32add6635bb619bfb8e0a3720871 |
| android_app/app/src/main/res/drawable/ic_caliper2.xml | - | dbed7b0dbc96a4bd88249867355cb2324953771136335140ae2f73ebfc04fdc4 |
| android_app/app/src/main/res/drawable/ic_caliper3.xml | - | 85ef0e3120937f0dcea14255a15d820a5a738e0a0ae27cf6025245dae86a511f |
| android_app/app/src/main/res/drawable/ic_calories.xml | - | 6792d95ae1e1ee49123c641fca5d1428c9cfd058eedf1c4a2f92f747e9247073 |
| android_app/app/src/main/res/drawable/ic_chest.xml | - | cd126f0b6931ada295bdc5658d197d8e422b6f545a9b056742a8b8c3749e4eb6 |
| android_app/app/src/main/res/drawable/ic_comment.xml | - | e41b345148af9038d809c2c76ef3f47ffd281028951895df3389ea8276ba7f88 |
| android_app/app/src/main/res/drawable/ic_date.xml | - | 580fc5fe7b3c205fb2d2d5f32879eb668f80df44d1f3993a85a1b8b4a4e75709 |
| android_app/app/src/main/res/drawable/ic_fat.xml | - | 5b19884320299d00d77a8e5e8ae032b21199552beaf37a4c999acda1e1f6bd78 |
| android_app/app/src/main/res/drawable/ic_fat_caliper.xml | - | b0368841a0944442e44633452455be843b4f9041d09a179fc4f6d38bf500c0be |
| android_app/app/src/main/res/drawable/ic_hip.xml | - | 9f5a61320df27305fd6040a4d96cd625488c2e741b23707d0bf4b0321cbeaed4 |
| android_app/app/src/main/res/drawable/ic_lbm.xml | - | 360c9f827af2682418ea6b2279710ea73863c6e7893bb6a94e8fbd8d1765afba |
| android_app/app/src/main/res/drawable/ic_muscle.xml | - | 0fa94744091c562c7c6926db51848e6f8555a3a772ee98528b3600bec29780c2 |
| android_app/app/src/main/res/drawable/ic_neck.xml | - | 96e0b075a1018c5692add29e4fde498cc7608c1c99a601e7c5295430ae32844a |
| android_app/app/src/main/res/drawable/ic_tdee.xml | - | 8577af70af83fddeff44ca362627fd31eeceb6cc9ebdd36c7d30d3505395c7b6 |
| android_app/app/src/main/res/drawable/ic_thigh.xml | - | 73118547d8452c7af916c8fb5a4569e175e4045974b793adb5f3a40a3f70f8ba |
| android_app/app/src/main/res/drawable/ic_time.xml | - | f1bf4f35682357867603f5547349c1e41a7da64e71438fbca62d5c9a84a4385d |
| android_app/app/src/main/res/drawable/ic_user.xml | - | 0849806351877acb60ccd37fc3d2346355191868a25ea2184c2ca0ea0b005b50 |
| android_app/app/src/main/res/drawable/ic_visceral_fat.xml | - | 07c7c4e07d58dc7a70f5a34360e749f9c6a52e3ab276e6c1e1fce4932627c73b |
| android_app/app/src/main/res/drawable/ic_waist.xml | - | 8ff630af8f2c90665e3f955fdca8b82b43160db24b1126bfd7a460d187965eb3 |
| android_app/app/src/main/res/drawable/ic_water.xml | - | 4759ef71c034f620c91c3a5d7a1bc0abf95a7690dfcd044edfd519cbf009508d |
| android_app/app/src/main/res/drawable/ic_weight.xml | - | 446689c00f8d1033680b4953a9aa601503e0c85f2377b7aeda2ddb2d78673125 |
| android_app/app/src/main/res/drawable/ic_whr.xml | - | 52e2e8fc8b6b0b880ca751e6e7be9db63b81ba1882d480b9f0cde39676266a9e |
| android_app/app/src/main/res/drawable/ic_whtr.xml | - | 908647483c93902f3707fa1d8ddf82e8c5054397555d31eb27d4d133c92e31b0 |
| android_app/app/src/test/java/com/health/openscale/core/bluetooth/scales/MiScaleHandlerVariantTest.kt | - | 84177d9768f1e5a4c9944806d48c766599c23c6a0634e5a50f538758e8a7dfd9 |
| android_app/app/src/test/java/com/health/openscale/core/bluetooth/libs/MiScaleLibTest.kt | - | d1096cb0aed5b2c598a587737e7526377285cd4e90689ff63b01cf790d366798 |
| android_app/app/src/test/java/com/health/openscale/core/bluetooth/libs/BodyMiScaleLibTest.kt | - | 8189587c7ca00efcdb2b559bf60fa092f2750fef9515df4e363ef1dcbeb6d620 |


## Splits (verbatim declarations, no upstream 1:1 file)

These files are NOT in the checksum table. Their content is upstream-verbatim
declaration(s) extracted from a larger upstream file, plus the GPL header.

| Tree path | Split from (upstream) | Note |
|---|---|---|
| `android/app/src/main/java/com/health/openscale/core/service/ScannedDeviceInfo.kt` | `core/service/BleScanner.kt` | data class + KDoc copied verbatim |
| `android/app/src/main/java/com/health/openscale/core/bluetooth/scales/TuningProfile.kt` | `core/bluetooth/scales/ModernScaleAdapter.kt` | enum declaration verbatim; `forGatt()`/tuning data classes NOT vendored (adapter-layer, unused by Chompass transport) |
| `android/app/src/main/java/com/health/openscale/BuildConfig.kt` | — (Gradle-generated upstream) | Chompass-side shim object bridging `VERSION_NAME`/`VERSION_CODE`/`APPLICATION_ID`/`BUILD_TYPE` to `app.chompass.BuildConfig`; `BUILD_TIME_UTC`/`GIT_SHA` stubbed |

## Deliberately NOT vendored

- `GattScaleAdapter.kt`, `SppScaleAdapter.kt`, `ModernScaleAdapter.kt`,
  `BroadcastScaleAdapter.kt`, `ScaleFactory.kt`, `ScaleCommunicator`'s
  communicator implementations — Chompass implements its own transport
  (`app/chompass/scale/ScaleBleTransport.kt`) over blessed-kotlin.
- `core/facade/*`, `core/model/*`, `core/database/*` — Chompass repositories
  replace these.
- `core/data/UserGoals.kt` — no vendored file imports it (grep at the
  2026-12-12 pin); it belongs to openScale's goal/evaluation app layer.
- openScale-sync (`openScale-sync` repo) — app-to-app bridging is obsolete once
  the driver is in-app; Chompass never writes composition records to Health
  Connect.
- All other scale handlers (upstream `scales/` dir) — only the vendored family
  set (PlainSIG standard, Beurer/Sanitas, Renpho, Mi Scale, Medisana, MGB) is
  vendored. If the device pass finds an unclaimed device, vendor the missing
  handler at the same pin per policy (d).
- `XiaomiS800Handler.kt` + `libs/XiaomiS800Lib.kt` — **broadcast-only** at this
  pin (`LinkMode.BROADCAST_ONLY`, data arrives via `onAdvertisement`; also pulls
  a bouncycastle runtime dependency for its CCM crypto). Chompass's transport is
  GATT-only and never forwards advertisements, so the handler could never
  produce data. Re-evaluate only if/when a broadcast path exists
  (docs/local/SCALE_SURVEY.md, 2026-11-11 expansion pass). The same rule
  excludes `MiScaleS400Handler` (encrypted protocol + key-entry UX),
  `HuaweiHagridWspHandler` (CAK/C1/C2 key entry) and `QardioBaseHandler`
  (profile-learning complexity).

## Replay fixture

Two replay fixtures under `android/app/src/test/resources/`:

- `openscale_beurer_frames.json` + `StandardBeurerBf105ReplayTest` replay the
  BF105 standard-profile path (0xFFFF user list + UDS registration/consent +
  2A9D/2A9C measurements) through `StandardBeurerSanitasHandler`. The three
  measurement frames are **real bytes** from the live BF105 session (same
  session as `StandardWeightProfileHoldTest`); the handshake frames are
  hand-built (`"synthetic": true`) pending the full logcat capture — runbook in
  `docs/local/SCALE_SURVEY.md`; flips to false only when every frame is captured.
  At the 2026-12-12 pin the fixture also carries a half-body frame on the
  BF105's private 0x0008 characteristic. It is now **captured** (2026-12-14
  device pass, `1E A0 00 C8 00 84 01 75 01`), so the half-body composition path
  is exercised on real bytes alongside the whole-body one. The handshake frames
  stay synthetic: the live scale reports five stored slots, not the empty list
  this fixture replays.
- `openscale_beurer_bf700_synthetic.json` + `BeurerSanitasProtocolTest` replay a
  synthetic BF700/800 custom-0xFFE0 handshake through `BeurerSanitasHandler`
  (no BF700 hardware exists; kept to exercise the custom-protocol path).

## Driver registry ordering

`ScaleDriverRegistry` order follows upstream `ScaleFactory.createHandlers()`
precedence for the vendored subset: PlainSig first, then BeurerBF450,
BeurerSanitas, StandardBeurerSanitas, Renpho, MiScale, MedisanaBs44x. One
deliberate deviation: `MGBHandler` MUST be last — it claims any device
advertising service `0xFFB0` (upstream `ScaleFactory.createHandlers()`
documents this ordering constraint).

PlainSig, MiScale and Renpho are fixture-verified only (upstream unit tests at
the same pin; no hardware pass — never claim device-verified coverage for them).

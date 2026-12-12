// @ts-check
import { measurements, profile as profileStore, bodyFat } from "../lib/db.js";
import { usNavyBodyFatPercent, relativeFatMassPercent, waistToHipRatio, waistToHeightRatio, estimatedSkeletalMuscleMassKg } from "../lib/chompass-core/formulas.js";
import { t } from "../lib/i18n/index.js";
import { openConfirm } from "../lib/ui/dialog.js";

export class MeasurementsView extends HTMLElement {
  connectedCallback() {
    this.render();
  }

  async render() {
    const [all, prof] = await Promise.all([measurements.all(), profileStore.load()]);
    const sorted = all.slice().sort((a, b) => b.date.localeCompare(a.date));
    const latest = sorted[0];
    let navy = null;
    let rfm = null;
    let whr = null;
    let wth = null;
    // SMM-LEE (display only): needs the three limb girths + profile sex/age/height.
    const smmKg = latest
      ? estimatedSkeletalMuscleMassKg({
          sex: prof?.sex,
          age: prof?.age,
          heightCm: prof?.heightCm,
          upperArmCm: latest.upperArmCm,
          thighCm: latest.thighCm,
          calfCm: latest.calfCm,
        })
      : null;
    if (latest && prof) {
      if (latest.waistCm != null && latest.neckCm != null) {
        navy = usNavyBodyFatPercent({
          sex: prof.sex,
          waistCm: latest.waistCm,
          neckCm: latest.neckCm,
          heightCm: prof.heightCm,
          hipsCm: latest.hipsCm ?? undefined,
        });
      }
      if (latest.waistCm != null) {
        rfm = relativeFatMassPercent({
          sex: prof.sex,
          heightCm: prof.heightCm,
          waistCm: latest.waistCm,
        });
        if (latest.hipsCm) whr = waistToHipRatio(latest.waistCm, latest.hipsCm);
        wth = waistToHeightRatio(latest.waistCm, prof.heightCm);
      }
    }

    this.innerHTML = `
      <h1 class="screen-title">${t("measurements.title")}</h1>
      <p style="color:var(--muted);font-size:0.9rem;margin:0 0 1rem;">
        <a href="#/progress">← Progress</a>
      </p>
      <form class="entry-form card" id="m-form">
        <div class="field-row">
          <div class="field"><label for="neckCm">${t("measurements.neck_cm")}</label><input id="neckCm" name="neckCm" type="number" step="0.1" min="0" /></div>
          <div class="field"><label for="waistCm">${t("measurements.waist_cm")}</label><input id="waistCm" name="waistCm" type="number" step="0.1" min="0" required /></div>
          <div class="field"><label for="hipsCm">${t("measurements.hips_cm")}</label><input id="hipsCm" name="hipsCm" type="number" step="0.1" min="0" /></div>
        </div>
        <div class="field-row">
          <div class="field"><label for="chestCm">${t("measurements.chest_cm")}</label><input id="chestCm" name="chestCm" type="number" step="0.1" min="0" /></div>
          <div class="field"><label for="upperArmCm">${t("measurements.upper_arm_cm")}</label><input id="upperArmCm" name="upperArmCm" type="number" step="0.1" min="0" /></div>
          <div class="field"><label for="thighCm">${t("measurements.thigh_cm")}</label><input id="thighCm" name="thighCm" type="number" step="0.1" min="0" /></div>
        </div>
        <div class="field-row field-row--2">
          <div class="field"><label for="calfCm">${t("measurements.calf_cm")}</label><input id="calfCm" name="calfCm" type="number" step="0.1" min="0" /></div>
          <div class="field"><label for="wristCm">${t("measurements.wrist_cm")}</label><input id="wristCm" name="wristCm" type="number" step="0.1" min="0" /></div>
        </div>
        <button type="submit" class="btn btn--primary">${t("measurements.save")}</button>
      </form>
      ${
        navy != null || rfm != null || whr != null || wth != null || smmKg != null
          ? `<div class="card">
              <h2 class="chart-title">${t("measurements.from_latest")}</h2>
              <div class="stat-badges">
                ${navy != null ? `<div class="stat-badge"><strong>${navy.toFixed(0)}%</strong>${t("measurements.navy_bf")}</div>` : ""}
                ${rfm != null ? `<div class="stat-badge"><strong>${rfm.toFixed(0)}%</strong>${t("measurements.rfm_bf")}</div>` : ""}
                ${whr != null ? `<div class="stat-badge"><strong>${whr.toFixed(2)}</strong>WHR</div>` : ""}
                ${wth != null ? `<div class="stat-badge"><strong>${wth.toFixed(2)}</strong>WTH</div>` : ""}
                ${smmKg != null ? `<div class="stat-badge"><strong>${smmKg.toFixed(1)} kg</strong>${t("progress.estimated_smm")}</div>` : ""}
              </div>
              ${smmKg != null ? `<p style="color:var(--muted);font-size:0.85rem;margin:0.6rem 0 0;">${t("progress.estimated_smm_note")}</p>` : ""}
              ${navy != null || rfm != null
                ? `<p style="color:var(--muted);font-size:0.85rem;margin:0.6rem 0 0;">${t("measurements.tape_caption")}</p>
                   ${navy != null && rfm != null
                     ? `<div class="field-row" style="margin-top:0.5rem;">
                          <label><input type="radio" name="tapeSrc" value="navy" checked /> ${t("measurements.source_navy")}</label>
                          <label><input type="radio" name="tapeSrc" value="rfm" /> ${t("measurements.source_rfm")}</label>
                        </div>`
                     : ""}
                   <button type="button" class="btn" id="use-as-bf" style="margin-top:0.5rem;">${t("measurements.use_as_bf")}</button>`
                : ""}
            </div>`
          : ""
      }
      <div class="card">
        <h2 class="chart-title">${t("measurements.history")}</h2>
        ${
          sorted.length === 0
            ? `<p class="empty-state" style="padding:1rem 0;">${t("measurements.empty")}</p>`
            : `<div class="history-list">
                ${sorted
                  .map(
                    (m) => `
                  <div class="history-item">
                    <span>${shortDate(m.date)} · waist ${m.waistCm ?? "—"} · neck ${m.neckCm ?? "—"} · hips ${m.hipsCm ?? "—"}</span>
                    <button type="button" data-del="${m.id}">${t("measurements.delete")}</button>
                  </div>`
                  )
                  .join("")}
              </div>`
        }
      </div>
    `;

    this.querySelector("#m-form")?.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const fd = new FormData(/** @type {HTMLFormElement} */ (ev.target));
      const num = (k) => {
        const v = fd.get(k);
        return v ? Number(v) : null;
      };
      await measurements.put({
        id: crypto.randomUUID(),
        date: new Date().toISOString(),
        neckCm: num("neckCm"),
        waistCm: num("waistCm"),
        hipsCm: num("hipsCm"),
        chestCm: num("chestCm"),
        upperArmCm: num("upperArmCm"),
        thighCm: num("thighCm"),
        calfCm: num("calfCm"),
        wristCm: num("wristCm"),
      });
      this.render();
    });
    this.querySelector("#use-as-bf")?.addEventListener("click", async () => {
      const src = /** @type {HTMLInputElement|null} */ (this.querySelector('input[name="tapeSrc"]:checked'));
      const useNavy = src ? src.value === "navy" : navy != null;
      const pct = useNavy && navy != null ? navy : rfm;
      if (pct == null) return;
      const shown = pct.toFixed(0);
      if (!window.confirm(t("measurements.confirm_log", { pct: shown }))) return;
      await bodyFat.put({
        id: crypto.randomUUID(),
        date: new Date().toISOString(),
        bodyFatPercent: pct / 100,
      });
    });
    this.querySelectorAll("[data-del]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const ok = await openConfirm({
          title: t("measurements.delete_title"),
          message: t("measurements.delete_message"),
          confirmLabel: t("measurements.delete"),
          danger: true,
        });
        if (!ok) return;
        await measurements.delete(btn.getAttribute("data-del"));
        this.render();
      });
    });
  }
}

function shortDate(iso) {
  const d = iso.includes("T") ? new Date(iso) : new Date(`${iso}T00:00:00`);
  return d.toLocaleDateString(undefined, { month: "short", day: "numeric", year: "numeric" });
}

customElements.define("measurements-view", MeasurementsView);

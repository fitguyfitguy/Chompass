// @ts-check
import { captureRerender } from "../lib/ui/rerender.js";
import { APP_VERSION } from "../lib/version.js";
import {
  profile as profileStore,
  foodEntries,
  weights,
  bodyFat,
  measurements,
  bodyComposition,
  water,
  nicotine,
  caffeine,
  dailyNotes,
  prefs,
  goalJournal,
  untrackedDays,
  clearAllUserData,
  resetDiaryData,
} from "../lib/db.js";
import {
  dailyTargets,
  bmr,
  tdee,
  safetyFloorKcal,
  CALORIE_PARSER_CEILING_KCAL,
  effectiveProteinG,
  proteinTargetBasisKg,
  fatFloorGrams,
  BODY_FAT_METHODS,
} from "../lib/chompass-core/formulas.js";
import { rebalanceGoalMacros } from "../lib/chompass-core/macro-balance.js";
import { clampNoteText } from "../lib/chompass-core/clamp-note.js";
import { parseJsonText } from "../lib/json-text.js";
import { computeWeightForecast } from "../lib/chompass-core/forecast.js";
import { exportDiary, importDiary, importDiaryUntracked } from "../lib/chompass-core/diary-format.js";
import { exportBodyMetrics, importBodyMetrics } from "../lib/chompass-core/body-metrics-format.js";

import {
  exportDiaryMarkdown,
  exportDiaryCsv,
  exportBodyMetricsCsv,
  filterDiaryRange,
} from "../lib/chompass-core/export-text.js";
import { CAFFEINE_QUICK_KINDS, NICOTINE_QUICK_KINDS, eaten } from "../lib/chompass-core/models.js";
import { PROVIDERS, modelSelectOptionsHtml, resolveProviderModel, visionModelOptionsHtml, isInsecureHttpUrl } from "../lib/ai/providers.js";
import { saveProviderKey, deleteProviderKey, listConfiguredProviders, loadProviderKey } from "../lib/ai/key-storage.js";
import { validateGeminiApiKey } from "../lib/ai/validate-key.js";
import {
  calculateGoalsWithAi,
  applyingFormulaGoals,
  applyingAiGoals,
  locksFromFilledCustoms,
  resolveGoalsAiClient,
} from "../lib/ai/calculate-goals.js";
import { openChoice, openConfirm } from "../lib/ui/dialog.js";
import { subpageBar, bindSubpageBack } from "../lib/ui/subpage.js";
import { downloadJson, downloadText } from "../lib/download.js";
import {
  buildLocalSyncDocument,
  countDeletedSince,
  importAndMergeSyncDocument,
  loadWebDavSettings,
  saveWebDavSettings,
  syncWebDavNow,
} from "../lib/sync.js";
import { minutesToTimeInput, timeInputToMinutes } from "../lib/meal-schedule.js";
import { scanGaps, FILL_GAPS_ENABLED, disableBannerForever, enableBannerReminders } from "../lib/fill-gaps.js";
import { listFavorites } from "../lib/saved-meals.js";
import { openFillGapsSheet } from "./fill-gaps-view.js";
import {
  HOME_TOP_NUTRIENTS,
  FOOD_LOG_CHIP_KEYS,
  DEFAULT_OPTIONAL_NUTRIENT_GOALS,
  normalizeHomeTopNutrients,
  normalizeFoodLogChips,
  normalizeAveragesSelection,
  AVERAGES_CANDIDATES,
  chipGlyph,
  nutrientDef,
  mergeOptionalGoals,
  MAX_CUSTOM_GOAL_BY_KEY,
} from "../lib/home-nutrients.js";
import { LOCALES, t, tp, formatNumber } from "../lib/i18n/index.js";
import { energyToKcal, energyUnitFromPrefs, energyUnitLabel, energyQuantity, formatEnergy } from "../lib/energy-format.js";
import {
  setPlanEnabled,
  upsertProfile,
  deleteProfile,
  reorderProfiles,
  setPlanMode,
  setDefaultProfile,
  setWeekdayProfile,
  setCyclePattern,
  restartCycle,
  setDayAssignment,
  pausedForKeto,
  MIN_PROFILES,
  MAX_PROFILES,
} from "../lib/chompass-core/macro-plan-edit.js";
import { buildJournalByDate, resolveDay, resolveDayJournaled } from "../lib/chompass-core/macro-plan.js";
import { applyPhase, removePhase, validatePhase, phaseAdherence, MAX_SPAN_DAYS } from "../lib/chompass-core/goal-phase-edit.js";
import { applyingAiGoalsToPlan } from "../lib/chompass-core/macro-plan-edit.js";
import { refreshGoalJournal } from "../lib/goal-journal-store.js";
import { escapeHtml, escapeAttr } from "../lib/ui/html.js";
import { brandMarkSvg, brandWordmark } from "../lib/brand-mark.js";
import { todayIso, shiftDate } from "../lib/date.js";
import { chevronRight } from "../lib/icons.js";

/** UI labels for the body-fat method picker (proper nouns; not localized). */
const BF_METHOD_LABELS = { dexa: "DEXA", bia8: "BIA ×8", bia4: "BIA ×4", tape: "Tape" };

const WEEKDAY_ORDER = ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"];

const WEEKDAY_KEYS = {
  MONDAY: "settings.weekday.monday",
  TUESDAY: "settings.weekday.tuesday",
  WEDNESDAY: "settings.weekday.wednesday",
  THURSDAY: "settings.weekday.thursday",
  FRIDAY: "settings.weekday.friday",
  SATURDAY: "settings.weekday.saturday",
  SUNDAY: "settings.weekday.sunday",
};

/** @param {string} name DayOfWeek name */
function weekdayLabel(name) {
  return t(WEEKDAY_KEYS[name] ?? name);
}

/** @param {import('../lib/chompass-core/macro-plan.js').MacroPlan|null} plan */
function dayTypesSummary(plan) {
  if (!plan || !plan.enabled) return t("day_types.summary_off");
  const mode =
    plan.mode === "WEEKDAYS"
      ? t("day_types.mode_weekdays")
      : plan.mode === "CYCLE"
        ? t("day_types.mode_cycle")
        : t("day_types.mode_manual");
  return t("day_types.summary_format", { count: String(plan.profiles?.length ?? 0), mode });
}

const ACTIVITY_LEVELS = [
  { id: "sedentary", labelKey: "onboarding.activity.sedentary" },
  { id: "light", labelKey: "onboarding.activity.light" },
  { id: "moderate", labelKey: "onboarding.activity.moderate" },
  { id: "active", labelKey: "onboarding.activity.active" },
  { id: "very_active", labelKey: "onboarding.activity.very_active" },
  { id: "extra_active", labelKey: "onboarding.activity.extra_active" },
];
const ACCENTS = [
  { id: "system", labelKey: "settings.units.accent_system" },
  { id: "plum", labelKey: "settings.units.accent_plum" },
  { id: "peach", labelKey: "settings.units.accent_peach" },
  { id: "teal", labelKey: "settings.units.accent_teal" },
  { id: "blue", labelKey: "settings.units.accent_blue" },
  { id: "green", labelKey: "settings.units.accent_green" },
  { id: "purple", labelKey: "settings.units.accent_purple" },
  { id: "pink", labelKey: "settings.units.accent_pink" },
  { id: "orange", labelKey: "settings.units.accent_orange" },
  { id: "indigo", labelKey: "settings.units.accent_indigo" },
  { id: "neutral", labelKey: "settings.units.accent_neutral" },
];

const SPEECH_LANGS = [
  { id: "", labelKey: "settings.speech.browser_default" },
  { id: "en-US", label: "English (US)" },
  { id: "en-GB", label: "English (UK)" },
  { id: "de-DE", label: "Deutsch" },
  { id: "fr-FR", label: "Français" },
  { id: "es-ES", label: "Español" },
  { id: "it-IT", label: "Italiano" },
  { id: "nl-NL", label: "Nederlands" },
  { id: "pt-BR", label: "Português (BR)" },
  { id: "hi-IN", label: "हिन्दी" },
  { id: "ja-JP", label: "日本語" },
  { id: "zh-CN", label: "简体中文" },
  { id: "ko-KR", label: "한국어" },
  { id: "sv-SE", label: "Svenska" },
];
/** @typedef {{ id: string, label?: string, labelKey?: string }} SpeechLangOption */

const OPTIONAL_GOAL_FIELDS = Object.keys(DEFAULT_OPTIONAL_NUTRIENT_GOALS).map((key) => {
  const def = nutrientDef(key);
  return /** @type {[string, string]} */ ([key, def ? `${def.label} (${def.unit})` : key]);
});

/** Parent hash for nested settings pages (mirrors Android hub groups). */
/** "HH:MM" (or "HH:MM:SS") from an <input type=time> → pref patch, or {} when empty. */
function parseFastStartTime(raw) {
  const m = /^(\d{1,2}):(\d{2})/.exec(String(raw ?? ""));
  if (!m) return {};
  return {
    fastingStartHour: Math.min(23, Math.max(0, Number(m[1]))),
    fastingStartMinute: Math.min(59, Math.max(0, Number(m[2]))),
  };
}

const SETTINGS_PARENT = {
  personal: "#/settings",
  profile: "#/settings",
  goals: "#/settings",
  nutrients: "#/settings?section=goals",
  daytypes: "#/settings?section=goals",
  phases: "#/settings?section=goals",
  app: "#/settings",
  units: "#/settings?section=app",
  home: "#/settings?section=app",
  language: "#/settings?section=app",
  install: "#/settings?section=app",
  ai: "#/settings",
  speech: "#/settings?section=ai",
  data: "#/settings",
  sync: "#/settings?section=data",
  about: "#/settings",
};

/** Material icons for the hub rows (Android Icons.Outlined set). */
const ICONS = {
  person: `<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z"/></svg>`,
  equalizer: `<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M10 20h4V4h-4v16zm-6 0h4v-8H4v8zM16 9v11h4V9h-4z"/></svg>`,
  settings: `<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z"/></svg>`,
  smartToy: `<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M20 9V7c0-1.1-.9-2-2-2h-3c0-1.66-1.34-3-3-3S9 3.34 9 5H6c-1.1 0-2 .9-2 2v2c-1.66 0-3 1.34-3 3s1.34 3 3 3v4c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2v-4c1.66 0 3-1.34 3-3s-1.34-3-3-3zm-2 10H6V7h12v12zm-9-6c-.83 0-1.5-.67-1.5-1.5S8.17 10 9 10s1.5.67 1.5 1.5S9.83 13 9 13zm7.5-1.5c0 .83-.67 1.5-1.5 1.5s-1.5-.67-1.5-1.5.67-1.5 1.5-1.5 1.5.67 1.5 1.5zM8 15h8v2H8z"/></svg>`,
  folderOpen: `<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M20 6h-8l-2-2H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2zm0 12H4V8h16v10z"/></svg>`,
  info: `<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z"/></svg>`,
  chevron: chevronRight,
};

export class SettingsView extends HTMLElement {
  connectedCallback() {
    const params = new URLSearchParams(location.hash.split("?")[1] ?? "");
    this.section = params.get("section") || "hub";
    // Legacy alias: profile → personal (Android “Personal Info” group).
    if (this.section === "profile") this.section = "personal";
    this.render();
  }

  /** Android SettingsHubRow: icon bubble + label/summary + chevron. */
  hubRow(section, icon) {
    const key = `settings.hub.${section}`;
    const hintKey = `settings.hub.${section}_hint`;
    return `
      <a class="settings-hub__row" href="#/settings?section=${section}">
        <span class="settings-hub__icon">${icon}</span>
        <span class="settings-hub__text">
          <strong>${t(key)}</strong>
          <span>${t(hintKey)}</span>
        </span>
        <span class="settings-hub__chevron">${ICONS.chevron}</span>
      </a>`;
  }

  async render() {
    if (this.section === "hub") {
      this.innerHTML = `
        <h1 class="screen-title">${t("settings.title")}</h1>
        <div class="settings-hub">
          ${this.hubRow("personal", ICONS.person)}
          ${this.hubRow("goals", ICONS.equalizer)}
          ${this.hubRow("app", ICONS.settings)}
          ${this.hubRow("ai", ICONS.smartToy)}
          ${this.hubRow("data", ICONS.folderOpen)}
        </div>
        <div class="settings-hub">
          ${this.hubRow("about", ICONS.info)}
        </div>
        <p class="settings-android-note">${t("settings.android_note")}</p>`;
      return;
    }

    if (this.section === "personal") {
      await this.renderProfile();
      return;
    }
    if (this.section === "goals") {
      await this.renderGoals();
      return;
    }
    if (this.section === "nutrients") {
      await this.renderNutrients();
      return;
    }
    if (this.section === "daytypes") {
      await this.renderDayTypes();
      return;
    }
    if (this.section === "phases") {
      await this.renderGoalPhases();
      return;
    }
    if (this.section === "app") {
      this.renderApp();
      return;
    }
    if (this.section === "units") {
      await this.renderUnits();
      return;
    }
    if (this.section === "home") {
      await this.renderHome();
      return;
    }
    if (this.section === "language") {
      await this.renderLanguage();
      return;
    }
    if (this.section === "speech") {
      await this.renderSpeech();
      return;
    }
    if (this.section === "data") {
      await this.renderData();
      return;
    }
    if (this.section === "sync") {
      await this.renderSync();
      return;
    }
    if (this.section === "ai") {
      await this.renderAi();
      return;
    }
    if (this.section === "install") {
      await this.renderInstall();
      return;
    }
    if (this.section === "about") {
      await this.renderAbout();
      return;
    }
    this.section = "hub";
    this.render();
  }

  renderApp() {
    this.innerHTML = `
      ${subpageBar(t("settings.app.title"), { backHref: SETTINGS_PARENT.app })}
      <nav class="settings-nav" aria-label="${t("settings.app.title")}">
        <a href="#/settings?section=language">${t("settings.app.language")} <span>${t("settings.app.language_hint")}</span></a>
        <a href="#/settings?section=units">${t("settings.app.units")} <span>${t("settings.app.units_hint")}</span></a>
        <a href="#/settings?section=home">${t("settings.app.home")} <span>${t("settings.app.home_hint")}</span></a>
        <a href="#/settings?section=install">${t("settings.app.install")} <span>${t("settings.app.install_hint")}</span></a>
      </nav>`;
    bindSubpageBack(this, SETTINGS_PARENT.app);
  }

  async renderLanguage() {
    const p = await prefs.load();
    const current = p.uiLang || "";
    const options = [
      `<option value="" ${current === "" ? "selected" : ""}>${t("settings.language.auto")}</option>`,
      ...LOCALES.map(
        (l) =>
          `<option value="${l.id}" ${l.id === current ? "selected" : ""}>${l.nativeName} (${l.name})</option>`,
      ),
    ];
    this.innerHTML = `
      ${subpageBar(t("settings.language.title"), { backHref: SETTINGS_PARENT.language })}
      <form class="entry-form card" id="language-form">
        <div class="field">
          <label for="uiLang">${t("settings.language.label")}</label>
          <select id="uiLang" name="uiLang">${options.join("")}</select>
          <p class="field-hint">${t("settings.language.auto_hint")}</p>
        </div>
        <button type="submit" class="btn btn--primary">${t("action.save")}</button>
      </form>`;
    bindSubpageBack(this, SETTINGS_PARENT.language);
    this.querySelector("#language-form")?.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const fd = new FormData(/** @type {HTMLFormElement} */ (ev.target));
      await prefs.save({ uiLang: String(fd.get("uiLang") || "") });
      window.dispatchEvent(new Event("chompass-prefs-changed"));
    });
  }

  async loadProfile() {
    return (
      (await profileStore.load()) ?? {
        sex: "other",
        age: 30,
        heightCm: 170,
        weightKg: 70,
        bodyFatPercentage: null,
        activityLevel: "moderate",
        goal: "maintain",
        weeklyChangeKg: null,
        ketoMode: false,
        goalWeightKg: null,
        customCalories: null,
      }
    );
  }

  async renderProfile() {
    const p = await this.loadProfile();
    const appPrefs = await prefs.load();
    const heightLabel = appPrefs.heightUnit === "in" ? t("settings.personal.height_in") : t("settings.personal.height_cm");
    const weightLabel = appPrefs.weightUnit === "lb" ? t("settings.personal.weight_lb") : t("settings.personal.weight_kg");
    const heightVal = appPrefs.heightUnit === "in" ? (p.heightCm / 2.54).toFixed(1) : p.heightCm;
    const weightVal = appPrefs.weightUnit === "lb" ? (p.weightKg * 2.20462).toFixed(1) : p.weightKg;
    const energyUnit = energyUnitFromPrefs(appPrefs);

    this.innerHTML = `
      ${subpageBar(t("settings.hub.personal"), { backHref: SETTINGS_PARENT.personal })}
      <form class="entry-form card" id="profile-form">
        <div class="field-row field-row--2">
          <div class="field">
            <label for="sex">${t("settings.personal.sex")}</label>
            <select id="sex" name="sex">
              ${["male", "female", "other"].map((s) => `<option value="${s}" ${p.sex === s ? "selected" : ""}>${t(`onboarding.sex.${s}`)}</option>`).join("")}
            </select>
          </div>
          <div class="field">
            <label for="age">${t("settings.personal.age")}</label>
            <input id="age" name="age" type="number" min="1" value="${p.age}" />
          </div>
        </div>
        <div class="field-row">
          <div class="field">
            <label for="height">${heightLabel}</label>
            <input id="height" name="height" type="number" step="0.1" min="1" value="${heightVal}" />
          </div>
          <div class="field">
            <label for="weight">${weightLabel}</label>
            <input id="weight" name="weight" type="number" step="0.1" min="1" value="${weightVal}" />
          </div>
        <div class="field">
          <label for="bodyFatPercentage">${t("onboarding.body_fat.pct")}</label>
          <input id="bodyFatPercentage" name="bodyFatPercentage" type="number" step="0.1" min="0" max="100"
            value="${p.bodyFatPercentage != null ? p.bodyFatPercentage * 100 : ""}" />
        </div>
      </div>
      <div class="field-row">
        <div class="field">
          <label for="bodyFatMethod">${t("settings.personal.bf_method")}</label>
          <select id="bodyFatMethod" name="bodyFatMethod">
            <option value="" ${p.bodyFatMethod == null ? "selected" : ""}>${t("settings.personal.bf_method_none")}</option>
            ${Object.entries(BODY_FAT_METHODS)
              .map(([id, m]) => `<option value="${id}" ${p.bodyFatMethod === id ? "selected" : ""}>${BF_METHOD_LABELS[id]} (±${m.accuracyPoints} pp)</option>`)
              .join("")}
          </select>
        </div>
        <div class="field">
          <label for="bodyFatAccuracyPoints">${t("settings.personal.bf_accuracy")}</label>
          <input id="bodyFatAccuracyPoints" name="bodyFatAccuracyPoints" type="number" step="0.1" min="0.5" max="15"
            value="${p.bodyFatAccuracyPoints ?? ""}" placeholder="${t("settings.personal.bf_accuracy_default")}" />
        </div>
      </div>
      <label class="field" style="display:flex;gap:0.5rem;align-items:center;">
          <input type="checkbox" name="useBodyFatInBMR" ${p.useBodyFatInBMR !== false ? "checked" : ""} />
          ${t("settings.personal.use_bf_bmr")}
        </label>
        <div class="field">
          <label for="activityLevel">${t("settings.personal.activity")}</label>
          <select id="activityLevel" name="activityLevel">
            ${ACTIVITY_LEVELS.map((a) => `<option value="${a.id}" ${p.activityLevel === a.id ? "selected" : ""}>${t(a.labelKey)}</option>`).join("")}
          </select>
        </div>
        <button type="submit" class="btn btn--primary">${t("action.save")}</button>
      </form>
      <nav class="settings-nav" aria-label="${t("settings.nav_related")}">
        <a href="#/measurements">${t("settings.personal.measurements_link")} <span>${t("settings.personal.measurements_hint")}</span></a>
      </nav>`;
    this.querySelector("#profile-form")?.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const fd = new FormData(/** @type {HTMLFormElement} */ (ev.target));
      const height = Number(fd.get("height"));
      const weight = Number(fd.get("weight"));
      const bfRaw = fd.get("bodyFatPercentage");
      const methodRaw = String(fd.get("bodyFatMethod") || "");
      const accRaw = fd.get("bodyFatAccuracyPoints");
      await profileStore.save({
        ...p,
        sex: /** @type {any} */ (fd.get("sex")),
        age: Number(fd.get("age")),
        heightCm: appPrefs.heightUnit === "in" ? height * 2.54 : height,
        weightKg: appPrefs.weightUnit === "lb" ? weight / 2.20462 : weight,
        bodyFatPercentage: bfRaw ? Number(bfRaw) / 100 : null,
        bodyFatUpdatedAt: bfRaw ? new Date().toISOString() : null,
        bodyFatMethod: methodRaw in BODY_FAT_METHODS ? /** @type {any} */ (methodRaw) : null,
        // Empty = follow the method's known accuracy.
        bodyFatAccuracyPoints: accRaw ? Number(accRaw) : null,
        useBodyFatInBMR: fd.get("useBodyFatInBMR") === "on",
        activityLevel: /** @type {any} */ (fd.get("activityLevel")),
      });
      location.hash = SETTINGS_PARENT.personal;
    });
    bindSubpageBack(this, SETTINGS_PARENT.personal);
  }

  async renderGoals() {
    const p = await this.loadProfile();
    const targets = dailyTargets(p);
    const appPrefs = await prefs.load();
    const energyUnit = energyUnitFromPrefs(appPrefs);
    this.innerHTML = `
      ${subpageBar(t("settings.hub.goals"), { backHref: SETTINGS_PARENT.goals })}
      <form class="entry-form card" id="goals-form">
        <div class="field-row">
          <div class="field">
            <label for="goal">${t("settings.goals.goal")}</label>
            <select id="goal" name="goal">
              ${["lose", "maintain", "gain"].map((g) => `<option value="${g}" ${p.goal === g ? "selected" : ""}>${t(`onboarding.goal.${g}`)}</option>`).join("")}
            </select>
          </div>
          <div class="field">
            <label for="weeklyChangeKg">${t("settings.goals.pace")}</label>
            <input id="weeklyChangeKg" name="weeklyChangeKg" type="number" step="0.05" min="0" value="${p.weeklyChangeKg ?? ""}" placeholder="0.5" />
          </div>
          <div class="field">
            <label for="goalWeightKg">${t("settings.goals.goal_weight")}</label>
            <input id="goalWeightKg" name="goalWeightKg" type="number" step="0.1" min="0" value="${p.goalWeightKg ?? ""}" />
          </div>
        </div>
        <div class="field-row">
          <div class="field">
            <label for="ketoMode">${t("onboarding.step.diet")}</label>
            <select id="ketoMode" name="ketoMode">
              <option value="false" ${!p.ketoMode ? "selected" : ""}>${t("onboarding.diet.standard")}</option>
              <option value="true" ${p.ketoMode ? "selected" : ""}>${t("onboarding.diet.keto")}</option>
            </select>
          </div>
          <div class="field">
            <label for="customCalories">${t("settings.goals.custom_calories")}</label>
            <input id="customCalories" name="customCalories" type="number" min="0" max="${CALORIE_PARSER_CEILING_KCAL}" value="${p.customCalories ?? ""}" placeholder="${targets.calories}" />
          </div>
        </div>
        <p style="color:var(--muted);font-size:0.82rem;margin:0 0 0.5rem;">${t("settings.goals.formula_targets", { kcal: formatNumber(energyQuantity(targets.calories, energyUnit)), unit: energyUnitLabel(energyUnit), protein: Math.round(targets.proteinG), carbs: Math.round(targets.carbsG), fat: Math.round(targets.fatG) })}</p>
        ${(() => {
          const note = clampNoteText(p, targets, energyUnit);
          return note ? `<p style="color:var(--warning, #b45309);font-size:0.82rem;margin:0 0 0.5rem;">${note}</p>` : "";
        })()}
        <div class="field-row">
          <div class="field">
            <label for="proteinTargetMode">${t("settings.goals.protein_target")}</label>
            <select id="proteinTargetMode" name="proteinTargetMode">
              <option value="gramsPerDay" ${(p.proteinTargetMode || "gramsPerDay") === "gramsPerDay" ? "selected" : ""}>${t("settings.goals.protein_grams_per_day")}</option>
              <option value="gPerKgTotal" ${p.proteinTargetMode === "gPerKgTotal" ? "selected" : ""}>${t("settings.goals.protein_g_per_kg_total")}</option>
              <option value="gPerKgLbm" ${p.proteinTargetMode === "gPerKgLbm" ? "selected" : ""}>${t("settings.goals.protein_g_per_kg_lbm")}</option>
            </select>
          </div>
          <div class="field">
            <label for="proteinGramsPerKg">${t("settings.goals.protein_g_per_kg")}</label>
            <input id="proteinGramsPerKg" name="proteinGramsPerKg" type="number" min="0" step="0.1" value="${p.proteinGramsPerKg ?? ""}" placeholder="e.g. 2.0" />
          </div>
          <div class="field">
            <label for="customProtein">${t("settings.goals.custom_protein")}</label>
            <input id="customProtein" name="customProtein" type="number" min="0" value="${p.customProtein ?? ""}" placeholder="${Math.round(targets.proteinG)}" />
          </div>
        </div>
        <p style="color:var(--muted);font-size:0.82rem;margin:0 0 0.5rem;">${t("settings.goals.g_per_kg_hint")}</p>
        <div class="field-row">
          <div class="field">
            <label for="customCarbs">${t("settings.goals.custom_carbs")}</label>
            <input id="customCarbs" name="customCarbs" type="number" min="0" value="${p.customCarbs ?? ""}" placeholder="${Math.round(targets.carbsG)}" />
          </div>
          <div class="field">
            <label for="customFat">${t("settings.goals.custom_fat")}</label>
            <input id="customFat" name="customFat" type="number" min="0" value="${p.customFat ?? ""}" placeholder="${Math.round(targets.fatG)}" />
          </div>
        </div>
        <div class="field">
          <label for="calorieGaugeMode">${t("settings.home.calorie_gauge")}</label>
          <select id="calorieGaugeMode" name="calorieGaugeMode">
            <option value="static" ${appPrefs.calorieGaugeMode !== "add_active" ? "selected" : ""}>${t("settings.home.gauge_static")}</option>
            <option value="add_active" ${appPrefs.calorieGaugeMode === "add_active" ? "selected" : ""}>${t("settings.home.gauge_add_active")}</option>
          </select>
          <p class="nutrient-picker__hint">${t("settings.home.gauge_hint")}</p>
        </div>
        <div class="field">
          <label for="calorieGaugeFullCredit">${t("settings.goals.full_credit")}</label>
          <select id="calorieGaugeFullCredit" name="calorieGaugeFullCredit">
            <option value="false" ${appPrefs.calorieGaugeFullCredit !== true ? "selected" : ""}>${t("settings.toggle.off")}</option>
            <option value="true" ${appPrefs.calorieGaugeFullCredit === true ? "selected" : ""}>${t("settings.toggle.on")}</option>
          </select>
          <p class="nutrient-picker__hint">${t("settings.goals.full_credit_hint")}</p>
        </div>
        <button type="submit" class="btn btn--primary">${t("settings.goals.save")}</button>
        <button type="button" class="btn btn--ghost" id="clear-custom">${t("settings.goals.clear_custom")}</button>
      </form>
      <div class="card">
        <h2 class="chart-title">${t("settings.goals.calculated")}</h2>
        <p style="color:var(--muted);margin:0 0 0.6rem;font-size:0.85rem;">
          ${t("settings.goals.bmr_tdee", { bmr: formatNumber(energyQuantity(Math.round(bmr(p)), energyUnit)), tdee: formatNumber(energyQuantity(Math.round(tdee(p)), energyUnit)), unit: energyUnitLabel(energyUnit) })}
        </p>
        <div class="stat-badges">
          <div class="stat-badge"><strong>${targets.calories}</strong>${t("diary.calories")}</div>
          <div class="stat-badge" style="color:var(--protein)"><strong>${Math.round(targets.proteinG)} g</strong>${t("onboarding.plan.protein")}</div>
          <div class="stat-badge" style="color:var(--carbs)"><strong>${Math.round(targets.carbsG)} g</strong>${t("onboarding.plan.carbs")}</div>
          <div class="stat-badge" style="color:var(--fat)"><strong>${Math.round(targets.fatG)} g</strong>${t("onboarding.plan.fat")}</div>
        </div>
        <div class="btn-row" style="margin-top:0.9rem;">
          <button type="button" class="btn btn--primary" id="recalculate-goals">${t("settings.goals.recalculate")}</button>
        </div>
        <p id="recalc-status" role="status" aria-live="polite" style="color:var(--muted);font-size:0.85rem;margin:0.55rem 0 0;" hidden></p>
      </div>
      <nav class="settings-nav" aria-label="${t("settings.nav_related")}">
        <a href="#/settings?section=nutrients">${t("settings.nutrients.title")} <span>${t("settings.goals.nutrients_hint")}</span></a>
        ${!p.ketoMode ? `<a href="#/settings?section=daytypes">${escapeHtml(t("day_types.title"))} <span>${escapeHtml(dayTypesSummary(p.macroPlan))}</span></a>` : ""}
        ${!p.ketoMode ? `<a href="#/settings?section=phases">${escapeHtml(t("goal_phases.title"))} <span>${escapeHtml(t("goal_phases.hint"))}</span></a>` : ""}
      </nav>`;
    this.querySelector("#goals-form")?.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const fd = new FormData(/** @type {HTMLFormElement} */ (ev.target));
      const paceRaw = fd.get("weeklyChangeKg");
      const goalW = fd.get("goalWeightKg");
      const custom = fd.get("customCalories");
      const floor = safetyFloorKcal(p);
      if (custom && Number(custom) < floor) {
        const ok = await openConfirm({
          title: t("settings.goals.below_floor_title"),
          message: t("settings.goals.below_floor_message"),
          confirmLabel: t("onboarding.ai.skip_confirm"),
        });
        if (!ok) return;
      }
      const customProteinRaw = fd.get("customProtein");
      const customCarbsRaw = fd.get("customCarbs");
      const customFatRaw = fd.get("customFat");
      const proteinTargetModeRaw = String(fd.get("proteinTargetMode") || "gramsPerDay");
      const proteinTargetMode =
        proteinTargetModeRaw === "gPerKgTotal" || proteinTargetModeRaw === "gPerKgLbm"
          ? proteinTargetModeRaw
          : "gramsPerDay";
      const proteinGramsPerKgRaw = fd.get("proteinGramsPerKg");
      const proteinGramsPerKg =
        proteinGramsPerKgRaw !== null && String(proteinGramsPerKgRaw).trim() !== ""
          ? Number(proteinGramsPerKgRaw)
          : null;
      const customCalories = custom ? Number(custom) : null;
      const customProtein =
        proteinTargetMode === "gramsPerDay" && customProteinRaw ? Number(customProteinRaw) : null;
      const customCarbs = customCarbsRaw ? Number(customCarbsRaw) : null;
      const customFat = customFatRaw ? Number(customFatRaw) : null;
      const locks = locksFromFilledCustoms({
        customCalories,
        customProtein,
        customCarbs,
        customFat,
      });
      // Macro-balance write-path invariant (mirrors Android applyCaloriesEdit):
      // the stored macros must add up to the stored total. Rebalance against the
      // post-save inputs, then persist the balanced grams. With no custom field
      // entered the custom* stays null so live formula targets keep applying.
      const anyCustom =
        customCalories != null || customProtein != null || customCarbs != null || customFat != null;
      const ketoMode = fd.get("ketoMode") === "true";
      const baseCalories = customCalories ?? targets.calories;
      const fatFloorG = fatFloorGrams(p, baseCalories);
      const usesRateMode = proteinTargetMode !== "gramsPerDay";
      const proteinIn =
        customProtein ??
        (usesRateMode && proteinGramsPerKg != null
          ? Math.round(proteinGramsPerKg * proteinTargetBasisKg(p))
          : effectiveProteinG(p));
      const balanced = rebalanceGoalMacros(
        baseCalories,
        proteinIn,
        customCarbs ?? targets.carbsG,
        customFat ?? targets.fatG,
        ketoMode ? "keto" : "standard",
        locks.lockedMacros,
        fatFloorG,
      );
      await profileStore.save({
        ...p,
        goal: /** @type {any} */ (fd.get("goal")),
        weeklyChangeKg: paceRaw ? Number(paceRaw) : null,
        goalWeightKg: goalW ? Number(goalW) : null,
        ketoMode,
        // Keto transition (#60 Q4): a day-type plan pauses (data kept).
        macroPlan:
          ketoMode && p.macroPlan
            ? pausedForKeto(p.macroPlan)
            : p.macroPlan,
        customCalories: anyCustom ? baseCalories : null,
        customProtein: anyCustom && !usesRateMode ? balanced.protein : null,
        customCarbs: anyCustom ? balanced.carbs : null,
        customFat: anyCustom ? balanced.fat : null,
        proteinTargetMode,
        // Rate mode keeps its mode; the balanced grams re-enter as the per-kg
        // rate so the stored effective protein matches the balance.
        proteinGramsPerKg: usesRateMode
          ? anyCustom
            ? balanced.protein / proteinTargetBasisKg(p)
            : proteinGramsPerKg
          : null,
        caloriesLocked: locks.caloriesLocked,
        lockedMacros: locks.lockedMacros,
        // Provenance: a hand-entered target is manual; a plain form resubmit
        // keeps whatever wrote the current targets (formula/ai).
        goalSource: anyCustom ? "manual" : (p.goalSource ?? "unknown"),
      });
      // Gauge mode + full credit are app prefs, not profile fields, so the
      // profile save is separate. Guarded so a form without the fields never
      // writes null/undefined over the stored mode.
      /** @type {import('../lib/db.js').AppPrefs} */
      const gaugePatch = {};
      const gaugeRaw = fd.get("calorieGaugeMode");
      if (gaugeRaw === "static" || gaugeRaw === "add_active") {
        gaugePatch.calorieGaugeMode = gaugeRaw;
      }
      const fullCreditRaw = fd.get("calorieGaugeFullCredit");
      if (fullCreditRaw === "true" || fullCreditRaw === "false") {
        gaugePatch.calorieGaugeFullCredit = fullCreditRaw === "true";
      }
      if (Object.keys(gaugePatch).length) await prefs.save(gaugePatch);
      location.hash = SETTINGS_PARENT.goals;
    });
    this.querySelector("#clear-custom")?.addEventListener("click", async () => {
      await profileStore.save({
        ...p,
        customCalories: null,
        customProtein: null,
        customCarbs: null,
        customFat: null,
        proteinTargetMode: "gramsPerDay",
        proteinGramsPerKg: null,
        caloriesLocked: false,
        lockedMacros: [],
      });
      this.render();
    });
    this.querySelector("#recalculate-goals")?.addEventListener("click", () => this.onRecalculateGoals(p));
    bindSubpageBack(this, SETTINGS_PARENT.goals);
  }

  /**
   * Mirrors Android Settings Recalculate Goals: AI when a key is configured,
   * otherwise clear custom calories so formula targets apply.
   * @param {import('../lib/chompass-core/models.js').UserProfile} profile
   */
  async onRecalculateGoals(profile) {
    const aiClient = await resolveGoalsAiClient();
    const ok = await openConfirm({
      title: t("settings.goals.recalculate_title"),
      message: aiClient
        ? t("settings.goals.recalculate_ai_message")
        : t("settings.goals.recalculate_formula_message"),
      confirmLabel: t("settings.goals.recalculate_confirm"),
    });
    if (!ok) return;

    const btn = /** @type {HTMLButtonElement | null} */ (this.querySelector("#recalculate-goals"));
    const status = /** @type {HTMLElement | null} */ (this.querySelector("#recalc-status"));
    if (btn) btn.disabled = true;
    if (status) {
      status.hidden = false;
      status.textContent = aiClient ? t("settings.goals.recalculating_ai") : t("settings.goals.resetting_formula");
    }

    try {
      if (!aiClient) {
        await profileStore.save(applyingFormulaGoals(profile));
        this.render();
        const after = /** @type {HTMLElement | null} */ (this.querySelector("#recalc-status"));
        if (after) {
          after.hidden = false;
          after.textContent = t("settings.goals.reset_done");
        }
        return;
      }

      const appPrefs = await prefs.load();
      const energyUnit = energyUnitFromPrefs(appPrefs);
      const [foods, weightEntries] = await Promise.all([foodEntries.all(), weights.all()]);
      const untracked = await untrackedDays.all();
      const forecast = computeWeightForecast({ weights: weightEntries, foods: eaten(foods), profile, untrackedDates: untracked.map((r) => r.date) });
      const result = await calculateGoalsWithAi({
        providerId: aiClient.providerId,
        config: aiClient.config,
        profile,
        forecast,
        heightMetric: appPrefs.heightUnit !== "in",
        weightMetric: appPrefs.weightUnit !== "lb",
      });
      await profileStore.save(applyingAiGoalsToPlan(profile, result, applyingAiGoals));
      await refreshGoalJournal().catch(() => null);
      const reason = result.reason ? ` ${result.reason}` : "";
      this.render();
      const after = /** @type {HTMLElement | null} */ (this.querySelector("#recalc-status"));
      if (after) {
        after.hidden = false;
        after.textContent = t("settings.goals.updated_format", { kcal: formatNumber(energyQuantity(result.calories, energyUnit)), unit: energyUnitLabel(energyUnit), reason });
      }
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      if (status) {
        status.hidden = false;
        status.textContent = t("settings.goals.recalc_failed", { msg });
      }
      if (btn) btn.disabled = false;
    }
  }

  /**
   * Day types editor (#60, PWA mirror of Android DayTypesSettingsScreen):
   * profiles + schedule + overrides, every mutation saved immediately through
   * the pure write path (macro-plan-edit) and followed by a journal refresh.
   */
  async renderDayTypes() {
    const rr = captureRerender(this);
    const p = await this.loadProfile();
    const plan = p.macroPlan ?? null;
    const profiles = plan?.profiles ?? [];
    const today = todayIso();
    const base = dailyTargets(p);
    const floor = safetyFloorKcal(p);
    const appPrefs = await prefs.load();
    const energyUnit = energyUnitFromPrefs(appPrefs);
    const enabled = plan?.enabled === true;
    const countOk = profiles.length >= MIN_PROFILES && profiles.length <= MAX_PROFILES;
    const editingId = this._editingProfileId ?? null; // "new" | profile id | null
    const editing = editingId === "new" ? null : profiles.find((x) => x.id === editingId) ?? null;

    /** Persist a mutated plan + refresh the goal journal (write trigger 1). */
    const savePlan = async (nextPlan) => {
      const safe = p.ketoMode ? pausedForKeto(nextPlan) : nextPlan;
      await profileStore.save({ ...p, macroPlan: safe });
      await refreshGoalJournal().catch(() => null);
      this.render();
    };

    const profileOptions = (selected, includeEmpty, emptyLabel) =>
      `${includeEmpty ? `<option value="" ${!selected ? "selected" : ""}>${escapeHtml(emptyLabel)}</option>` : ""}${profiles
        .map((x) => `<option value="${escapeHtml(x.id)}" ${selected === x.id ? "selected" : ""}>${escapeHtml(x.name)}</option>`)
        .join("")}`;

    const pattern = plan?.cyclePattern ?? [];
    const assignments = Object.entries(plan?.dayAssignments ?? {}).sort(([a], [b]) => a.localeCompare(b));
    const preview = Array.from({ length: 7 }, (_, i) => {
      const iso = shiftDate(today, i);
      const r = resolveDay(plan, base, iso);
      return { iso, r };
    });

    this.innerHTML = `
      ${subpageBar(t("day_types.title"), { backHref: SETTINGS_PARENT.daytypes })}
      ${p.ketoMode ? `<div class="card"><p style="margin:0;color:var(--muted);font-size:0.88rem;">${escapeHtml(t("day_types.keto_paused"))}</p></div>` : ""}
      <div class="card">
        <div class="field" style="display:flex;align-items:center;gap:0.6rem;">
          <label for="dt-enabled" style="margin:0;">${escapeHtml(t("day_types.master_toggle"))}</label>
          <select id="dt-enabled" style="max-width:110px;" ${countOk ? "" : "disabled"}>
            <option value="false" ${!enabled ? "selected" : ""}>${t("settings.toggle.off")}</option>
            <option value="true" ${enabled ? "selected" : ""}>${t("settings.toggle.on")}</option>
          </select>
        </div>
        ${countOk ? "" : `<p class="field-hint">${escapeHtml(t("day_types.need_profiles", { min: String(MIN_PROFILES), max: String(MAX_PROFILES) }))}</p>`}
      </div>

      <div class="card">
        <h2 class="chart-title">${escapeHtml(t("day_types.profiles"))}</h2>
        ${profiles.length === 0 ? `<p style="color:var(--muted);font-size:0.85rem;margin:0;">${escapeHtml(t("day_types.no_profiles"))}</p>` : ""}
        ${profiles
          .map(
            (x, i) => `
          <div class="day-type-row">
            <div class="day-type-row__text">
              <strong>${escapeHtml(x.name)}</strong>
              <span class="day-type-row__sub">${formatEnergy(x.calories, energyUnit)} · ${x.proteinG}P / ${x.carbsG}C / ${x.fatG}F${x.calories <= floor ? ` · ${escapeHtml(t("day_types.at_floor"))}` : ""}</span>
            </div>
            <div class="day-type-row__actions">
              <button type="button" class="chip" data-dt-up="${x.id}" ${i === 0 ? "disabled" : ""} aria-label="${t("settings.daytype.move_up")}">↑</button>
              <button type="button" class="chip" data-dt-down="${x.id}" ${i === profiles.length - 1 ? "disabled" : ""} aria-label="${t("settings.daytype.move_down")}">↓</button>
              <button type="button" class="chip" data-dt-edit="${x.id}">${escapeHtml(t("day_types.edit"))}</button>
              <button type="button" class="chip" data-dt-del="${x.id}">${escapeHtml(t("day_types.delete"))}</button>
            </div>
          </div>`,
          )
          .join("")}
        ${profiles.length < MAX_PROFILES ? `<button type="button" class="btn btn--ghost" data-dt-add>${escapeHtml(t("day_types.add_profile"))}</button>` : ""}
      </div>

      ${editingId ? `
      <form class="entry-form card" id="dt-profile-form">
        <h2 class="chart-title">${escapeHtml(editingId === "new" ? t("day_types.add_profile") : t("day_types.edit_profile"))}</h2>
        <div class="field">
          <label for="dt-name">${escapeHtml(t("day_types.name"))}</label>
          <input id="dt-name" name="name" type="text" maxlength="40" value="${escapeHtml(editing?.name ?? "")}" required />
        </div>
        <div class="field-row field-row--2">
          <div class="field"><label for="dt-kcal">${escapeHtml(t("day_types.calories", { unit: energyUnitLabel(energyUnit) }))}</label><input id="dt-kcal" name="calories" type="number" min="${energyQuantity(1200, energyUnit)}" max="${energyQuantity(6000, energyUnit)}" step="${energyUnit === "kj" ? "any" : "10"}" value="${energyQuantity(editing?.calories ?? base.calories, energyUnit)}" required /></div>
          <div class="field"><label for="dt-protein">${escapeHtml(t("day_types.protein_g"))}</label><input id="dt-protein" name="proteinG" type="number" min="0" max="500" value="${editing?.proteinG ?? base.proteinG}" required /></div>
          <div class="field"><label for="dt-carbs">${escapeHtml(t("day_types.carbs_g"))}</label><input id="dt-carbs" name="carbsG" type="number" min="0" max="1200" value="${editing?.carbsG ?? base.carbsG}" required /></div>
          <div class="field"><label for="dt-fat">${escapeHtml(t("day_types.fat_g"))}</label><input id="dt-fat" name="fatG" type="number" min="0" max="400" value="${editing?.fatG ?? base.fatG}" required /></div>
        </div>
        <p class="field-hint">${escapeHtml(t("day_types.floor_hint", { floor: formatNumber(energyQuantity(floor, energyUnit)), unit: energyUnitLabel(energyUnit) }))}</p>
        <div class="btn-row">
          <button type="submit" class="btn btn--primary">${escapeHtml(t("day_types.save_profile"))}</button>
          <button type="button" class="btn btn--ghost" id="dt-copy-current">${escapeHtml(t("day_types.copy_current"))}</button>
          <button type="button" class="btn btn--ghost" id="dt-cancel">${escapeHtml(t("action.cancel"))}</button>
        </div>
      </form>` : ""}

      ${profiles.length >= MIN_PROFILES ? `
      <div class="card">
        <h2 class="chart-title">${escapeHtml(t("day_types.schedule"))}</h2>
        <div class="field">
          <label for="dt-mode">${escapeHtml(t("day_types.mode"))}</label>
          <select id="dt-mode">
            <option value="MANUAL" ${plan?.mode !== "WEEKDAYS" && plan?.mode !== "CYCLE" ? "selected" : ""}>${escapeHtml(t("day_types.mode_manual"))}</option>
            <option value="WEEKDAYS" ${plan?.mode === "WEEKDAYS" ? "selected" : ""}>${escapeHtml(t("day_types.mode_weekdays"))}</option>
            <option value="CYCLE" ${plan?.mode === "CYCLE" ? "selected" : ""}>${escapeHtml(t("day_types.mode_cycle"))}</option>
          </select>
        </div>
        <div class="field">
          <label for="dt-default">${escapeHtml(t("day_types.default"))}</label>
          <select id="dt-default">${profileOptions(plan?.defaultProfileId ?? null, false, "")}</select>
        </div>
        ${plan?.mode === "WEEKDAYS"
          ? WEEKDAY_ORDER.map(
              (day) => `
          <div class="field">
            <label for="dt-wd-${day}">${weekdayLabel(day)}</label>
            <select id="dt-wd-${day}" data-dt-weekday="${day}">${profileOptions(plan?.weekdayProfileIds?.[day] ?? null, true, t("day_types.follow_default"))}</select>
          </div>`,
            ).join("")
          : ""}
        ${plan?.mode === "CYCLE"
          ? `
          <div class="field">
            <label for="dt-pattern-add">${escapeHtml(t("day_types.pattern"))}</label>
            <div class="btn-row" style="align-items:center;">
              <select id="dt-pattern-add">${profileOptions(null, false, "")}</select>
              <button type="button" class="btn btn--ghost" id="dt-pattern-append">${escapeHtml(t("day_types.pattern_add"))}</button>
              <button type="button" class="btn btn--ghost" id="dt-restart">${escapeHtml(t("day_types.restart"))}</button>
            </div>
            <div class="day-type-pattern">
              ${pattern.map((id, i) => {
                const x = profiles.find((y) => y.id === id);
                return `<button type="button" class="chip" data-dt-pattern-remove="${i}" title="${escapeHtml(t("day_types.remove"))}">${i + 1}. ${escapeHtml(x?.name ?? "?")} ×</button>`;
              }).join("")}
            </div>
            ${plan.cycleAnchorDay ? `<p class="field-hint">${escapeHtml(t("day_types.anchor_hint", { date: plan.cycleAnchorDay }))}</p>` : ""}
          </div>`
          : ""}
      </div>

      <div class="card">
        <h2 class="chart-title">${escapeHtml(t("day_types.overrides"))}</h2>
        <div class="field-row field-row--2" style="align-items:flex-end;">
          <div class="field"><label for="dt-ov-date">${escapeHtml(t("day_types.date"))}</label><input id="dt-ov-date" type="date" value="${today}" /></div>
          <div class="field"><label for="dt-ov-profile">${escapeHtml(t("day_types.day_type"))}</label><select id="dt-ov-profile">${profileOptions(null, false, "")}</select></div>
        </div>
        <button type="button" class="btn btn--ghost" id="dt-ov-add">${escapeHtml(t("day_types.override_add"))}</button>
        ${assignments.length ? `
          <div style="margin-top:0.6rem;">
          ${assignments
            .map(
              ([date, id]) => {
                const x = profiles.find((y) => y.id === id);
                return `<div class="day-type-row"><div class="day-type-row__text"><strong>${escapeHtml(date)}</strong><span class="day-type-row__sub">${escapeHtml(x?.name ?? "?")}</span></div><div class="day-type-row__actions"><button type="button" class="chip" data-dt-ov-remove="${date}">${escapeHtml(t("day_types.remove"))}</button></div></div>`;
              },
            )
            .join("")}
          </div>` : ""}
      </div>

      <div class="card">
        <h2 class="chart-title">${escapeHtml(t("day_types.preview"))}</h2>
        ${preview
          .map(
            ({ iso, r }) => `
          <div class="day-type-row">
            <div class="day-type-row__text"><strong>${escapeHtml(iso)}${iso === today ? ` · ${escapeHtml(t("day_types.today"))}` : ""}</strong></div>
            <div class="day-type-row__actions"><span class="day-type-row__sub">${escapeHtml(r.profileName ?? t("day_types.base"))} · ${formatEnergy(r.targets.calories, energyUnit)}</span></div>
          </div>`,
          )
          .join("")}
      </div>` : ""}

      <nav class="settings-nav" aria-label="${t("settings.nav_related")}">
        <a href="#/settings?section=phases">${escapeHtml(t("goal_phases.title"))} <span>${escapeHtml(t("goal_phases.hint"))}</span></a>
      </nav>
    `;

    // -- bindings --------------------------------------------------------------
    this.querySelector("#dt-enabled")?.addEventListener("change", async (ev) => {
      const on = /** @type {HTMLSelectElement} */ (ev.target).value === "true";
      await savePlan(setPlanEnabled(plan, on, today));
    });
    this.querySelector("[data-dt-add]")?.addEventListener("click", () => {
      this._editingProfileId = "new";
      this.render();
    });
    this.querySelectorAll("[data-dt-edit]").forEach((btn) => {
      btn.addEventListener("click", () => {
        this._editingProfileId = btn.getAttribute("data-dt-edit");
        this.render();
      });
    });
    this.querySelector("#dt-cancel")?.addEventListener("click", () => {
      this._editingProfileId = null;
      this.render();
    });
    this.querySelector("#dt-copy-current")?.addEventListener("click", () => {
      const set = (id, v) => {
        const el = /** @type {HTMLInputElement|null} */ (this.querySelector(id));
        if (el) el.value = String(Math.round(v));
      };
      set("#dt-kcal", energyQuantity(base.calories, energyUnit));
      set("#dt-protein", base.proteinG);
      set("#dt-carbs", base.carbsG);
      set("#dt-fat", base.fatG);
    });
    this.querySelector("#dt-profile-form")?.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const fd = new FormData(/** @type {HTMLFormElement} */ (ev.target));
      const name = String(fd.get("name") ?? "").trim();
      if (!name) return;
      const clash = profiles.some((x) => x.name.toLowerCase() === name.toLowerCase() && x.id !== editing?.id);
      if (clash) {
        await openConfirm({ title: t("day_types.duplicate_name"), message: t("day_types.duplicate_name_hint"), confirmLabel: t("action.ok") });
        return;
      }
      const id = editing?.id ?? crypto.randomUUID();
      const next = upsertProfile(
        plan,
        {
          id,
          name,
          calories: energyToKcal(Number(fd.get("calories")), energyUnit),
          proteinG: Number(fd.get("proteinG")),
          carbsG: Number(fd.get("carbsG")),
          fatG: Number(fd.get("fatG")),
        },
        p,
        today,
      );
      this._editingProfileId = null;
      await savePlan(next);
    });
    this.querySelectorAll("[data-dt-del]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const id = btn.getAttribute("data-dt-del");
        const x = profiles.find((y) => y.id === id);
        const ok = await openConfirm({
          title: t("day_types.delete"),
          message: t("day_types.delete_hint", { name: x?.name ?? "" }),
          confirmLabel: t("day_types.delete"),
          danger: true,
        });
        if (!ok) return;
        await savePlan(deleteProfile(plan, id, null, today));
      });
    });
    this.querySelectorAll("[data-dt-up], [data-dt-down]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const id = btn.getAttribute("data-dt-up") ?? btn.getAttribute("data-dt-down");
        const ids = profiles.map((x) => x.id);
        const i = ids.indexOf(id);
        const j = btn.hasAttribute("data-dt-up") ? i - 1 : i + 1;
        if (i < 0 || j < 0 || j >= ids.length) return;
        [ids[i], ids[j]] = [ids[j], ids[i]];
        await savePlan(reorderProfiles(plan, ids));
      });
    });
    this.querySelector("#dt-mode")?.addEventListener("change", async (ev) => {
      const mode = /** @type {"MANUAL"|"WEEKDAYS"|"CYCLE"} */ (/** @type {HTMLSelectElement} */ (ev.target).value);
      await savePlan(setPlanMode(plan, mode, today));
    });
    this.querySelector("#dt-default")?.addEventListener("change", async (ev) => {
      const v = /** @type {HTMLSelectElement} */ (ev.target).value;
      await savePlan(setDefaultProfile(plan, v || null));
    });
    this.querySelectorAll("[data-dt-weekday]").forEach((sel) => {
      sel.addEventListener("change", async () => {
        await savePlan(
          setWeekdayProfile(plan, sel.getAttribute("data-dt-weekday"), /** @type {HTMLSelectElement} */ (sel).value || null),
        );
      });
    });
    this.querySelector("#dt-pattern-append")?.addEventListener("click", async () => {
      const v = /** @type {HTMLSelectElement|null} */ (this.querySelector("#dt-pattern-add"))?.value;
      if (!v || pattern.length >= MAX_PROFILES) return;
      await savePlan(setCyclePattern(plan, [...pattern, v]));
    });
    this.querySelectorAll("[data-dt-pattern-remove]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const i = Number(btn.getAttribute("data-dt-pattern-remove"));
        await savePlan(setCyclePattern(plan, pattern.filter((_, idx) => idx !== i)));
      });
    });
    this.querySelector("#dt-restart")?.addEventListener("click", async () => {
      await savePlan(restartCycle(plan, today));
    });
    this.querySelector("#dt-ov-add")?.addEventListener("click", async () => {
      const date = /** @type {HTMLInputElement|null} */ (this.querySelector("#dt-ov-date"))?.value;
      const id = /** @type {HTMLSelectElement|null} */ (this.querySelector("#dt-ov-profile"))?.value;
      if (!date || !id) return;
      await savePlan(setDayAssignment(plan, date, id));
    });
    this.querySelectorAll("[data-dt-ov-remove]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        await savePlan(setDayAssignment(plan, btn.getAttribute("data-dt-ov-remove"), null));
      });
    });
    bindSubpageBack(this, SETTINGS_PARENT.daytypes);
    rr.restore();
  }

  /**
   * Goal phases editor (Progress v2, PWA mirror of Android GoalPhasesScreen):
   * dated cut/maintain/bulk windows applied through the day-type mechanics.
   * Every write funnels through the pure goal-phase-edit path and is followed
   * by a journal refresh, exactly like the day types editor. Hidden in keto
   * (the plan is paused there, same gate as day types).
   */
  async renderGoalPhases() {
    const rr = captureRerender(this);
    const p = await this.loadProfile();
    const phases = p.goalPhases ?? [];
    const today = todayIso();
    const base = dailyTargets(p);
    const floor = safetyFloorKcal(p);
    const appPrefs = await prefs.load();
    const energyUnit = energyUnitFromPrefs(appPrefs);
    const editingId = this._editingPhaseId ?? null; // "new" | phase id | null
    const editing = editingId === "new" ? null : phases.find((x) => x.id === editingId) ?? null;
    const INTENT_KEYS = { CUT: "goal_phases.intent_cut", MAINTAIN: "goal_phases.intent_maintain", BULK: "goal_phases.intent_bulk" };
    const ERROR_KEYS = {
      BLANK_NAME: "goal_phases.error_blank_name",
      BAD_RANGE: "goal_phases.error_bad_range",
      NO_PROFILE_SLOT: "goal_phases.error_no_slot",
    };

    /** Persist a mutated profile + refresh the goal journal (write trigger 1). */
    const saveProfile = async (next) => {
      this._editingPhaseId = null;
      await profileStore.save(next);
      await refreshGoalJournal().catch(() => null);
      this.render();
    };

    // Per-phase adherence lines (avg Δ kcal/day · net over the window), the
    // same rollup Android's phases screen shows.
    const [entries, journal, untrackedRows] = await Promise.all([
      foodEntries.all(),
      goalJournal.all(),
      untrackedDays.all(),
    ]);
    const untracked = new Set(untrackedRows.map((r) => r.date));
    const intakeByDay = /** @type {Record<string, number>} */ ({});
    for (const e of eaten(entries)) intakeByDay[e.date] = (intakeByDay[e.date] ?? 0) + e.calories;
    const plan = p.macroPlan ?? null;
    const signedEnergy = (v) =>
      `${v > 0 ? "+" : ""}${formatNumber(energyQuantity(v, energyUnit), { maximumFractionDigits: 0 })} ${energyUnitLabel(energyUnit)}`;
    const adherenceLine = (x) => {
      const r = phaseAdherence(x, intakeByDay, journal, plan, base, untracked, today);
      if (r.avgDelta == null) return t("goal_phases.overlap_days", { count: String(r.overlapDays) });
      return `${t("goal_phases.adherence_format", { delta: signedEnergy(r.avgDelta), net: signedEnergy(r.netKcal ?? 0) })} · ${t("goal_phases.overlap_days", { count: String(r.overlapDays) })}`;
    };

    this.innerHTML = `
      ${subpageBar(t("goal_phases.title"), { backHref: SETTINGS_PARENT.phases })}
      ${p.ketoMode ? `
      <div class="card">
        <p style="margin:0;color:var(--muted);font-size:0.88rem;">${escapeHtml(t("day_types.keto_paused"))}</p>
      </div>` : `
      <div class="card">
        <p style="margin:0 0 0.6rem;color:var(--muted);font-size:0.88rem;">${escapeHtml(t("goal_phases.intro"))}</p>
        ${phases.length === 0 ? `<p style="color:var(--muted);font-size:0.85rem;margin:0;">${escapeHtml(t("goal_phases.none"))}</p>` : ""}
        ${phases
          .map(
            (x) => `
          <div class="day-type-row">
            <div class="day-type-row__text">
              <strong>${escapeHtml(x.name)}</strong>
              <span class="day-type-row__sub">${escapeHtml(t(INTENT_KEYS[x.intent] ?? x.intent))} · ${escapeHtml(x.startDate)} – ${escapeHtml(x.endDate)} · ${formatEnergy(x.calories, energyUnit)}</span>
              <span class="day-type-row__sub">${escapeHtml(adherenceLine(x))}</span>
            </div>
            <div class="day-type-row__actions">
              <button type="button" class="chip" data-gp-edit="${escapeAttr(x.id)}">${escapeHtml(t("goal_phases.edit"))}</button>
              <button type="button" class="chip" data-gp-del="${escapeAttr(x.id)}">${escapeHtml(t("goal_phases.delete"))}</button>
            </div>
          </div>`,
          )
          .join("")}
        <button type="button" class="btn btn--ghost" data-gp-add>${escapeHtml(t("goal_phases.add"))}</button>
      </div>

      ${editingId ? `
      <form class="entry-form card" id="gp-phase-form">
        <h2 class="chart-title">${escapeHtml(editingId === "new" ? t("goal_phases.add") : t("goal_phases.edit"))}</h2>
        <div class="field">
          <label for="gp-name">${escapeHtml(t("day_types.name"))}</label>
          <input id="gp-name" name="name" type="text" maxlength="32" value="${escapeAttr(editing?.name ?? "")}" placeholder="${escapeAttr(t("goal_phases.name_placeholder"))}" required />
        </div>
        <div class="field-row field-row--2">
          <div class="field">
            <label for="gp-intent">${escapeHtml(t("goal_phases.intent"))}</label>
            <select id="gp-intent" name="intent">
              ${["CUT", "MAINTAIN", "BULK"].map((id) => `<option value="${id}" ${(editing?.intent ?? "CUT") === id ? "selected" : ""}>${escapeHtml(t(INTENT_KEYS[id]))}</option>`).join("")}
            </select>
          </div>
          <div class="field"><label for="gp-start">${escapeHtml(t("goal_phases.start"))}</label><input id="gp-start" name="startDate" type="date" value="${editing?.startDate ?? today}" required /></div>
          <div class="field"><label for="gp-end">${escapeHtml(t("goal_phases.end"))}</label><input id="gp-end" name="endDate" type="date" value="${editing?.endDate ?? shiftDate(today, 13)}" required /></div>
        </div>
        <p class="field-hint">${escapeHtml(t("goal_phases.range_clip_hint", { days: String(MAX_SPAN_DAYS) }))}</p>
        <div class="field-row field-row--2">
          <div class="field"><label for="gp-kcal">${escapeHtml(t("day_types.calories", { unit: energyUnitLabel(energyUnit) }))}</label><input id="gp-kcal" name="calories" type="number" min="${energyQuantity(1200, energyUnit)}" max="${energyQuantity(6000, energyUnit)}" step="${energyUnit === "kj" ? "any" : "10"}" value="${energyQuantity(editing?.calories ?? base.calories, energyUnit)}" required /></div>
          <div class="field"><label for="gp-protein">${escapeHtml(t("day_types.protein_g"))}</label><input id="gp-protein" name="proteinG" type="number" min="0" max="500" value="${editing?.proteinG ?? base.proteinG}" required /></div>
          <div class="field"><label for="gp-carbs">${escapeHtml(t("day_types.carbs_g"))}</label><input id="gp-carbs" name="carbsG" type="number" min="0" max="1200" value="${editing?.carbsG ?? base.carbsG}" required /></div>
          <div class="field"><label for="gp-fat">${escapeHtml(t("day_types.fat_g"))}</label><input id="gp-fat" name="fatG" type="number" min="0" max="400" value="${editing?.fatG ?? base.fatG}" required /></div>
        </div>
        <p class="field-hint">${escapeHtml(t("day_types.floor_hint", { floor: formatNumber(energyQuantity(floor, energyUnit)), unit: energyUnitLabel(energyUnit) }))}</p>
        <p id="gp-error" role="alert" style="color:var(--danger,#b3261e);font-size:0.85rem;margin:0;" hidden></p>
        <div class="btn-row">
          <button type="submit" class="btn btn--primary">${escapeHtml(t("action.save"))}</button>
          <button type="button" class="btn btn--ghost" id="gp-cancel">${escapeHtml(t("action.cancel"))}</button>
        </div>
      </form>` : ""}
    `}`;

    // -- bindings --------------------------------------------------------------
    this.querySelector("[data-gp-add]")?.addEventListener("click", () => {
      this._editingPhaseId = "new";
      this.render();
    });
    this.querySelectorAll("[data-gp-edit]").forEach((btn) => {
      btn.addEventListener("click", () => {
        this._editingPhaseId = btn.getAttribute("data-gp-edit");
        this.render();
      });
    });
    this.querySelector("#gp-cancel")?.addEventListener("click", () => {
      this._editingPhaseId = null;
      this.render();
    });
    this.querySelector("#gp-phase-form")?.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const fd = new FormData(/** @type {HTMLFormElement} */ (ev.target));
      const name = String(fd.get("name") ?? "").trim();
      if (!name) return;
      const draft = {
        id: editing?.id ?? crypto.randomUUID(),
        name,
        intent: /** @type {"CUT"|"MAINTAIN"|"BULK"} */ (String(fd.get("intent") ?? "CUT")),
        startDate: String(fd.get("startDate") ?? ""),
        endDate: String(fd.get("endDate") ?? ""),
        calories: energyToKcal(Number(fd.get("calories")), energyUnit),
        proteinG: Number(fd.get("proteinG")),
        carbsG: Number(fd.get("carbsG")),
        fatG: Number(fd.get("fatG")),
        profileId: editing?.profileId ?? null,
        createdAtMillis: editing?.createdAtMillis ?? 0,
      };
      const error = validatePhase(p, draft);
      if (error) {
        const el = /** @type {HTMLElement|null} */ (this.querySelector("#gp-error"));
        if (el) {
          el.textContent =
            error === "TOO_LONG"
              ? t("goal_phases.error_too_long", { days: String(MAX_SPAN_DAYS) })
              : t(ERROR_KEYS[error] ?? error);
          el.hidden = false;
        }
        return;
      }
      await saveProfile(applyPhase(p, draft, today));
    });
    this.querySelectorAll("[data-gp-del]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const id = btn.getAttribute("data-gp-del");
        const x = phases.find((y) => y.id === id);
        const ok = await openConfirm({
          title: t("goal_phases.delete_title", { name: x?.name ?? "" }),
          message: t("goal_phases.delete_message"),
          confirmLabel: t("goal_phases.delete"),
          danger: true,
        });
        if (!ok) return;
        await saveProfile(removePhase(p, id, today));
      });
    });
    bindSubpageBack(this, SETTINGS_PARENT.phases);
    rr.restore();
  }

  async renderUnits() {
    const [p, waterLogs, nicotineLogs, caffeineLogs] = await Promise.all([
      prefs.load(),
      water.all(),
      nicotine.all(),
      caffeine.all(),
    ]);
    const hiddenTrackers = new Set(p.progressHiddenTrackedItems ?? []);
    const trackerToggles = [
      { id: "water", label: t("diary.water"), available: p.showWater === true || waterLogs.length > 0 },
      { id: "nicotine", label: t("diary.nicotine"), available: p.showNicotine === true || nicotineLogs.length > 0 },
      { id: "caffeine", label: t("diary.caffeine"), available: p.showCaffeine === true || caffeineLogs.length > 0 },
    ].filter((toggle) => toggle.available);
    this.innerHTML = `
      ${subpageBar(t("settings.app.units"), { backHref: SETTINGS_PARENT.units })}
      <form class="entry-form card" id="units-form">
        <div class="field-row">
          <div class="field">
            <label for="weightUnit">${t("progress.weight")}</label>
            <select id="weightUnit" name="weightUnit">
              <option value="kg" ${p.weightUnit === "kg" ? "selected" : ""}>kg</option>
              <option value="lb" ${p.weightUnit === "lb" ? "selected" : ""}>lb</option>
            </select>
          </div>
          <div class="field">
            <label for="heightUnit">${t("settings.units.height")}</label>
            <select id="heightUnit" name="heightUnit">
              <option value="cm" ${p.heightUnit === "cm" ? "selected" : ""}>cm</option>
              <option value="in" ${p.heightUnit === "in" ? "selected" : ""}>in</option>
            </select>
          </div>
          <div class="field">
            <label for="energyUnit">${t("settings.units.energy")}</label>
            <select id="energyUnit" name="energyUnit">
              <option value="kcal" ${energyUnitFromPrefs(p) === "kcal" ? "selected" : ""}>kcal</option>
              <option value="kj" ${energyUnitFromPrefs(p) === "kj" ? "selected" : ""}>kJ</option>
            </select>
          </div>
        </div>
        <div class="field">
          <label for="theme">${t("settings.units.theme")}</label>
          <select id="theme" name="theme">
            ${[["system", "settings.units.theme_system"], ["light", "settings.units.theme_light"], ["dark", "settings.units.theme_dark"]].map(([id, key]) => `<option value="${id}" ${p.theme === id ? "selected" : ""}>${t(key)}</option>`).join("")}
          </select>
        </div>
        <div class="field">
          <label for="accent">${t("settings.units.accent")}</label>
          <select id="accent" name="accent">
            ${ACCENTS.map((a) => `<option value="${a.id}" ${p.accent === a.id ? "selected" : ""}>${t(a.labelKey)}</option>`).join("")}
          </select>
        </div>
        <div class="field">
          <label for="weekStartDay">${t("settings.units.week_starts")}</label>
          <select id="weekStartDay" name="weekStartDay">
            ${(() => {
              const day =
                p.weekStartDay || (p.weekStartsOnMonday === false ? "sunday" : "monday");
              return [
                ["monday", "settings.weekday.monday"],
                ["sunday", "settings.weekday.sunday"],
                ["saturday", "settings.weekday.saturday"],
              ]
                .map(
                  ([id, key]) =>
                    `<option value="${id}" ${day === id ? "selected" : ""}>${t(key)}</option>`
                )
                .join("");
            })()}
          </select>
        </div>
        <div class="field">
          <label for="progressDefaultRangeId">${t("settings.progress_default_range")}</label>
          <select id="progressDefaultRangeId" name="progressDefaultRangeId">
            ${[
              ["1W", "progress.range_1w"],
              ["1M", "progress.range_1m"],
              ["3M", "progress.range_3m"],
              ["6M", "progress.range_6m"],
              ["1Y", "progress.range_1y"],
              ["All", "progress.range_all"],
            ]
              .map(
                ([id, key]) =>
                  `<option value="${id}" ${(p.progressDefaultRangeId || "1W") === id ? "selected" : ""}>${t(key)}</option>`
              )
              .join("")}
          </select>
          <label class="checkbox-row">
            <input type="checkbox" id="progressShowGoalRule" name="progressShowGoalRule" value="true" ${p.progressShowGoalRule !== false ? "checked" : ""} />
            <span>${escapeHtml(t("settings.progress_show_goal_rule"))}</span>
          </label>
          <p class="field-hint">${escapeHtml(t("settings.progress_show_goal_rule_subtitle"))}</p>
          <label class="checkbox-row">
            <input type="checkbox" id="progressNutrientAverages" name="progressNutrientAverages" value="true" ${p.progressNutrientAverages ? "checked" : ""} />
            <span>${escapeHtml(t("settings.progress_nutrient_averages"))}</span>
          </label>
          <p class="field-hint">${escapeHtml(t("settings.progress_nutrient_averages_subtitle"))}</p>
          <fieldset class="nutrient-picker" id="averagesPicker" ${p.progressNutrientAverages ? "" : "disabled"}>
            ${(() => {
              const averagesSel = new Set(normalizeAveragesSelection(p.progressNutrientAveragesSelection));
              return AVERAGES_CANDIDATES.map(
                (n) => `
                <label class="nutrient-picker__row">
                  <input type="checkbox" name="progressNutrientAveragesSelection" value="${n.key}" ${averagesSel.has(n.key) ? "checked" : ""} />
                  <span>${n.label}</span>
                </label>`
              ).join("");
            })()}
          </fieldset>

          ${trackerToggles.length
            ? `<fieldset class="nutrient-picker" id="trackedItemsPicker">
                <legend class="section-label">${escapeHtml(t("progress.trackers_title"))}</legend>
                ${trackerToggles
                  .map(
                    (toggle) => `
                    <label class="nutrient-picker__row">
                      <input type="checkbox" name="progressTrackedItems" value="${toggle.id}" ${hiddenTrackers.has(toggle.id) ? "" : "checked"} />
                      <span>${escapeHtml(toggle.label)}</span>
                    </label>`,
                  )
                  .join("")}
              </fieldset>`
            : ""}
        </div>
        <p class="section-label">${t("settings.units.meal_times")}</p>
        <div class="field-row field-row--2">
          <div class="field"><label for="mealBreakfastStart">${t("meal.breakfast")}</label><input id="mealBreakfastStart" name="mealBreakfastStart" type="time" value="${minutesToTimeInput(p.mealBreakfastStart ?? 300)}" /></div>
          <div class="field"><label for="mealLunchStart">${t("meal.lunch")}</label><input id="mealLunchStart" name="mealLunchStart" type="time" value="${minutesToTimeInput(p.mealLunchStart ?? 660)}" /></div>
        </div>
        <div class="field-row field-row--2">
          <div class="field"><label for="mealDinnerStart">${t("meal.dinner")}</label><input id="mealDinnerStart" name="mealDinnerStart" type="time" value="${minutesToTimeInput(p.mealDinnerStart ?? 900)}" /></div>
          <div class="field"><label for="mealSnackStart">${t("meal.snack")}</label><input id="mealSnackStart" name="mealSnackStart" type="time" value="${minutesToTimeInput(p.mealSnackStart ?? 1260)}" /></div>
        </div>
        <button type="submit" class="btn btn--primary">${t("action.save")}</button>
      </form>`;
    this.querySelector("#units-form")?.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const fd = new FormData(/** @type {HTMLFormElement} */ (ev.target));
      const shownTrackedItems = new Set(
        [
          .../** @type {NodeListOf<HTMLInputElement>} */ (
            (/** @type {HTMLFormElement} */ (ev.target)).querySelectorAll(
              'input[name="progressTrackedItems"]',
            )
          ),
        ]
          .filter((el) => el.checked)
          .map((el) => el.value),
      );
      const hiddenAfterSave = new Set(hiddenTrackers);
      for (const toggle of trackerToggles) {
        if (shownTrackedItems.has(toggle.id)) hiddenAfterSave.delete(toggle.id);
        else hiddenAfterSave.add(toggle.id);
      }
      await prefs.save({
        energyUnit: /** @type {"kcal"|"kj"} */ (fd.get("energyUnit") || "kcal"),
        weightUnit: /** @type {any} */ (fd.get("weightUnit")),
        heightUnit: /** @type {any} */ (fd.get("heightUnit")),
        theme: /** @type {any} */ (fd.get("theme")),
        accent: String(fd.get("accent") || "plum"),
        weekStartDay: /** @type {"monday"|"sunday"|"saturday"} */ (String(fd.get("weekStartDay") || "monday")),
        weekStartsOnMonday: String(fd.get("weekStartDay") || "monday") === "monday",
        progressDefaultRangeId: String(fd.get("progressDefaultRangeId") || "1W"),
        progressShowGoalRule: fd.get("progressShowGoalRule") === "true",
        progressNutrientAverages: fd.get("progressNutrientAverages") === "true",
        progressNutrientAveragesSelection: [
          .../** @type {NodeListOf<HTMLInputElement>} */ (
            (/** @type {HTMLFormElement} */ (ev.target)).querySelectorAll(
              'input[name="progressNutrientAveragesSelection"]',
            )
          ),
        ].filter((el) => el.checked).map((el) => el.value),
        progressHiddenTrackedItems: [...hiddenAfterSave],
        mealBreakfastStart: timeInputToMinutes(String(fd.get("mealBreakfastStart"))),
        mealLunchStart: timeInputToMinutes(String(fd.get("mealLunchStart"))),
        mealDinnerStart: timeInputToMinutes(String(fd.get("mealDinnerStart"))),
        mealSnackStart: timeInputToMinutes(String(fd.get("mealSnackStart"))),
      });
      window.dispatchEvent(new Event("chompass-prefs-changed"));
      location.hash = SETTINGS_PARENT.units;
    });
    this.querySelector("#progressNutrientAverages")?.addEventListener("change", async (ev) => {
      const box = /** @type {HTMLInputElement} */ (ev.target);
      // #75: the per-nutrient picker is inert while the master toggle is off.
      const picker = this.querySelector("#averagesPicker");
      if (picker) picker.toggleAttribute("disabled", !box.checked);
      if (!box.checked) return;
      const ok = await openConfirm({
        title: t("settings.progress_nutrient_averages_warning_title"),
        message: t("settings.progress_nutrient_averages_warning_body"),
        confirmLabel: t("settings.progress_nutrient_averages_confirm"),
      });
      if (!ok) box.checked = false;
    });

    bindSubpageBack(this, SETTINGS_PARENT.units);
  }

  async renderSpeech() {
    const p = await prefs.load();
    const current = p.speechLang || "";
    this.innerHTML = `
      ${subpageBar(t("settings.speech.language"), { backHref: SETTINGS_PARENT.speech })}
      <form class="entry-form card" id="speech-form">
        <p style="color:var(--muted);margin:0 0 0.75rem;font-size:0.88rem;">
          ${t("settings.speech.intro")}
        </p>
        <div class="field">
          <label for="speechLang">${t("settings.speech.language")}</label>
          <select id="speechLang" name="speechLang">
            ${SPEECH_LANGS.map((/** @type {SpeechLangOption} */ l) => {
              const label = l.labelKey ? t(l.labelKey) : (l.label || l.id);
              return `<option value="${l.id}" ${l.id === current ? "selected" : ""}>${label}</option>`;
            }).join("")}
          </select>
        </div>
        <button type="submit" class="btn btn--primary">${t("action.save")}</button>
      </form>`;
    this.querySelector("#speech-form")?.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const fd = new FormData(/** @type {HTMLFormElement} */ (ev.target));
      await prefs.save({ speechLang: String(fd.get("speechLang") || "") });
      location.hash = SETTINGS_PARENT.speech;
    });
    bindSubpageBack(this, SETTINGS_PARENT.speech);
  }

  async renderHome() {
    const p = await prefs.load();
    const selectedTubes = new Set(normalizeHomeTopNutrients(p.homeTopNutrients));
    const selectedChips = new Set(normalizeFoodLogChips(p.foodLogMacroChips));
    const selNicotineQuick = new Set(p.nicotineQuickKinds ?? NICOTINE_QUICK_KINDS);
    const selCaffeineQuick = new Set(p.caffeineQuickKinds ?? CAFFEINE_QUICK_KINDS);
    const chipDefs = HOME_TOP_NUTRIENTS.filter((n) => FOOD_LOG_CHIP_KEYS.includes(n.key));
    this.innerHTML = `
      ${subpageBar(t("settings.app.home"), { backHref: SETTINGS_PARENT.home })}
      <form class="entry-form card" id="home-form">
        <div class="field">
          <label for="showWater">${t("settings.home.water_tracking")}</label>
          <select id="showWater" name="showWater">
            <option value="false" ${p.showWater !== true ? "selected" : ""}>${t("settings.toggle.off")}</option>
            <option value="true" ${p.showWater === true ? "selected" : ""}>${t("settings.toggle.on")}</option>
          </select>
        </div>
        <div class="field">
          <label for="waterGoalMl">${t("settings.home.water_goal")}</label>
          <input id="waterGoalMl" name="waterGoalMl" type="number" min="0" value="${p.waterGoalMl ?? 2000}" />
        </div>
        <div class="field">
          <label for="showNicotine">${t("settings.home.nicotine_tracking")}</label>
          <select id="showNicotine" name="showNicotine">
            <option value="false" ${p.showNicotine !== true ? "selected" : ""}>${t("settings.toggle.off")}</option>
            <option value="true" ${p.showNicotine === true ? "selected" : ""}>${t("settings.toggle.on")}</option>
          </select>
          <p class="nutrient-picker__hint">${t("settings.home.nicotine_hint")}</p>
        </div>
        <div class="field">
          <label for="nicotineDailyLimit">${t("settings.home.nicotine_limit")}</label>
          <input id="nicotineDailyLimit" name="nicotineDailyLimit" type="number" min="0" value="${p.nicotineDailyLimit ?? 0}" />
        </div>
        <fieldset class="nutrient-picker">
          <legend>${t("settings.home.nicotine_quick_kinds")}</legend>
          <div class="nutrient-picker__list">
            ${NICOTINE_QUICK_KINDS.map(
              (k) => `
              <label class="nutrient-picker__row">
                <input type="checkbox" name="nicotineQuickKinds" value="${k}" ${selNicotineQuick.has(k) ? "checked" : ""} />
                <span>${t(`settings.home.quick_kind_${k}`)}</span>
              </label>`,
            ).join("")}
          </div>
        </fieldset>
        <div class="field">
          <label for="showCaffeine">${t("settings.home.caffeine_tracking")}</label>
          <select id="showCaffeine" name="showCaffeine">
            <option value="false" ${p.showCaffeine !== true ? "selected" : ""}>${t("settings.toggle.off")}</option>
            <option value="true" ${p.showCaffeine === true ? "selected" : ""}>${t("settings.toggle.on")}</option>
          </select>
          <p class="nutrient-picker__hint">${t("settings.home.caffeine_hint")}</p>
        </div>
        <div class="field">
          <label for="caffeineDailyLimitMg">${t("settings.home.caffeine_limit")}</label>
          <input id="caffeineDailyLimitMg" name="caffeineDailyLimitMg" type="number" min="0" max="1000" value="${p.optionalNutrientGoals?.caffeineMg ?? 400}" />
        </div>
        <fieldset class="nutrient-picker">
          <legend>${t("settings.home.caffeine_quick_kinds")}</legend>
          <div class="nutrient-picker__list">
            ${CAFFEINE_QUICK_KINDS.map(
              (k) => `
              <label class="nutrient-picker__row">
                <input type="checkbox" name="caffeineQuickKinds" value="${k}" ${selCaffeineQuick.has(k) ? "checked" : ""} />
                <span>${t(`settings.home.quick_kind_${k}`)}</span>
              </label>`,
            ).join("")}
          </div>
        </fieldset>
        <div class="field">
          <label for="showNotes">${t("settings.home.daily_notes")}</label>
          <select id="showNotes" name="showNotes">
            <option value="false" ${p.showNotes !== true ? "selected" : ""}>${t("settings.toggle.off")}</option>
            <option value="true" ${p.showNotes === true ? "selected" : ""}>${t("settings.toggle.on")}</option>
          </select>
          <p class="nutrient-picker__hint">${t("settings.home.notes_hint")}</p>
        </div>
        <div class="field">
          <label for="showFasting">${t("settings.home.fasting_timer")}</label>
          <select id="showFasting" name="showFasting">
            <option value="false" ${p.showFasting !== true ? "selected" : ""}>${t("settings.toggle.off")}</option>
            <option value="true" ${p.showFasting === true ? "selected" : ""}>${t("settings.toggle.on")}</option>
          </select>
          <p class="nutrient-picker__hint">${t("settings.home.fasting_hint")}</p>
        </div>
        <div class="field">
          <label for="fastingGoalHours">${t("settings.home.fasting_goal")}</label>
          <input id="fastingGoalHours" name="fastingGoalHours" type="number" min="0" max="48" value="${p.fastingGoalHours ?? 0}" />
        </div>
        <div class="field">
          <label for="fastingEatHours">${t("settings.home.eating_window")}</label>
          <input id="fastingEatHours" name="fastingEatHours" type="number" min="0" max="24" value="${p.fastingEatHours ?? 0}" />
          <p class="nutrient-picker__hint">${t("settings.home.quick_picks")}</p>
          <div class="fasting-presets">
            ${[12, 14, 16, 18, 20, 23]
              .map(
                (h) =>
                  `<button type="button" class="chip${p.fastingGoalHours === h && (p.fastingEatHours ?? 0) === 24 - h ? " chip--active" : ""}" data-fasting-preset="${h}">${h === 23 ? "23:1" : `${h}:${24 - h}`}</button>`,
              )
              .join("")}
          </div>
        </div>
        <div class="field">
          <label for="fastingStartTime">${t("settings.home.fast_start_time")}</label>
          <input id="fastingStartTime" name="fastingStartTime" type="time" value="${String(p.fastingStartHour ?? 20).padStart(2, "0")}:${String(p.fastingStartMinute ?? 0).padStart(2, "0")}" />
          <p class="nutrient-picker__hint">${t("settings.home.fast_start_hint")}</p>
        </div>
        <div class="field">
          <label for="fastingAutoWindows">${t("settings.home.auto_windows")}</label>
          <select id="fastingAutoWindows" name="fastingAutoWindows">
            <option value="false" ${p.fastingAutoWindows !== true ? "selected" : ""}>${t("settings.toggle.off")}</option>
            <option value="true" ${p.fastingAutoWindows === true ? "selected" : ""}>${t("settings.toggle.on")}</option>
          </select>
          <p class="nutrient-picker__hint">${t("settings.home.auto_windows_hint")}</p>
        </div>
        <div class="field">
          <label for="adaptiveGoals">${t("settings.home.adaptive_goals")}</label>
          <select id="adaptiveGoals" name="adaptiveGoals">
            <option value="false" ${!p.adaptiveGoals ? "selected" : ""}>${t("settings.toggle.off")}</option>
            <option value="true" ${p.adaptiveGoals ? "selected" : ""}>${t("settings.toggle.on")}</option>
          </select>
        </div>

        <fieldset class="nutrient-picker">
          <legend>${t("settings.home.tube_nutrients")}</legend>
          <p class="nutrient-picker__hint">${t("settings.home.tube_order_hint")}</p>
          <div class="nutrient-picker__list">
            ${HOME_TOP_NUTRIENTS.map(
              (n) => `
              <label class="nutrient-picker__row">
                <input type="checkbox" name="homeTopNutrients" value="${n.key}" ${selectedTubes.has(n.key) ? "checked" : ""} />
                <span>${n.label}</span>
              </label>`
            ).join("")}
          </div>
        </fieldset>
        <fieldset class="nutrient-picker">
          <legend>${t("settings.home.food_chips")}</legend>
          <div class="nutrient-picker__list">
            ${chipDefs
              .map(
                (n) => `
              <label class="nutrient-picker__row">
                <input type="checkbox" name="foodLogMacroChips" value="${n.key}" ${selectedChips.has(n.key) ? "checked" : ""} />
                <span>${n.label} (${chipGlyph(n.key)})</span>
              </label>`
              )
              .join("")}
          </div>
        </fieldset>
        <p style="color:var(--muted);font-size:0.8rem;margin:0;">${t("settings.home.android_note")}</p>
        <button type="submit" class="btn btn--primary">${t("action.save")}</button>
      </form>`;
    this.querySelector("#home-form")?.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const fd = new FormData(/** @type {HTMLFormElement} */ (ev.target));
      const tubeRaw = fd.getAll("homeTopNutrients").map(String);
      const shownTubes = normalizeHomeTopNutrients(tubeRaw);
      const chipRaw = fd.getAll("foodLogMacroChips").map(String);
      await prefs.save({
        showWater: fd.get("showWater") === "true",
        waterGoalMl: Number(fd.get("waterGoalMl") || 2000),
        showNicotine: fd.get("showNicotine") === "true",
        nicotineDailyLimit: Math.max(0, Number(fd.get("nicotineDailyLimit") || 0)),
        nicotineQuickKinds: fd.getAll("nicotineQuickKinds").map(String),
        caffeineQuickKinds: fd.getAll("caffeineQuickKinds").map(String),
        showCaffeine: fd.get("showCaffeine") === "true",
        optionalNutrientGoals: {
          ...(p.optionalNutrientGoals ?? {}),
          caffeineMg: Math.min(1000, Math.max(0, Number(fd.get("caffeineDailyLimitMg") ?? 400))),
        },
        showNotes: fd.get("showNotes") === "true",
        showFasting: fd.get("showFasting") === "true",
        fastingGoalHours: Math.min(48, Math.max(0, Number(fd.get("fastingGoalHours") || 0))),
        fastingEatHours: Math.min(24, Math.max(0, Number(fd.get("fastingEatHours") || 0))),
        fastingAutoWindows: fd.get("fastingAutoWindows") === "true",
        ...parseFastStartTime(fd.get("fastingStartTime")),
        // calorieGaugeMode moved to the Goals form (Android parity): the home
        // save must not touch it — a missing field must never wipe the pref.
        adaptiveGoals: fd.get("adaptiveGoals") === "true",
        homeNutrientCardCount: shownTubes.length,
        homeTopNutrients: shownTubes,
        foodLogMacroChips: normalizeFoodLogChips(chipRaw),
      });
      location.hash = SETTINGS_PARENT.home;
    });
    // Popular-protocol quick picks set both inputs (fast + eat; saved with the form).
    this.querySelectorAll("[data-fasting-preset]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const fast = Number(btn.getAttribute("data-fasting-preset"));
        const fastInput = /** @type {HTMLInputElement|null} */ (this.querySelector("#fastingGoalHours"));
        const eatInput = /** @type {HTMLInputElement|null} */ (this.querySelector("#fastingEatHours"));
        if (fastInput) fastInput.value = String(fast);
        if (eatInput) eatInput.value = String(24 - fast);
        this.querySelectorAll("[data-fasting-preset]").forEach((b) =>
          b.classList.toggle("chip--active", b === btn),
        );
      });
    });
    bindSubpageBack(this, SETTINGS_PARENT.home);
  }

  async renderNutrients() {
    const p = await prefs.load();
    const g = mergeOptionalGoals(p.optionalNutrientGoals);
    this.innerHTML = `
      ${subpageBar(t("settings.nutrients.title"), { backHref: SETTINGS_PARENT.nutrients })}
      <form class="entry-form card" id="nutrients-form">
        <p style="color:var(--muted);font-size:0.85rem;margin:0;">${t("settings.nutrients.intro")}</p>
        <div class="field-row field-row--2">
          ${OPTIONAL_GOAL_FIELDS.map(
            ([k, label]) => `
            <div class="field">
              <label for="${k}">${label}</label>
              <input id="${k}" name="${k}" type="number" min="0" max="${MAX_CUSTOM_GOAL_BY_KEY[k] ?? ""}" step="1" value="${g[k] ?? ""}" />
              ${k === "vitaminDMcg" ? `<div class="field-hint" data-vitd-iu-hint>${g.vitaminDMcg} mcg ≈ ${g.vitaminDMcg * 40} IU</div>` : ""}
            </div>`
          ).join("")}
        </div>
        <button type="submit" class="btn btn--primary">${t("action.save")}</button>
      </form>`;
    this.querySelector("#nutrients-form")?.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const fd = new FormData(/** @type {HTMLFormElement} */ (ev.target));
      /** @type {Record<string, number>} */
      const optionalNutrientGoals = {};
      for (const [k] of OPTIONAL_GOAL_FIELDS) {
        const raw = fd.get(k);
        const n = raw !== "" && raw != null ? Number(raw) : DEFAULT_OPTIONAL_NUTRIENT_GOALS[k];
        const cap = MAX_CUSTOM_GOAL_BY_KEY[k];
        const clamped = Number.isFinite(n) ? Math.max(0, Math.min(n, cap ?? Number.MAX_SAFE_INTEGER)) : DEFAULT_OPTIONAL_NUTRIENT_GOALS[k];
        optionalNutrientGoals[k] = clamped;
      }
      await prefs.save({ optionalNutrientGoals });
      location.hash = SETTINGS_PARENT.nutrients;
    });
    bindSubpageBack(this, SETTINGS_PARENT.nutrients);
  }

  async renderData() {
    this.innerHTML = `
      ${subpageBar(t("settings.hub.data"), { backHref: SETTINGS_PARENT.data })}
      <div class="card">
        <p style="color:var(--muted);margin:0 0 0.6rem;font-size:0.85rem;">
          ${t("settings.data.intro")}
        </p>
        <div class="field-row field-row--2">
          <div class="field">
            <label for="export-range">${t("settings.data.diary_range")}</label>
            <select id="export-range">
              <option value="all">${t("progress.range_all")}</option>
              <option value="month">${t("settings.data.range_30d")}</option>
              <option value="week">${t("settings.data.range_7d")}</option>
              <option value="today">${t("diary.today")}</option>
            </select>
          </div>
          <div class="field">
            <label for="export-format">${t("settings.data.diary_format")}</label>
            <select id="export-format">
              <option value="json">JSON</option>
              <option value="csv">CSV</option>
              <option value="md">Markdown</option>
            </select>
          </div>
        </div>
        <div class="btn-row">
          <button class="btn btn--ghost" id="export-diary" type="button">${t("settings.data.export_diary")}</button>
          <label class="btn btn--ghost" style="cursor:pointer;">${t("settings.data.import_diary")}
            <input type="file" accept="application/json" id="import-diary" style="display:none;" />
          </label>
        </div>
        <div class="field" style="margin-top:0.8rem;">
          <label for="body-format">${t("settings.data.body_format")}</label>
          <select id="body-format">
            <option value="json">JSON</option>
            <option value="csv">CSV</option>
          </select>
        </div>
        <div class="btn-row">
          <button class="btn btn--ghost" id="export-body" type="button">${t("settings.data.export_body")}</button>
          <label class="btn btn--ghost" style="cursor:pointer;">${t("settings.data.import_body")}
            <input type="file" accept="application/json" id="import-body" style="display:none;" />
          </label>
        </div>
        <p id="import-status" role="status" aria-live="polite" style="color:var(--muted);font-size:0.85rem;margin-top:0.5rem;"></p>
        <button class="btn btn--danger" id="reset-diary" style="margin-top:0.8rem;" type="button">${t("settings.data.reset_diary")}</button>
        <button class="btn btn--danger" id="clear-all" style="margin-top:0.8rem;" type="button">${t("settings.data.clear_all")}</button>
      </div>
      <nav class="settings-nav" aria-label="${t("settings.sync.title")}">
        <a href="#/settings?section=sync">${t("settings.sync.title")} <span>${t("settings.data.sync_hint")}</span></a>
      </nav>`;
    this.querySelector("#export-diary")?.addEventListener("click", () => this.onExportDiary());
    this.querySelector("#export-body")?.addEventListener("click", () => this.onExportBodyMetrics());
    this.querySelector("#import-diary")?.addEventListener("change", (ev) => this.onImportDiary(ev));
    this.querySelector("#import-body")?.addEventListener("change", (ev) => this.onImportBodyMetrics(ev));
    this.querySelector("#reset-diary")?.addEventListener("click", async () => {
      const ok = await openConfirm({
        title: t("settings.data.reset_title"),
        message: t("settings.data.reset_message"),
        confirmLabel: t("settings.data.reset_confirm"),
        danger: true,
      });
      if (!ok) return;
      await resetDiaryData();
      location.hash = "#/home";
    });
    this.querySelector("#clear-all")?.addEventListener("click", async () => {
      const ok = await openConfirm({
        title: t("settings.data.clear_title"),
        message: t("settings.data.clear_message"),
        confirmLabel: t("settings.data.clear_confirm"),
        danger: true,
      });
      if (!ok) return;
      await clearAllUserData();
      location.hash = "#/onboarding";
    });
    bindSubpageBack(this, SETTINGS_PARENT.data);
  }

  async renderSync() {
    const cfg = await loadWebDavSettings();
    this.innerHTML = `
      ${subpageBar(t("settings.sync.title"), { backHref: SETTINGS_PARENT.sync })}
      <div class="card">
        <p style="color:var(--muted);margin:0 0 0.6rem;font-size:0.85rem;">
          ${t("settings.sync.intro")}
        </p>
        <div class="btn-row">
          <button class="btn btn--ghost" id="export-sync" type="button">${t("settings.sync.export")}</button>
          <label class="btn btn--ghost" style="cursor:pointer;">${t("settings.sync.import")}
            <input type="file" accept="application/json" id="import-sync" style="display:none;" />
          </label>
        </div>
        <form class="entry-form" id="webdav-form" style="margin-top:1rem;">
          <div class="field">
            <label for="webdav-url">${t("settings.sync.url")}</label>
            <input id="webdav-url" name="url" type="url" placeholder="https://uXXXXX.your-storagebox.de/sync.json" value="${cfg.url.replace(/"/g, "&quot;")}" />
          </div>
          <div class="field-row field-row--2">
            <div class="field">
              <label for="webdav-user">${t("settings.sync.username")}</label>
              <input id="webdav-user" name="username" autocomplete="username" value="${cfg.username.replace(/"/g, "&quot;")}" />
            </div>
            <div class="field">
              <label for="webdav-pass">${t("settings.sync.password")}</label>
              <input id="webdav-pass" name="password" type="password" autocomplete="current-password" value="${cfg.password.replace(/"/g, "&quot;")}" />
            </div>
          </div>
          <label class="field" style="display:flex;align-items:center;gap:0.6rem;margin-top:0.75rem;">
            <input id="webdav-auto" name="autoSync" type="checkbox" ${cfg.autoSync ? "checked" : ""} />
            <span>${t("settings.sync.auto_sync")} <span style="color:var(--muted);font-size:0.85rem;">${t("settings.sync.auto_sync_hint")}</span></span>
          </label>
          <div class="btn-row">
            <button class="btn" id="save-webdav" type="submit">${t("settings.sync.save")}</button>
            <button class="btn btn--ghost" id="sync-now" type="button">${t("settings.sync.now")}</button>
          </div>
        </form>
        <p id="sync-status" role="status" aria-live="polite" style="color:var(--muted);font-size:0.85rem;margin-top:0.5rem;">
          ${cfg.lastSyncAt ? t("settings.sync.last", { time: cfg.lastSyncAt }) : t("settings.sync.never")}
        </p>
      </div>`;
    const status = /** @type {HTMLElement|null} */ (this.querySelector("#sync-status"));
    this.querySelector("#export-sync")?.addEventListener("click", async () => {
      const doc = await buildLocalSyncDocument();
      await downloadJson(doc, `Chompass-sync-${new Date().toISOString().slice(0, 10)}.json`);
      if (status) status.textContent = t("settings.sync.exported");
    });
    this.querySelector("#import-sync")?.addEventListener("change", async (ev) => {
      const input = /** @type {HTMLInputElement} */ (ev.target);
      const file = input.files?.[0];
      if (!file) return;
      try {
        const doc = parseJsonText(await file.text());
        const deleted = await countDeletedSince(doc);
        const choice = deleted > 0
          ? await openChoice({
              title: t("settings.sync.restore_title"),
              message: tp("settings.sync.restore_message", deleted),
              primaryLabel: t("settings.sync.restore_action"),
              secondaryLabel: t("settings.sync.restore_keep_deleted"),
            })
          : "secondary";
        if (!choice) return;
        await importAndMergeSyncDocument(doc, { restoreDeleted: choice === "primary" });
        if (status) status.textContent = t("settings.sync.imported");
      } catch (err) {
        if (status) status.textContent = err instanceof Error ? err.message : t("settings.sync.import_failed");
      } finally {
        input.value = "";
      }
    });
    this.querySelector("#webdav-form")?.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const form = /** @type {HTMLFormElement} */ (ev.target);
      const fd = new FormData(form);
      await saveWebDavSettings({
        url: String(fd.get("url") ?? ""),
        username: String(fd.get("username") ?? ""),
        password: String(fd.get("password") ?? ""),
        etag: cfg.etag,
        lastSyncAt: cfg.lastSyncAt,
        autoSync: Boolean(fd.get("autoSync")),
        autoSyncDay: cfg.autoSyncDay,
      });
      const saved = await loadWebDavSettings();
      const urlInput = /** @type {HTMLInputElement|null} */ (this.querySelector("#webdav-url"));
      if (urlInput) urlInput.value = saved.url;
      if (status) status.textContent = t("settings.sync.saved");
    });
    this.querySelector("#sync-now")?.addEventListener("click", async () => {
      if (status) status.textContent = t("settings.sync.syncing");
      const result = await syncWebDavNow();
      if (status) status.textContent = result.message;
    });
    bindSubpageBack(this, SETTINGS_PARENT.sync);
  }

  async renderAi() {
    const configuredProviders = await listConfiguredProviders();
    const p = await prefs.load();
    const initialProvider =
      (p.primaryAiProvider && PROVIDERS[p.primaryAiProvider] ? p.primaryAiProvider : null) ||
      configuredProviders[0] ||
      "gemini";
    const saved = await loadProviderKey(/** @type {any} */ (initialProvider)).catch(() => null);
    const fallbackProvider = p.fallbackAiProvider && PROVIDERS[p.fallbackAiProvider] ? p.fallbackAiProvider : "gemini";
    const primaryModel = resolveProviderModel(initialProvider, saved?.model, "primary");
    const fallbackModel = resolveProviderModel(fallbackProvider, p.fallbackAiModel, "fallback");

    // Fill-missing entry point count (same data access as the Home banner).
    let gapCount = 0;
    if (FILL_GAPS_ENABLED && p.aiFeaturesEnabled !== false) {
      const [favs, all] = await Promise.all([listFavorites(), foodEntries.all()]);
      const monthPrefix = todayIso().slice(0, 7);
      gapCount = scanGaps({
        favorites: favs,
        monthEntries: all.filter((e) => typeof e?.date === "string" && e.date.startsWith(monthPrefix)),
      }).count;
    }
    const keyStatusLabel = saved ? t("settings.ai.key_configured") : t("settings.ai.key_missing");
    const keyStatusClass = saved ? "ai-key-status ai-key-status--ok" : "ai-key-status";
    const configuredList = configuredProviders.length
      ? configuredProviders.map((id) => PROVIDERS[id].label).join(", ")
      : t("settings.ai.providers_none");

    this.innerHTML = `
      ${subpageBar(t("settings.hub.ai"), { backHref: SETTINGS_PARENT.ai })}
      <div class="card">
        <p style="color:var(--muted);margin:0 0 0.6rem;font-size:0.85rem;">
          ${t("settings.ai.storage_note")}
        </p>
        <p style="color:var(--muted);margin:0 0 0.6rem;font-size:0.85rem;">
          ${t("settings.ai.privacy_note")}
        </p>
        <form class="entry-form" id="ai-key-form">
          <div class="field">
            <label for="ai-provider">${t("onboarding.ai.provider")}</label>
            <select id="ai-provider" name="provider">
              ${Object.entries(PROVIDERS)
                .map(
                  ([id, meta]) =>
                    `<option value="${id}" ${initialProvider === id ? "selected" : ""}>${meta.label}</option>`
                )
                .join("")}
            </select>
          </div>
          <div class="field">
            <div class="ai-key-label-row">
              <label for="ai-key">${t("onboarding.ai.key")}</label>
              <span id="ai-key-status" class="${keyStatusClass}" data-has-key="${saved ? "1" : "0"}">${keyStatusLabel}</span>
            </div>
            <input id="ai-key" name="apiKey" type="password" autocomplete="off" placeholder="${saved ? t("settings.ai.key_placeholder_saved") : t("settings.ai.key_placeholder_example")}" />
          </div>
          <div class="field-row field-row--2">
            <div class="field">
              <label for="ai-model">${t("onboarding.ai.model")}</label>
              <select id="ai-model" name="model">
                ${modelSelectOptionsHtml(initialProvider, primaryModel, "primary")}
              </select>
              <input id="ai-model-custom" name="modelCustom" type="text" placeholder="${t("settings.ai.custom_model_placeholder")}" style="display:none;margin-top:0.4rem;" />
            </div>
            <div class="field" id="ai-reasoning-field" style="display:${initialProvider === "openai_compatible" ? "" : "none"}">
              <label for="ai-reasoning">${t("settings.ai.reasoning_effort")}</label>
              <select id="ai-reasoning" name="reasoningEffort">
                ${[["auto", "diary.fasting_auto"], ["low", "settings.ai.effort_low"], ["medium", "settings.ai.effort_medium"], ["high", "settings.ai.effort_high"]]
                  .map(
                    ([v, key]) =>
                      `<option value="${v}" ${(p.openrouterReasoningEffort || "auto") === v ? "selected" : ""}>${t(key)}</option>`
                  )
                  .join("")}
              </select>
            </div>
          </div>
          <div class="field-row field-row--2">
            <div class="field" id="ai-vision-field" style="display:${initialProvider === "openai_compatible" ? "" : "none"}">
              <label for="ai-vision-model">${t("settings.ai.vision_model")}</label>
              <select id="ai-vision-model" name="visionModel">
                <option value="">${t("settings.ai.vision_same_as_model")}</option>
                ${visionModelOptionsHtml(initialProvider, saved?.visionModel, primaryModel)}
              </select>
              <input id="ai-vision-model-custom" name="visionModelCustom" type="text" placeholder="${t("settings.ai.custom_model_placeholder")}" style="display:none;margin-top:0.4rem;" />
            </div>
            <div class="field">
              <label for="ai-base-url">${t("settings.ai.base_url")}</label>
              <input id="ai-base-url" name="baseUrl" type="text" placeholder="https://api.openai.com/v1" value="${escapeAttr(saved?.baseUrl || "")}" />
            </div>
          </div>
          <div class="field" id="ai-insecure-field" style="display:${initialProvider === "openai_compatible" ? "" : "none"}">
            <label class="checkbox-row">
              <input type="checkbox" name="allowInsecureHttp" value="true" ${p.allowInsecureHttp === true ? "checked" : ""} />
              <span>${escapeHtml(t("settings.ai.allow_insecure_http"))}</span>
            </label>
            <p class="field-hint">${escapeHtml(t("settings.ai.allow_insecure_http_hint"))}</p>
          </div>
          <div class="btn-row">
            <button type="submit" class="btn btn--primary">${t("settings.ai.save_key")}</button>
            <button type="button" class="btn" id="ai-key-test">${t("onboarding.ai.test_key")}</button>
            <button type="button" class="btn btn--danger" id="ai-key-remove">${t("day_types.remove")}</button>
          </div>
          <p id="ai-key-feedback" class="ai-key-feedback" role="status" aria-live="polite"></p>
        </form>
        <p style="color:var(--muted);font-size:0.85rem;margin-top:0.5rem;">
          ${t("settings.ai.providers_with_keys", { list: configuredList })}
        </p>
      </div>
      <form class="entry-form card" id="ai-extra-form">
        <div class="field">
          <label class="checkbox-row">
            <input type="checkbox" name="aiFeaturesEnabled" value="true" ${p.aiFeaturesEnabled !== false ? "checked" : ""} />
            <span>${escapeHtml(t("settings.ai.ai_features"))}</span>
          </label>
          <p class="field-hint">${escapeHtml(t("settings.ai.ai_features_hint"))}</p>
        </div>
        <div class="field">
          <label for="userContext">${t("settings.ai.custom_instructions")}</label>
          <textarea id="userContext" name="userContext" rows="3" placeholder="${t("settings.ai.custom_instructions_placeholder")}">${escapeAttr(p.userContext || "")}</textarea>
        </div>
        <div class="field">
          <label class="checkbox-row">
            <input type="checkbox" name="mealConstituentsEnabled" value="true" ${p.mealConstituentsEnabled !== false ? "checked" : ""} />
            <span>${escapeHtml(t("settings.ai.meal_constituents"))}</span>
          </label>
          <p class="field-hint">${escapeHtml(t("settings.ai.meal_constituents_hint"))}</p>
        </div>
        <div class="field">
          <label for="servingUnitInferenceMode">${escapeHtml(t("settings.ai.serving_unit_mode"))}</label>
          <select id="servingUnitInferenceMode" name="servingUnitInferenceMode">
            <option value="gramsOnly" ${p.servingUnitInferenceMode === "gramsOnly" || !p.servingUnitInferenceMode ? "selected" : ""}>${escapeHtml(t("settings.ai.serving_unit_grams_only"))}</option>
            <option value="heuristic" ${p.servingUnitInferenceMode === "heuristic" ? "selected" : ""}>${escapeHtml(t("settings.ai.serving_unit_heuristic"))}</option>
            <option value="aiCall" ${p.servingUnitInferenceMode === "aiCall" ? "selected" : ""}>${escapeHtml(t("settings.ai.serving_unit_ai_call"))}</option>
          </select>
          <p class="field-hint">${escapeHtml(t("settings.ai.serving_unit_mode_hint"))}</p>
        </div>
        <div class="field">
          <label for="aiFallbackEnabled">${t("settings.ai.fallback_toggle")}</label>
          <select id="aiFallbackEnabled" name="aiFallbackEnabled">
            <option value="false" ${!p.aiFallbackEnabled ? "selected" : ""}>${t("settings.toggle.off")}</option>
            <option value="true" ${p.aiFallbackEnabled ? "selected" : ""}>${t("settings.toggle.on")}</option>
          </select>
        </div>
        <div class="field-row field-row--2">
          <div class="field">
            <label for="fallbackAiProvider">${t("settings.ai.fallback_provider")}</label>
            <select id="fallbackAiProvider" name="fallbackAiProvider">
              ${Object.entries(PROVIDERS)
                .map(
                  ([id, meta]) =>
                    `<option value="${id}" ${fallbackProvider === id ? "selected" : ""}>${meta.label}</option>`
                )
                .join("")}
            </select>
          </div>
          <div class="field">
            <label for="fallbackAiModel">${t("settings.ai.fallback_model")}</label>
            <select id="fallbackAiModel" name="fallbackAiModel">
              ${modelSelectOptionsHtml(fallbackProvider, fallbackModel, "fallback")}
            </select>
            <input id="fallbackAiModel-custom" name="fallbackAiModelCustom" type="text" placeholder="${t("settings.ai.custom_model_placeholder")}" style="display:none;margin-top:0.4rem;" />
          </div>
        </div>
        <div class="field">
          <label class="checkbox-row">
            <input type="checkbox" name="fillMissingRemindersEnabled" value="true" ${p.fillMissingRemindersEnabled !== false ? "checked" : ""} />
            <span>${escapeHtml(t("settings.ai.fill_reminders"))}</span>
          </label>
          <p class="field-hint">${escapeHtml(t("settings.ai.fill_reminders_hint"))}</p>
        </div>
        ${FILL_GAPS_ENABLED && p.aiFeaturesEnabled !== false ? `
        <div class="field">
          <button type="button" class="btn btn--ghost" id="open-fill-gaps">${escapeHtml(t("settings.ai.fill_open", { n: gapCount }))}</button>
        </div>` : ""}
        <button type="submit" class="btn btn--primary">${t("settings.ai.save_prefs")}</button>
      </form>
      <nav class="settings-nav" aria-label="${t("settings.ai.speech_link")}">
        <a href="#/settings?section=speech">${t("settings.ai.speech_link")} <span>${t("settings.ai.speech_link_hint")}</span></a>
      </nav>`;

    const providerSel = /** @type {HTMLSelectElement} */ (this.querySelector("#ai-provider"));
    const modelSel = /** @type {HTMLSelectElement} */ (this.querySelector("#ai-model"));
    const modelCustom = /** @type {HTMLInputElement} */ (this.querySelector("#ai-model-custom"));
    const fallbackProviderSel = /** @type {HTMLSelectElement} */ (this.querySelector("#fallbackAiProvider"));
    const fallbackModelSel = /** @type {HTMLSelectElement} */ (this.querySelector("#fallbackAiModel"));
    const fallbackModelCustom = /** @type {HTMLInputElement} */ (this.querySelector("#fallbackAiModel-custom"));

    const syncCustomVisibility = (sel, customInput) => {
      const show = sel.value === "__custom__";
      customInput.style.display = show ? "block" : "none";
      if (show) customInput.focus();
    };

    const setKeyStatus = (hasKey) => {
      const statusEl = /** @type {HTMLElement|null} */ (this.querySelector("#ai-key-status"));
      const keyInput = /** @type {HTMLInputElement|null} */ (this.querySelector("#ai-key"));
      if (statusEl) {
        statusEl.textContent = hasKey ? t("settings.ai.key_configured") : t("settings.ai.key_missing");
        statusEl.className = hasKey ? "ai-key-status ai-key-status--ok" : "ai-key-status";
        statusEl.dataset.hasKey = hasKey ? "1" : "0";
      }
      if (keyInput) {
        keyInput.placeholder = hasKey ? t("settings.ai.key_placeholder_saved") : t("settings.ai.key_placeholder_example");
        keyInput.value = "";
      }
    };

    const refreshPrimaryModels = async () => {
      const id = providerSel.value;
      const cfg = await loadProviderKey(/** @type {any} */ (id)).catch(() => null);
      const resolved = resolveProviderModel(id, cfg?.model, "primary");
      modelSel.innerHTML = modelSelectOptionsHtml(id, resolved, "primary");
      modelCustom.value = "";
      modelCustom.style.display = "none";
      const baseUrl = /** @type {HTMLInputElement|null} */ (this.querySelector("#ai-base-url"));
      if (baseUrl) baseUrl.value = cfg?.baseUrl || "";
      setKeyStatus(Boolean(cfg?.apiKey));
      this.setAiKeyFeedback("");
    };

    const refreshFallbackModels = () => {
      const id = fallbackProviderSel.value;
      const resolved = resolveProviderModel(id, p.fallbackAiModel, "fallback");
      fallbackModelSel.innerHTML = modelSelectOptionsHtml(id, resolved, "fallback");
      fallbackModelCustom.value = "";
      fallbackModelCustom.style.display = "none";
    };

    providerSel.addEventListener("change", () => {
      void refreshPrimaryModels();
      const isOpenAiCompatible = providerSel.value === "openai_compatible";
      const reasoningField = /** @type {HTMLElement|null} */ (this.querySelector("#ai-reasoning-field"));
      if (reasoningField) reasoningField.style.display = isOpenAiCompatible ? "" : "none";
      const visionField = /** @type {HTMLElement|null} */ (this.querySelector("#ai-vision-field"));
      if (visionField) visionField.style.display = isOpenAiCompatible ? "" : "none";
      const insecureField = /** @type {HTMLElement|null} */ (this.querySelector("#ai-insecure-field"));
      if (insecureField) insecureField.style.display = isOpenAiCompatible ? "" : "none";
    });
    modelSel.addEventListener("change", () => syncCustomVisibility(modelSel, modelCustom));
    const visionModelSel = /** @type {HTMLSelectElement|null} */ (this.querySelector("#ai-vision-model"));
    const visionModelCustom = /** @type {HTMLInputElement|null} */ (this.querySelector("#ai-vision-model-custom"));
    if (visionModelSel && visionModelCustom) {
      visionModelSel.addEventListener("change", () => syncCustomVisibility(visionModelSel, visionModelCustom));
    }
    fallbackProviderSel.addEventListener("change", () => refreshFallbackModels());
    fallbackModelSel.addEventListener("change", () => syncCustomVisibility(fallbackModelSel, fallbackModelCustom));

    this.querySelector("#ai-key-form")?.addEventListener("submit", (ev) => this.onSaveAiKey(ev));
    this.querySelector("#ai-key-test")?.addEventListener("click", () => this.onTestAiKey());
    this.querySelector("#ai-key-remove")?.addEventListener("click", () => this.onRemoveAiKey());
    if (this._aiFlash) {
      this.setAiKeyFeedback(this._aiFlash, "ok");
      this._aiFlash = "";
    }
    this.querySelector("#ai-extra-form")?.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const fd = new FormData(/** @type {HTMLFormElement} */ (ev.target));
      let fbModel = String(fd.get("fallbackAiModel") || "");
      if (fbModel === "__custom__") fbModel = String(fd.get("fallbackAiModelCustom") || "").trim();
      const fbProvider = String(fd.get("fallbackAiProvider") || "gemini");
      await prefs.save({
        aiFeaturesEnabled: fd.get("aiFeaturesEnabled") === "true",
        userContext: String(fd.get("userContext") || ""),
        mealConstituentsEnabled: fd.get("mealConstituentsEnabled") === "true",
        fillMissingRemindersEnabled: fd.get("fillMissingRemindersEnabled") === "true",
        aiFallbackEnabled: fd.get("aiFallbackEnabled") === "true",
        fallbackAiProvider: fbProvider,
        fallbackAiModel: resolveProviderModel(fbProvider, fbModel, "fallback"),
      });
      // Keep the banner's localStorage gate in step with the pref (Android
      // setFillMissingBannerDisabled parity) — on save, not render.
      const reminders = /** @type {HTMLFormElement} */ (ev.target).elements.namedItem("fillMissingRemindersEnabled");
      if (reminders instanceof HTMLInputElement) {
        if (reminders.checked) enableBannerReminders();
        else disableBannerForever();
      }
      location.hash = SETTINGS_PARENT.ai;
    });
    this.querySelector("#open-fill-gaps")?.addEventListener("click", () => {
      void openFillGapsSheet();
    });
    bindSubpageBack(this, SETTINGS_PARENT.ai);
  }

  async renderInstall() {
    const { promptInstall, hasDeferredInstallPrompt, isStandalone } = await import("../lib/install-prompt.js");
    const already = isStandalone();
    this.innerHTML = `
      ${subpageBar(t("settings.install.title"), { backHref: SETTINGS_PARENT.install })}
      <div class="card">
        <p style="margin:0 0 0.75rem;">${t("settings.install.lead")}</p>
        ${
          already
            ? `<p class="install-note" style="margin:0;">${t("settings.install.already")}</p>`
            : `<div class="btn-row">
                <button type="button" class="btn btn--primary" id="install-cta">${
                  hasDeferredInstallPrompt() ? t("install.install") : t("install.sheet_title")
                }</button>
              </div>`
        }
      </div>
      <div class="card">
        <h2 class="chart-title">${t("settings.install.ios_title")}</h2>
        <ol class="install-steps">
          <li>${t("settings.install.ios_step1")}</li>
          <li>${t("settings.install.ios_step2")}</li>
          <li>${t("settings.install.ios_step3")}</li>
          <li>${t("settings.install.ios_step4")}</li>
        </ol>
        <p class="install-note">${t("settings.install.ios_note")}</p>
      </div>
      <div class="card">
        <h2 class="chart-title">${t("settings.install.android_title")}</h2>
        <ol class="install-steps">
          <li>${t("install.help_step_open_menu")}</li>
          <li>${t("install.help_android_step_add")}</li>
          <li>${t("install.help_step_confirm_open")}</li>
        </ol>
        <p class="install-note">${t("settings.install.android_note")}</p>
      </div>
      <div class="card">
        <h2 class="chart-title">${t("settings.install.firefox_title")}</h2>
        <ol class="install-steps">
          <li>${t("install.help_step_firefox_menu")}</li>
          <li>${t("install.help_firefox_step_add")}</li>
          <li>${t("settings.install.firefox_step3")}</li>
        </ol>
        <p class="install-note">${t("settings.install.firefox_note")}</p>
      </div>
      <div class="card">
        <h2 class="chart-title">${t("settings.install.ddg_title")}</h2>
        <ol class="install-steps">
          <li>${t("settings.install.ddg_step1")}</li>
          <li>${t("settings.install.ddg_step2")}</li>
        </ol>
        <p class="install-note">${t("settings.install.ddg_note")}</p>
      </div>
      <div class="card">
        <h2 class="chart-title">${t("settings.install.desktop_title")}</h2>
        <ol class="install-steps">
          <li>${t("install.help_desktop_step1")}</li>
          <li>${t("install.help_desktop_step2")}</li>
          <li>${t("install.help_desktop_step3")}</li>
        </ol>
        <p class="install-note">${t("settings.install.desktop_note")}</p>
      </div>
      <div class="card">
        <h2 class="chart-title">${t("settings.install.already_title")}</h2>
        <p style="margin:0;">${t("settings.install.already_body")}</p>
      </div>`;
    this.querySelector("#install-cta")?.addEventListener("click", () => {
      void promptInstall();
    });
    bindSubpageBack(this, SETTINGS_PARENT.install);
  }

  async renderAbout() {
    this.innerHTML = `
      ${subpageBar(t("settings.hub.about"), { backHref: SETTINGS_PARENT.about })}
      <div class="brand-lockup">
        ${brandMarkSvg({ idle: true })}
        ${brandWordmark()}
        <p class="brand-lockup__tagline">${t("settings.about.brand_tagline")}</p>
        <p class="brand-lockup__version">v${APP_VERSION}</p>
      </div>
      <div class="card">
        <p style="margin:0 0 0.6rem;">${t("settings.about.intro")}</p>
        <p style="margin:0;"><a href="#/settings?section=install">${t("install.howto_link")}</a> ${t("settings.about.install_tail")}</p>
      </div>
      <div class="card">
        <p style="margin:0;">${t("settings.about.opensource_pre")}<a href="https://ko-fi.com/fitguy" target="_blank" rel="noopener noreferrer">${t("settings.about.kofi_link")}</a> ${t("settings.about.kofi_post")}</p>
      </div>
      <div class="card methods-card">
        <h2 class="chart-title">${t("settings.about.methods")}</h2>
        <dl class="methods-list">
          <dt>BMR-MSJ</dt><dd>${t("settings.about.methods_bmr_msj")}</dd>
          <dt>BMR-KM</dt><dd>${t("settings.about.methods_bmr_km")}</dd>
          <dt>TDEE</dt><dd>${t("settings.about.methods_tdee")}</dd>
          <dt>CAL-ADJ</dt><dd>${t("settings.about.methods_cal_adj")}</dd>
          <dt>MACRO</dt><dd>${t("settings.about.methods_macro")}</dd>
          <dt>FCAST</dt><dd>${t("settings.about.methods_fcast")}</dd>
          <dt>ADAPT</dt><dd>${t("settings.about.methods_adapt")}</dd>
          <dt>US Navy BF%</dt><dd>${t("settings.about.methods_navy")}</dd>
          <dt>RFM BF%</dt><dd>${t("settings.about.methods_rfm")}</dd>
        </dl>
        <p style="color:var(--muted);font-size:0.85rem;margin:0.8rem 0 0;">${t("settings.about.register_pre")}<code>docs/CALCULATION_METHODS.md</code>${t("settings.about.register_post")}</p>
      </div>`;
    bindSubpageBack(this, SETTINGS_PARENT.about);
  }

  /** @param {string} message @param {"ok"|"err"|""} [kind] */
  setAiKeyFeedback(message, kind = "") {
    const el = /** @type {HTMLElement|null} */ (this.querySelector("#ai-key-feedback"));
    if (!el) return;
    el.textContent = message;
    el.className = kind ? `ai-key-feedback ai-key-feedback--${kind}` : "ai-key-feedback";
  }

  async onSaveAiKey(ev) {
    ev.preventDefault();
    const fd = new FormData(/** @type {HTMLFormElement} */ (ev.target));
    const provider = /** @type {any} */ (fd.get("provider"));
    const existing = await loadProviderKey(provider).catch(() => null);
    const typed = String(fd.get("apiKey") || "").trim();
    const apiKey = typed || existing?.apiKey || "";
    if (!apiKey) {
      this.setAiKeyFeedback(t("settings.ai.enter_key"), "err");
      return;
    }
    let model = String(fd.get("model") || "").trim();
    if (model === "__custom__") model = String(fd.get("modelCustom") || "").trim();
    model = resolveProviderModel(provider, model || existing?.model, "primary");
    let visionModel = String(fd.get("visionModel") || "").trim();
    if (visionModel === "__custom__") visionModel = String(fd.get("visionModelCustom") || "").trim();
    const baseUrl = String(fd.get("baseUrl") || "").trim();
    const allowInsecureHttp = fd.get("allowInsecureHttp") === "true";
    if (isInsecureHttpUrl(baseUrl) && !allowInsecureHttp) {
      this.setAiKeyFeedback(t("errors.insecure_http_blocked"), "err");
      return;
    }
    await saveProviderKey(provider, apiKey, {
      model: model || undefined,
      baseUrl: baseUrl || undefined,
      visionModel: visionModel || undefined,
    });
    await prefs.save({
      primaryAiProvider: provider,
      openrouterReasoningEffort: String(fd.get("reasoningEffort") || "auto"),
      allowInsecureHttp,
    });
    this._aiFlash = typed ? t("settings.ai.key_saved") : t("settings.ai.provider_updated");
    this.render();
  }

  async onTestAiKey() {
    const form = /** @type {HTMLFormElement|null} */ (this.querySelector("#ai-key-form"));
    if (!form) return;
    const fd = new FormData(form);
    const provider = String(fd.get("provider") || "");
    const existing = await loadProviderKey(/** @type {any} */ (provider)).catch(() => null);
    const apiKey = String(fd.get("apiKey") || "").trim() || existing?.apiKey || "";
    if (!apiKey) {
      this.setAiKeyFeedback(t("settings.ai.paste_key_test"), "err");
      return;
    }
    if (provider !== "gemini") {
      this.setAiKeyFeedback(t("settings.ai.quick_test_gemini_only"), "err");
      return;
    }
    const btn = /** @type {HTMLButtonElement|null} */ (this.querySelector("#ai-key-test"));
    if (btn) btn.disabled = true;
    this.setAiKeyFeedback(t("onboarding.ai.testing"));
    const result = await validateGeminiApiKey(apiKey);
    if (btn) btn.disabled = false;
    this.setAiKeyFeedback(result.ok ? t("onboarding.ai.key_works") : /** @type {{ok:false, message:string}} */ (result).message, result.ok ? "ok" : "err");
  }

  async onRemoveAiKey() {
    const el = /** @type {HTMLSelectElement|null} */ (this.querySelector("#ai-provider"));
    const provider = /** @type {any} */ (el?.value);
    if (!provider) return;
    const ok = await openConfirm({
      title: t("settings.ai.remove_key_title"),
      message: t("settings.ai.remove_key_message"),
      confirmLabel: t("day_types.remove"),
      danger: true,
    });
    if (!ok) return;
    await deleteProviderKey(provider);
    this._aiFlash = t("settings.ai.key_removed");
    this.render();
  }

  async onExportDiary() {
    const format = /** @type {HTMLSelectElement|null} */ (this.querySelector("#export-format"))?.value || "json";
    const range = /** @type {HTMLSelectElement|null} */ (this.querySelector("#export-range"))?.value || "all";
    const allEntries = await foodEntries.all();
    const entries = filterDiaryRange(allEntries, /** @type {any} */ (range));
    const prof = await profileStore.load();
    const dates = entries.map((e) => e.date).sort();
    const dateRange = { start: dates[0] ?? "", end: dates[dates.length - 1] ?? "" };
    const targets = prof ? dailyTargets(prof) : null;
    const journal = await goalJournal.all();
    const allNotes = await dailyNotes.all();
    const notes = allNotes
      .filter((n) => n.date >= dateRange.start && n.date <= dateRange.end)
      .map((n) => ({ date: n.date, text: n.text }));
    if (format === "csv") {
      await downloadText(exportDiaryCsv(entries), `Chompass-Food-Diary-${dateRange.start}_to_${dateRange.end}.csv`, "text/csv");
      return;
    }
    if (format === "md") {
      await downloadText(
        exportDiaryMarkdown(entries, dateRange, targets, notes),
        `Chompass-Food-Diary-${dateRange.start}_to_${dateRange.end}.md`,
        "text/markdown"
      );
      return;
    }
    /** @type {Record<string, {calories: number, proteinG: number, carbsG: number, fatG: number}>} */
    const targetsByDay = {};
    if (prof && targets) {
      // Day types (#60): journal-first (frozen actuals for past days), live
      // resolution for gaps/today — matches the Android DiaryExporter.
      const today = todayIso();
      const journalByDate = buildJournalByDate(journal);
      for (const e of entries) {
        if (!targetsByDay[e.date]) {
          targetsByDay[e.date] = resolveDayJournaled(journal, prof.macroPlan ?? null, targets, e.date, today, journalByDate).targets;
        }
      }
    }
    const untracked = await untrackedDays.all();
    const doc = exportDiary({ entries, targets: targetsByDay, dateRange, notes, untrackedDays: untracked });
    await downloadJson(doc, `Chompass-Food-Diary-${dateRange.start}_to_${dateRange.end}.json`);
  }

  async onExportBodyMetrics() {
    const format = /** @type {HTMLSelectElement|null} */ (this.querySelector("#body-format"))?.value || "json";
    const [w, bf, m] = await Promise.all([weights.all(), bodyFat.all(), measurements.all()]);
    if (format === "csv") {
      await downloadText(exportBodyMetricsCsv({ weights: w, bodyFat: bf, measurements: m }), "Chompass-Body-Metrics.csv", "text/csv");
      return;
    }
    const comp = await bodyComposition.all();
    const doc = exportBodyMetrics({ weights: w, bodyFat: bf, measurements: m, bodyComposition: comp });
    await downloadJson(doc, `Chompass-Weight-Import.json`);
  }

  async onImportDiary(ev) {
    const file = ev.target.files?.[0];
    if (!file) return;
    const status = this.querySelector("#import-status");
    try {
      const doc = parseJsonText(await file.text());
      const entries = importDiary(doc);
      await Promise.all(entries.map((e) => foodEntries.put(e)));
      const untracked = importDiaryUntracked(doc);
      await Promise.all(untracked.dates.map((date) => untrackedDays.put({
        date,
        kcal: untracked.kcalByDate[date] ?? null,
      })));
      if (status) status.textContent = t("settings.data.imported_entries", { count: entries.length });
    } catch (err) {
      if (status) status.textContent = t("settings.data.import_failed_msg", { msg: err.message });
    }
    ev.target.value = "";
  }

  async onImportBodyMetrics(ev) {
    const file = ev.target.files?.[0];
    if (!file) return;
    const status = this.querySelector("#import-status");
    try {
      const doc = parseJsonText(await file.text());
      const { weights: w, bodyFat: bf, measurements: m, bodyComposition: comp } = await importBodyMetrics(doc);
      await Promise.all([
        ...w.map((r) => weights.put(r)),
        ...bf.map((r) => bodyFat.put(r)),
        ...m.map((r) => measurements.put(r)),
        ...comp.map((r) => bodyComposition.put(r)),
      ]);
      if (status) status.textContent = t("settings.data.imported_body", { weights: w.length, bodyFat: bf.length, measurements: m.length });
    } catch (err) {
      if (status) status.textContent = t("settings.data.import_failed_msg", { msg: err.message });
    }
    ev.target.value = "";
  }
}

customElements.define("settings-view", SettingsView);

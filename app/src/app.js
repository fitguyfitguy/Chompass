// @ts-check
// Only the default route (Home/diary) loads eagerly. Every other view is
// dynamic-imported by its route in render(), so first paint on Home does not
// download settings/coach/progress/onboarding/barcode code. entry-form is
// pulled in by diary-view itself; its route loader below is then a cache hit.
import "./components/diary-view.js";
import { removeFillGapsBanner } from "./components/fill-gaps-view.js";
import { prefs, profile } from "./lib/db.js";
import { initInstallPrompt, maybeShowInstallBanner } from "./lib/install-prompt.js";
import { initUpdatePrompt } from "./lib/update-prompt.js";
import { activateFromPrefs, t } from "./lib/i18n/index.js";
import { maybeAutoSyncWebDav } from "./lib/sync.js";
import { refreshGoalJournal } from "./lib/goal-journal-store.js";

const view = document.getElementById("view");
const nav = document.getElementById("bottom-nav");
const navLinks = () => document.querySelectorAll(".bottom-nav a");

function applyNavLabels() {
  const labels = {
    home: t("nav.home"),
    progress: t("nav.progress"),
    coach: t("nav.coach"),
    settings: t("nav.settings"),
  };
  navLinks().forEach((a) => {
    const href = a.getAttribute("href") || "";
    const tab = href.replace("#/", "");
    const label = labels[tab];
    if (!label) return;
    // Keep the M3 pill wrapper (and its icon) when relabeling the anchor.
    const pill = a.querySelector(".nav-pill");
    const icon = a.querySelector("svg");
    a.textContent = "";
    if (pill) {
      if (icon) pill.appendChild(icon);
      a.appendChild(pill);
    } else if (icon) {
      a.appendChild(icon);
    }
    a.appendChild(document.createTextNode(` ${label}`));
  });
  if (nav) nav.setAttribute("aria-label", t("a11y.primary_nav"));
}

const ROUTES = {
  home: { tag: "<diary-view></diary-view>", load: () => import("./components/diary-view.js") },
  diary: { tag: "<diary-view></diary-view>", load: () => import("./components/diary-view.js") },
  entry: { tag: "<entry-form></entry-form>", load: () => import("./components/entry-form.js") },
  analyze: { tag: "<analyze-view></analyze-view>", load: () => import("./components/analyze-view.js") },
  coach: { tag: "<coach-view></coach-view>", load: () => import("./components/coach-view.js") },
  scan: { tag: "<barcode-scanner></barcode-scanner>", load: () => import("./components/barcode-scanner.js") },
  progress: { tag: "<progress-view></progress-view>", load: () => import("./components/progress-view.js") },
  settings: { tag: "<settings-view></settings-view>", load: () => import("./components/settings-view.js") },
  onboarding: { tag: "<onboarding-view></onboarding-view>", load: () => import("./components/onboarding-view.js") },
  measurements: { tag: "<measurements-view></measurements-view>", load: () => import("./components/measurements-view.js") },
  "add-meal": { tag: "<add-meal-view></add-meal-view>", load: () => import("./components/add-meal-view.js") },
};

const HIDE_NAV = new Set(["entry", "analyze", "scan", "onboarding", "measurements", "add-meal"]);

function currentRoute() {
  const hash = location.hash.replace(/^#\//, "");
  const [segment] = hash.split(/[/?]/);
  if (segment === "entry" || hash.startsWith("entry/")) return "entry";
  if (segment === "add-meal") return "add-meal";
  return segment in ROUTES ? segment : "home";
}

async function applyThemeAndLocale(prefetched = null) {
  const p = prefetched ?? (await prefs.load());
  await activateFromPrefs(p);
  applyNavLabels();
  // Codeberg #20: coach tab hidden when the tab toggle or the master
  // AI-features switch is off; the route redirect below lands on Home.
  const coachLink = document.getElementById("nav-coach");
  if (coachLink) coachLink.hidden = p.coachTabEnabled === false || p.aiFeaturesEnabled === false;
  const root = document.documentElement;
  if (p.theme === "system") root.removeAttribute("data-theme");
  else root.setAttribute("data-theme", p.theme);
  // Android default accent is plum; "system" follows the palette, and the CSS default is plum.
  if (p.accent && p.accent !== "plum" && p.accent !== "system") root.setAttribute("data-accent", p.accent);
  else root.removeAttribute("data-accent");
  // Browser/PWA chrome follows the ground, not the accent: a plum status bar on
  // a cream page (or a stale teal one) is the mismatch users see first.
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute("content", getComputedStyle(root).getPropertyValue("--bg").trim() || "#170e16");
}

async function ensureOnboarding(prefetched = null) {
  const p = prefetched ?? (await prefs.load());
  const route = currentRoute();
  if (!p.onboardingComplete) {
    const existing = await profile.load();
    if (existing) {
      await prefs.save({ onboardingComplete: true });
      return true;
    }
    if (route !== "onboarding") {
      location.hash = "#/onboarding";
      return false;
    }
  }
  return true;
}

let renderToken = 0;

async function render() {
  const myToken = ++renderToken;
  const appPrefs = await prefs.load();
  await applyThemeAndLocale(appPrefs);
  const ok = await ensureOnboarding(appPrefs);
  if (!ok && currentRoute() !== "onboarding") return;

  const route = currentRoute();
  // Codeberg #20: with the coach tab or AI features off, a stale #/coach
  // deep link (or tab hidden mid-session) lands on Home like on Android.
  if (route === "coach") {
    if (appPrefs.coachTabEnabled === false || appPrefs.aiFeaturesEnabled === false) {
      location.hash = "#/home";
      return;
    }
  }
  document.body.classList.toggle("hide-nav", HIDE_NAV.has(route));
  // The fill-gaps banner belongs to Home: left mounted, its fixed strip
  // covers the Save button of subpages (Codeberg #181).
  if (route !== "home" && route !== "diary") removeFillGapsBanner();
  try {
    await ROUTES[route].load();
  } catch {
    if (renderToken !== myToken) return;
    // Without this a failed chunk import (offline, stale shell) leaves the
    // previous view mounted with no sign anything went wrong.
    view.innerHTML = `<div class="empty-state"><p>${t("error.load_failed")}</p><button type="button" class="btn" data-route-retry>${t("action.retry")}</button></div>`;
    view.querySelector("[data-route-retry]")?.addEventListener("click", () => {
      render();
    });
    return;
  }
  // A newer render (rapid hash change) superseded this one while loading.
  if (renderToken !== myToken) return;
  view.innerHTML = ROUTES[route].tag;
  navLinks().forEach((a) => {
    const href = a.getAttribute("href") || "";
    const tab = href.replace("#/", "");
    const isCurrent =
      (tab === "home" && (route === "home" || route === "diary")) ||
      href === `#/${route}`;
    if (isCurrent) a.setAttribute("aria-current", "page");
    else a.removeAttribute("aria-current");
  });
  if (nav) nav.hidden = HIDE_NAV.has(route);
  if (route === "onboarding") {
    document.querySelector(".install-banner")?.remove();
  } else {
    maybeShowInstallBanner();
  }
}

window.addEventListener("hashchange", () => {
  render();
});
window.addEventListener("chompass-prefs-changed", () => {
  applyThemeAndLocale().then(() => {
    // Re-render so localized templates pick up the new locale.
    render();
  });
});

if (!location.hash || location.hash === "#/") location.hash = "#/home";
// Dev seed code loads only when the URL asks for it (?seed=1 in the hash),
// never on a normal boot.
const seedPromise = location.hash.includes("seed=1")
  ? import("./lib/dev-seed.js").then((m) => m.maybeSeedFromUrl())
  : Promise.resolve();
seedPromise
  .then(render)
  // App-start journal trigger (#60): gap-fill days missed while the app was
  // closed; no-op while the day plan is off.
  .then(() => refreshGoalJournal().catch(() => null))
  .then(() => maybeAutoSyncWebDav().catch(() => null));

if ("serviceWorker" in navigator) {
  window.addEventListener("load", () => {
    navigator.serviceWorker
      .register("./sw.js")
      .then((registration) => initUpdatePrompt(registration))
      .catch((err) => {
        console.error("Service worker registration failed", err);
      });
  });
}

initInstallPrompt();

// Preload the two most likely next views after first paint, keeping taps instant without competing with the Home load.
const preloadIdle = () => {
  ROUTES.progress.load().catch(() => {});
  ROUTES.entry.load().catch(() => {});
  // No native BarcodeDetector means zxing wasm is the only scanner. Fetch
  // it here (the service worker runtime-caches it) so the first scan works
  // offline instead of needing the network in a shop.
  if (!("BarcodeDetector" in window)) {
    // Wait until a service worker controls this page before fetching. On a
    // first install this idle callback fires about 120 ms after first paint,
    // before activation and claim, so an immediate fetch would bypass the
    // worker and land only in the HTTP cache, leaving the first offline scan
    // with no reader. ready resolves at activation; the controller arrives
    // with the activate handler's clients.claim(). Time out into the fetch
    // anyway: later launches start controlled and retry via this same idle.
    (async () => {
      if ("serviceWorker" in navigator) {
        await navigator.serviceWorker.ready;
        if (!navigator.serviceWorker.controller) {
          await Promise.race([
            new Promise((resolve) => {
              navigator.serviceWorker.addEventListener(
                "controllerchange",
                () => resolve(undefined),
                { once: true },
              );
            }),
            new Promise((resolve) => setTimeout(() => resolve(undefined), 10000)),
          ]);
        }
      }
      const m = await import("./lib/barcode-detect.js");
      await m.precacheWasmReader();
    })().catch(() => {});
  }
};
if (typeof requestIdleCallback === "function") requestIdleCallback(preloadIdle, { timeout: 3000 });
else setTimeout(preloadIdle, 1500);

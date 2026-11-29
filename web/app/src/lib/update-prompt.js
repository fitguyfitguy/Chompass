// @ts-check
// Surfaces a toast when a new service worker has installed and is waiting,
// so a stale open tab can hard-reload onto the new version deliberately
// instead of the SW silently taking over mid-session (see sw.js). User data
// lives in IndexedDB, never in the SW cache, so this reload never loses data.
import { t } from "./i18n/index.js";

let reloadTriggered = false;

/**
 * @param {ServiceWorkerRegistration} registration
 */
export function initUpdatePrompt(registration) {
  if (registration.waiting && navigator.serviceWorker.controller) {
    showUpdateToast(registration.waiting);
  }

  registration.addEventListener("updatefound", () => {
    const installing = registration.installing;
    if (!installing) return;
    installing.addEventListener("statechange", () => {
      // "installed" + an existing controller means this is an update, not
      // the first-ever install (which has no controller yet).
      if (installing.state === "installed" && navigator.serviceWorker.controller) {
        showUpdateToast(installing);
      }
    });
  });

  navigator.serviceWorker.addEventListener("controllerchange", () => {
    if (reloadTriggered) location.reload();
  });

  // Chromium only checks sw.js for changes on navigation or ~daily; nudge it
  // whenever the tab regains focus so a long-lived open tab still notices.
  document.addEventListener("visibilitychange", () => {
    if (document.visibilityState === "visible") registration.update().catch(() => {});
  });
}

/**
 * Ask the waiting worker which version it caches, so the toast can name the
 * update. Resolves null when the worker cannot answer (the toast then keeps
 * its plain text).
 * @param {ServiceWorker} worker
 * @returns {Promise<string|null>}
 */
function requestVersion(worker) {
  return new Promise((resolve) => {
    /** @param {MessageEvent} event */
    const onMessage = (event) => {
      if (event.source !== worker) return;
      const data = event.data;
      if (!data || data.type !== "version") return;
      finish(typeof data.version === "string" ? data.version : null);
    };
    /** @param {string|null} value */
    const finish = (value) => {
      window.clearTimeout(timer);
      navigator.serviceWorker.removeEventListener("message", onMessage);
      resolve(value);
    };
    const timer = window.setTimeout(() => finish(null), 1500);
    navigator.serviceWorker.addEventListener("message", onMessage);
    worker.postMessage({ type: "get-version" });
  });
}

/**
 * @param {ServiceWorker} worker
 */
function showUpdateToast(worker) {
  const existing = document.querySelector(".update-toast");
  if (existing) return;

  const toast = document.createElement("div");
  toast.className = "update-toast";
  toast.setAttribute("role", "status");
  toast.innerHTML = `
    <div class="update-toast__text">
      <span>${t("update.ready")}</span>
      <span class="update-toast__version"></span>
    </div>
    <div class="update-toast__actions">
      <button type="button" class="btn btn--primary update-toast__reload">${t("update.reload")}</button>
      <button type="button" class="update-toast__dismiss" aria-label="${t("install.dismiss")}">✕</button>
    </div>
  `;

  const versionEl = toast.querySelector(".update-toast__version");
  if (versionEl) {
    void requestVersion(worker).then((version) => {
      if (version) versionEl.textContent = `v${version}`;
    });
  }

  toast.querySelector(".update-toast__dismiss")?.addEventListener("click", () => {
    document.body.classList.remove("update-toast-open");
    toast.remove();
  });
  toast.querySelector(".update-toast__reload")?.addEventListener("click", () => {
    reloadTriggered = true;
    document.body.classList.remove("update-toast-open");
    worker.postMessage("SKIP_WAITING");
  });

  document.body.appendChild(toast);
  document.body.classList.add("update-toast-open");
}

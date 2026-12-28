package `in`.satishyadav.setulan.data.session

import `in`.satishyadav.setulan.data.model.ThemePalette

/**
 * Generates a single, lightweight, zero-external-dependency HTML/CSS/JS Web Portal
 * styled dynamically in the active SetuLAN palette (Dark Coffee & Latte or Slate Blue & Gray).
 *
 * Works completely offline on any local Wi-Fi router (Windows PC, Mac, iPhone, Android).
 */
@Suppress("LargeClass")
object WebPortalHtml {

    private data class PortalColors(
        val bg: String,
        val surface: String,
        val card: String,
        val text: String,
        val muted: String,
        val primary: String,
        val onPrimary: String,
        val outline: String,
        val danger: String,
        val success: String
    )

    private fun colorsFor(palette: ThemePalette, isDark: Boolean): PortalColors = when (palette) {
        ThemePalette.COFFEE_LATTE -> if (isDark) {
            PortalColors(
                bg = "#1C1412",
                surface = "#2A1F1C",
                card = "#241A17",
                text = "#EFE5DC",
                muted = "#BFAEA0",
                primary = "#D4A373",
                onPrimary = "#241610",
                outline = "#4A3933",
                danger = "#C85A48",
                success = "#7FB386"
            )
        } else {
            PortalColors(
                bg = "#F6EFEA",
                surface = "#EDE2D8",
                card = "#FAF6F2",
                text = "#2B1B17",
                muted = "#6B534A",
                primary = "#5D4037",
                onPrimary = "#FAF6F2",
                outline = "#D1BFAF",
                danger = "#B54332",
                success = "#3E6B48"
            )
        }

        ThemePalette.SLATE_BLUE -> if (isDark) {
            PortalColors(
                bg = "#0F172A",
                surface = "#1E293B",
                card = "#162032",
                text = "#F1F5F9",
                muted = "#94A3B8",
                primary = "#60A5FA",
                onPrimary = "#0B1526",
                outline = "#334155",
                danger = "#EF4444",
                success = "#4ADE80"
            )
        } else {
            PortalColors(
                bg = "#F1F5F9",
                surface = "#E2E8F0",
                card = "#F8FAFC",
                text = "#0F172A",
                muted = "#475569",
                primary = "#334155",
                onPrimary = "#F8FAFC",
                outline = "#CBD5E1",
                danger = "#DC2626",
                success = "#15803D"
            )
        }
    }

    @Suppress("LongMethod")
    fun render(palette: ThemePalette, isDark: Boolean): String {
        val c = colorsFor(palette, isDark)
        return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1" />
<title>SetuLAN • Local Transfer</title>
<style>
  :root {
    --bg: ${c.bg};
    --surface: ${c.surface};
    --card: ${c.card};
    --text: ${c.text};
    --muted: ${c.muted};
    --primary: ${c.primary};
    --on-primary: ${c.onPrimary};
    --outline: ${c.outline};
    --danger: ${c.danger};
    --success: ${c.success};
  }
  * { box-sizing: border-box; }
  html, body {
    margin: 0; padding: 0; min-height: 100%;
    background: var(--bg); color: var(--text);
    font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
    -webkit-font-smoothing: antialiased;
  }
  body { display: flex; flex-direction: column; min-height: 100vh; }
  .shell { flex: 1; width: 100%; max-width: 760px; margin: 0 auto; padding: 18px 16px 24px; }
  header {
    display: flex; align-items: center; justify-content: space-between;
    gap: 12px; margin-bottom: 18px;
  }
  .brand { display: flex; align-items: center; gap: 10px; }
  .logo {
    width: 38px; height: 38px; border-radius: 12px;
    background: var(--primary); color: var(--on-primary);
    display: grid; place-items: center; font-weight: 800; font-size: 16px;
  }
  .brand h1 { margin: 0; font-size: 20px; letter-spacing: -0.02em; }
  .brand small { color: var(--muted); font-size: 12px; display: block; }
  .header-right { display: flex; align-items: center; gap: 8px; }
  .pill {
    display: inline-flex; align-items: center; gap: 6px;
    padding: 5px 11px; border-radius: 999px;
    background: var(--surface); border: 1px solid var(--outline);
    font-size: 12px; font-weight: 600; color: var(--muted);
    white-space: nowrap;
  }
  .pill .dot { width: 8px; height: 8px; border-radius: 50%; background: var(--success); }
  .card {
    background: var(--surface); border: 1px solid var(--outline);
    border-radius: 18px; padding: 20px;
  }
  .pin-wrap { max-width: 380px; margin: 44px auto 0; text-align: center; }
  .pin-wrap h2 { margin: 0 0 6px; font-size: 20px; }
  .pin-wrap p { margin: 0 0 18px; color: var(--muted); font-size: 14px; }
  .pin-row { display: flex; justify-content: center; gap: 10px; margin-bottom: 16px; }
  .pin-digit {
    width: 56px; height: 64px; border-radius: 14px;
    border: 2px solid var(--outline); background: var(--card); color: var(--text);
    font-size: 26px; font-weight: 800; text-align: center;
    font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
    outline: none; transition: border-color 0.15s;
  }
  .pin-digit:focus { border-color: var(--primary); }
  .btn {
    display: inline-flex; align-items: center; justify-content: center; gap: 6px;
    padding: 10px 16px; border-radius: 12px; border: 1px solid transparent;
    font-size: 14px; font-weight: 600; cursor: pointer; text-decoration: none;
    transition: opacity 0.15s, transform 0.08s;
  }
  .btn:active { transform: scale(0.98); }
  .btn:disabled { opacity: 0.5; cursor: not-allowed; }
  .btn-primary { background: var(--primary); color: var(--on-primary); }
  .btn-secondary { background: var(--card); color: var(--text); border-color: var(--outline); }
  .btn-danger { background: var(--danger); color: #fff; }
  .btn-sm { padding: 7px 11px; font-size: 12px; border-radius: 10px; }
  .btn-full { width: 100%; }
  .msg {
    margin-top: 12px; padding: 10px 12px; border-radius: 12px;
    font-size: 13px; text-align: left; display: none;
  }
  .msg.show { display: block; }
  .msg.error { background: rgba(200,90,72,0.16); border: 1px solid var(--danger); color: var(--text); }
  .msg.ok { background: rgba(127,179,134,0.18); border: 1px solid var(--success); color: var(--text); }
  .tabs {
    display: grid; grid-template-columns: 1fr 1fr; gap: 6px;
    background: var(--surface); border: 1px solid var(--outline);
    padding: 5px; border-radius: 14px; margin-bottom: 14px;
  }
  .tab-btn {
    padding: 10px 12px; border: none; border-radius: 10px;
    background: transparent; color: var(--muted);
    font-size: 14px; font-weight: 700; cursor: pointer;
  }
  .tab-btn.active { background: var(--primary); color: var(--on-primary); }
  .panel { display: none; }
  .panel.active { display: block; }
  .toolbar {
    display: flex; align-items: center; justify-content: space-between;
    flex-wrap: wrap; gap: 8px; margin-bottom: 12px;
  }
  .crumbs {
    display: flex; align-items: center; flex-wrap: wrap; gap: 6px;
    font-size: 13px; color: var(--muted);
  }
  .crumb-btn {
    background: var(--card); border: 1px solid var(--outline); color: var(--text);
    padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; cursor: pointer;
  }
  .list { display: flex; flex-direction: column; gap: 8px; }
  .item {
    display: flex; align-items: center; justify-content: space-between; gap: 12px;
    background: var(--card); border: 1px solid var(--outline);
    border-radius: 14px; padding: 12px 14px;
  }
  .item-info { min-width: 0; flex: 1; }
  .item-name {
    font-size: 14px; font-weight: 600;
    overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
  }
  .item-meta { font-size: 12px; color: var(--muted); margin-top: 2px; }
  .item-actions { display: flex; align-items: center; gap: 6px; flex-shrink: 0; }
  .empty {
    text-align: center; padding: 28px 16px; color: var(--muted);
    background: var(--card); border: 1px dashed var(--outline); border-radius: 14px;
    font-size: 14px;
  }
  .dropzone {
    border: 2px dashed var(--outline); border-radius: 16px;
    background: var(--card); padding: 30px 18px; text-align: center;
    cursor: pointer; transition: border-color 0.15s, background 0.15s;
  }
  .dropzone.drag { border-color: var(--primary); }
  .dropzone h3 { margin: 0 0 6px; font-size: 16px; }
  .dropzone p { margin: 0 0 14px; font-size: 13px; color: var(--muted); }
  .chips { display: flex; justify-content: center; flex-wrap: wrap; gap: 6px; margin-top: 12px; }
  .chip {
    padding: 3px 9px; border-radius: 999px; font-size: 11px; font-weight: 600;
    background: var(--surface); border: 1px solid var(--outline); color: var(--muted);
  }
  .progress-card {
    margin-top: 14px; padding: 14px; border-radius: 14px;
    background: var(--card); border: 1px solid var(--primary);
    display: none;
  }
  .progress-card.show { display: block; }
  .progress-top {
    display: flex; justify-content: space-between; align-items: center; gap: 8px;
    margin-bottom: 8px;
  }
  .progress-bar-bg {
    height: 8px; border-radius: 999px; background: var(--surface); overflow: hidden;
  }
  .progress-bar-fill {
    height: 100%; width: 0%; background: var(--primary); transition: width 0.12s linear;
  }
  .hidden { display: none !important; }
  footer {
    text-align: center; padding: 14px 16px 20px;
    color: var(--muted); font-size: 12px;
  }
  footer a { color: var(--primary); text-decoration: none; font-weight: 600; }
  @media (max-width: 520px) {
    .item { flex-direction: column; align-items: stretch; }
    .item-actions { justify-content: flex-end; }
    .pin-digit { width: 50px; height: 58px; }
  }
</style>
</head>
<body>
<div class="shell">
  <header>
    <div class="brand">
      <div class="logo">SL</div>
      <div>
        <h1>SetuLAN</h1>
        <small>Local Wi-Fi File Transfer</small>
      </div>
    </div>
    <div class="header-right">
      <span id="statusPill" class="pill hidden"><span class="dot"></span><span id="timerText">05:00</span></span>
      <button id="signOutBtn" class="btn btn-secondary btn-sm hidden" type="button">Lock</button>
    </div>
  </header>

  <!-- Step 1: 4-Digit PIN Unlock Screen -->
  <section id="pinView" class="card pin-wrap">
    <h2>Enter 4-Digit PIN</h2>
    <p>Check your Android device screen to unlock this local session.</p>
    <form id="pinForm" autocomplete="off">
      <div class="pin-row">
        <input class="pin-digit" inputmode="numeric" maxlength="1" aria-label="PIN digit 1" />
        <input class="pin-digit" inputmode="numeric" maxlength="1" aria-label="PIN digit 2" />
        <input class="pin-digit" inputmode="numeric" maxlength="1" aria-label="PIN digit 3" />
        <input class="pin-digit" inputmode="numeric" maxlength="1" aria-label="PIN digit 4" />
      </div>
      <button id="unlockBtn" class="btn btn-primary btn-full" type="submit">Unlock Session</button>
    </form>
    <div id="pinMsg" class="msg error" role="alert"></div>
  </section>

  <!-- Step 2: Strict Two-Tab Portal -->
  <section id="portalView" class="hidden">
    <nav class="tabs" role="tablist" aria-label="Transfer Mode">
      <button id="tabDownload" class="tab-btn active" type="button" role="tab" aria-selected="true">Download</button>
      <button id="tabUpload" class="tab-btn" type="button" role="tab" aria-selected="false">Upload</button>
    </nav>

    <!-- Tab 1: Download ONLY -->
    <div id="panelDownload" class="card panel active" role="tabpanel">
      <div class="toolbar">
        <div id="crumbs" class="crumbs"></div>
        <div style="display:flex;gap:6px;flex-wrap:wrap;">
          <button id="backFolderBtn" class="btn btn-secondary btn-sm hidden" type="button">&larr; Back</button>
          <button id="zipFolderBtn" class="btn btn-primary btn-sm hidden" type="button">Download Folder as ZIP</button>
          <button id="refreshBtn" class="btn btn-secondary btn-sm" type="button">Refresh</button>
        </div>
      </div>
      <div id="downloadList" class="list"></div>
      <div id="downloadMsg" class="msg" role="status"></div>
    </div>

    <!-- Tab 2: Upload ONLY -->
    <div id="panelUpload" class="card panel" role="tabpanel">
      <input id="fileInput" type="file" multiple class="hidden"
             accept="image/*,video/*,application/pdf,application/zip,application/x-zip-compressed,application/vnd.android.package-archive,.apk,.txt,text/plain" />
      <div id="dropzone" class="dropzone" tabindex="0" role="button" aria-label="Choose or drop files to upload">
        <h3>Drop files here or click to browse</h3>
        <p>Files stream straight to <strong>Downloads/SetuLAN/</strong> on Android with zero RAM buffering.</p>
        <span class="btn btn-primary">Choose Files</span>
        <div class="chips">
          <span class="chip">Photos</span>
          <span class="chip">Videos</span>
          <span class="chip">PDF</span>
          <span class="chip">APK</span>
          <span class="chip">ZIP</span>
          <span class="chip">.txt</span>
        </div>
      </div>

      <div id="uploadProgressCard" class="progress-card">
        <div class="progress-top">
          <div style="min-width:0;flex:1;">
            <div id="uploadFileName" class="item-name">Uploading…</div>
            <div id="uploadStats" class="item-meta">0% • 0.0 MB/s</div>
          </div>
          <button id="cancelUploadBtn" class="btn btn-danger btn-sm" type="button">Cancel</button>
        </div>
        <div class="progress-bar-bg">
          <div id="uploadBar" class="progress-bar-fill"></div>
        </div>
      </div>
      <div id="uploadMsg" class="msg" role="status"></div>
    </div>
  </section>
</div>

<footer>
  Built by Satish Yadav &bull; <a href="https://www.satishyadav.in" target="_blank" rel="noopener noreferrer">satishyadav.in</a>
</footer>

<script>
(function() {
  "use strict";
  let token = "";
  let currentFolderId = null;
  let currentFolderName = "";
  let currentSubPath = "";
  let lockoutTimer = null;
  let heartbeatTimer = null;
  let countdownTimer = null;
  let remainingSeconds = 300;
  let activeXhr = null;

  const pinView = document.getElementById("pinView");
  const portalView = document.getElementById("portalView");
  const statusPill = document.getElementById("statusPill");
  const timerText = document.getElementById("timerText");
  const signOutBtn = document.getElementById("signOutBtn");
  const pinForm = document.getElementById("pinForm");
  const pinDigits = Array.from(document.querySelectorAll(".pin-digit"));
  const unlockBtn = document.getElementById("unlockBtn");
  const pinMsg = document.getElementById("pinMsg");

  const tabDownload = document.getElementById("tabDownload");
  const tabUpload = document.getElementById("tabUpload");
  const panelDownload = document.getElementById("panelDownload");
  const panelUpload = document.getElementById("panelUpload");

  const crumbs = document.getElementById("crumbs");
  const backFolderBtn = document.getElementById("backFolderBtn");
  const zipFolderBtn = document.getElementById("zipFolderBtn");
  const refreshBtn = document.getElementById("refreshBtn");
  const downloadList = document.getElementById("downloadList");
  const downloadMsg = document.getElementById("downloadMsg");

  const fileInput = document.getElementById("fileInput");
  const dropzone = document.getElementById("dropzone");
  const uploadProgressCard = document.getElementById("uploadProgressCard");
  const uploadFileName = document.getElementById("uploadFileName");
  const uploadStats = document.getElementById("uploadStats");
  const uploadBar = document.getElementById("uploadBar");
  const cancelUploadBtn = document.getElementById("cancelUploadBtn");
  const uploadMsg = document.getElementById("uploadMsg");

  function fmtSize(bytes) {
    if (!bytes || bytes <= 0) return "0 B";
    const units = ["B", "KB", "MB", "GB", "TB"];
    let v = bytes, i = 0;
    while (v >= 1024 && i < units.length - 1) { v /= 1024; i++; }
    return (i === 0 ? v : v.toFixed(1)) + " " + units[i];
  }

  function fmtTimer(sec) {
    const s = Math.max(0, sec | 0);
    const m = Math.floor(s / 60);
    const r = s % 60;
    return String(m).padStart(2, "0") + ":" + String(r).padStart(2, "0");
  }

  function showMsg(el, text, isError) {
    el.textContent = text;
    el.className = "msg show " + (isError ? "error" : "ok");
  }

  function clearMsg(el) {
    el.textContent = "";
    el.className = "msg";
  }

  function lockSession(reason) {
    if (activeXhr) { activeXhr.abort(); activeXhr = null; }
    clearInterval(heartbeatTimer); heartbeatTimer = null;
    clearInterval(countdownTimer); countdownTimer = null;
    token = "";
    currentFolderId = null;
    currentSubPath = "";
    portalView.classList.add("hidden");
    statusPill.classList.add("hidden");
    signOutBtn.classList.add("hidden");
    pinView.classList.remove("hidden");
    pinDigits.forEach(d => d.value = "");
    if (reason) showMsg(pinMsg, reason, true);
    setTimeout(() => pinDigits[0].focus(), 60);
  }

  function authHeaders() {
    return { "Authorization": "Bearer " + token };
  }

  function startLockout(seconds) {
    clearInterval(lockoutTimer);
    let left = seconds;
    unlockBtn.disabled = true;
    showMsg(pinMsg, "Too many failed attempts. Pairing locked for " + left + "s.", true);
    lockoutTimer = setInterval(() => {
      left--;
      if (left <= 0) {
        clearInterval(lockoutTimer);
        lockoutTimer = null;
        unlockBtn.disabled = false;
        clearMsg(pinMsg);
      } else {
        showMsg(pinMsg, "Too many failed attempts. Pairing locked for " + left + "s.", true);
      }
    }, 1000);
  }

  pinDigits.forEach((input, idx) => {
    input.addEventListener("input", () => {
      input.value = input.value.replace(/\D/g, "").slice(0, 1);
      if (input.value && idx < pinDigits.length - 1) pinDigits[idx + 1].focus();
    });
    input.addEventListener("keydown", (e) => {
      if (e.key === "Backspace" && !input.value && idx > 0) pinDigits[idx - 1].focus();
    });
    input.addEventListener("paste", (e) => {
      const text = (e.clipboardData || window.clipboardData).getData("text").replace(/\D/g, "").slice(0, 4);
      if (!text) return;
      e.preventDefault();
      text.split("").forEach((ch, i) => { if (pinDigits[i]) pinDigits[i].value = ch; });
      if (pinDigits[Math.min(text.length, 3)]) pinDigits[Math.min(text.length, 3)].focus();
    });
  });

  pinForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    const pin = pinDigits.map(d => d.value).join("");
    if (pin.length !== 4) {
      showMsg(pinMsg, "Please enter all 4 digits of the Session PIN.", true);
      return;
    }
    unlockBtn.disabled = true;
    clearMsg(pinMsg);
    try {
      const res = await fetch("/api/pair", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ pin })
      });
      const data = await res.json().catch(() => ({}));
      if (res.status === 429) {
        startLockout(data.retryAfterSeconds || 30);
        return;
      }
      if (!res.ok) {
        unlockBtn.disabled = false;
        const left = typeof data.attemptsRemaining === "number"
          ? " (" + data.attemptsRemaining + " attempt(s) remaining)"
          : "";
        showMsg(pinMsg, "Invalid PIN" + left + ". Check your phone screen and try again.", true);
        pinDigits.forEach(d => d.value = "");
        pinDigits[0].focus();
        return;
      }
      token = data.token;
      remainingSeconds = data.expiresInSeconds || 300;
      unlockBtn.disabled = false;
      pinView.classList.add("hidden");
      portalView.classList.remove("hidden");
      statusPill.classList.remove("hidden");
      signOutBtn.classList.remove("hidden");
      timerText.textContent = fmtTimer(remainingSeconds);
      startTimers();
      switchTab("download");
      loadRootFiles();
    } catch (err) {
      unlockBtn.disabled = false;
      showMsg(pinMsg, "Cannot reach the Android device. Check you are on the same Wi-Fi.", true);
    }
  });

  function startTimers() {
    clearInterval(countdownTimer);
    clearInterval(heartbeatTimer);
    countdownTimer = setInterval(() => {
      remainingSeconds = Math.max(0, remainingSeconds - 1);
      timerText.textContent = fmtTimer(remainingSeconds);
      if (remainingSeconds <= 0) {
        lockSession("Session timed out after 5 minutes of inactivity.");
      }
    }, 1000);
    heartbeatTimer = setInterval(async () => {
      if (!token) return;
      try {
        const res = await fetch("/api/heartbeat", { method: "POST", headers: authHeaders() });
        if (res.status === 401) {
          lockSession("Session ended or timed out.");
          return;
        }
        const data = await res.json().catch(() => ({}));
        if (typeof data.remainingSeconds === "number") {
          remainingSeconds = data.remainingSeconds;
          timerText.textContent = fmtTimer(remainingSeconds);
        }
      } catch (_) {}
    }, 20000);
  }

  signOutBtn.addEventListener("click", async () => {
    const oldToken = token;
    lockSession("Session locked.");
    if (oldToken) {
      fetch("/api/logout", { method: "POST", headers: { "Authorization": "Bearer " + oldToken } }).catch(() => {});
    }
  });

  function switchTab(tab) {
    const dl = tab === "download";
    tabDownload.classList.toggle("active", dl);
    tabDownload.setAttribute("aria-selected", String(dl));
    tabUpload.classList.toggle("active", !dl);
    tabUpload.setAttribute("aria-selected", String(!dl));
    panelDownload.classList.toggle("active", dl);
    panelUpload.classList.toggle("active", !dl);
  }

  tabDownload.addEventListener("click", () => switchTab("download"));
  tabUpload.addEventListener("click", () => switchTab("upload"));

  function renderBreadcrumbs() {
    crumbs.innerHTML = "";
    const rootBtn = document.createElement("button");
    rootBtn.type = "button";
    rootBtn.className = "crumb-btn";
    rootBtn.textContent = "Shared Root";
    rootBtn.addEventListener("click", () => loadRootFiles());
    crumbs.appendChild(rootBtn);

    if (currentFolderId) {
      const sep = document.createElement("span");
      sep.textContent = "/";
      crumbs.appendChild(sep);

      const folderBtn = document.createElement("button");
      folderBtn.type = "button";
      folderBtn.className = "crumb-btn";
      folderBtn.textContent = currentFolderName;
      folderBtn.addEventListener("click", () => browseFolder(currentFolderId, ""));
      crumbs.appendChild(folderBtn);

      if (currentSubPath) {
        const parts = currentSubPath.split("/").filter(Boolean);
        let acc = "";
        parts.forEach((seg) => {
          acc = acc ? acc + "/" + seg : seg;
          const target = acc;
          const s = document.createElement("span");
          s.textContent = "/";
          crumbs.appendChild(s);
          const b = document.createElement("button");
          b.type = "button";
          b.className = "crumb-btn";
          b.textContent = seg;
          b.addEventListener("click", () => browseFolder(currentFolderId, target));
          crumbs.appendChild(b);
        });
      }
      backFolderBtn.classList.remove("hidden");
      zipFolderBtn.classList.remove("hidden");
    } else {
      backFolderBtn.classList.add("hidden");
      zipFolderBtn.classList.add("hidden");
    }
  }

  backFolderBtn.addEventListener("click", () => {
    if (!currentFolderId) return;
    if (!currentSubPath) {
      loadRootFiles();
      return;
    }
    const parts = currentSubPath.split("/").filter(Boolean);
    parts.pop();
    browseFolder(currentFolderId, parts.join("/"));
  });

  zipFolderBtn.addEventListener("click", () => {
    if (!currentFolderId) return;
    const qs = new URLSearchParams({ token });
    if (currentSubPath) qs.set("sub", currentSubPath);
    window.location.href = "/api/download-folder/" + encodeURIComponent(currentFolderId) + "?" + qs.toString();
  });

  refreshBtn.addEventListener("click", () => {
    if (currentFolderId) browseFolder(currentFolderId, currentSubPath);
    else loadRootFiles();
  });

  async function loadRootFiles() {
    clearMsg(downloadMsg);
    currentFolderId = null;
    currentFolderName = "";
    currentSubPath = "";
    renderBreadcrumbs();
    try {
      const res = await fetch("/api/files", { headers: authHeaders() });
      if (res.status === 401) { lockSession("Session expired or closed."); return; }
      const data = await res.json();
      renderFileList(data.files || [], false);
    } catch (_) {
      showMsg(downloadMsg, "Unable to reach the Android device. Check Wi-Fi connection.", true);
    }
  }

  async function browseFolder(folderId, subPath) {
    clearMsg(downloadMsg);
    const qs = subPath ? "?sub=" + encodeURIComponent(subPath) : "";
    try {
      const res = await fetch("/api/browse/" + encodeURIComponent(folderId) + qs, { headers: authHeaders() });
      if (res.status === 401) { lockSession("Session expired or closed."); return; }
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        showMsg(downloadMsg, err.message || "Folder could not be opened.", true);
        return;
      }
      const data = await res.json();
      currentFolderId = data.folderId;
      currentFolderName = data.folderName || "Folder";
      currentSubPath = data.subPath || "";
      renderBreadcrumbs();
      renderFileList(data.items || [], true);
    } catch (_) {
      showMsg(downloadMsg, "Unable to load folder contents.", true);
    }
  }

  function renderFileList(items, insideFolder) {
    downloadList.innerHTML = "";
    if (!items.length) {
      const empty = document.createElement("div");
      empty.className = "empty";
      empty.textContent = insideFolder
        ? "This folder is empty."
        : "No files or folders are shared right now. Add items on your Android device's Upload tab.";
      downloadList.appendChild(empty);
      return;
    }
    items.forEach((item) => {
      const row = document.createElement("div");
      row.className = "item";

      const info = document.createElement("div");
      info.className = "item-info";
      const name = document.createElement("div");
      name.className = "item-name";
      name.textContent = item.name;
      const meta = document.createElement("div");
      meta.className = "item-meta";
      meta.textContent = item.isDirectory
        ? (item.category || "Folder") + (item.size ? " • " + fmtSize(item.size) : "")
        : (item.category || "File") + " • " + fmtSize(item.size);
      info.appendChild(name);
      info.appendChild(meta);

      const actions = document.createElement("div");
      actions.className = "item-actions";

      if (item.isDirectory) {
        const openBtn = document.createElement("button");
        openBtn.type = "button";
        openBtn.className = "btn btn-secondary btn-sm";
        openBtn.textContent = "Open";
        openBtn.addEventListener("click", () => {
          if (insideFolder) browseFolder(currentFolderId, item.subPath || "");
          else browseFolder(item.id, "");
        });
        actions.appendChild(openBtn);

        const zipBtn = document.createElement("a");
        zipBtn.className = "btn btn-primary btn-sm";
        zipBtn.textContent = "ZIP";
        const qs = new URLSearchParams({ token });
        if (insideFolder && item.subPath) qs.set("sub", item.subPath);
        const fId = insideFolder ? currentFolderId : item.id;
        zipBtn.href = "/api/download-folder/" + encodeURIComponent(fId) + "?" + qs.toString();
        actions.appendChild(zipBtn);
      } else {
        const dlBtn = document.createElement("a");
        dlBtn.className = "btn btn-primary btn-sm";
        dlBtn.textContent = "Download";
        const qs = new URLSearchParams({ token });
        if (insideFolder && item.subPath) qs.set("sub", item.subPath);
        const targetId = insideFolder ? currentFolderId : item.id;
        dlBtn.href = "/api/download/" + encodeURIComponent(targetId) + "?" + qs.toString();
        actions.appendChild(dlBtn);
      }

      row.appendChild(info);
      row.appendChild(actions);
      downloadList.appendChild(row);
    });
  }

  // --- Upload Tab (Drag-and-Drop + Multiple Picker + Live Progress + Cancel) ---
  dropzone.addEventListener("click", () => fileInput.click());
  dropzone.addEventListener("keydown", (e) => {
    if (e.key === "Enter" || e.key === " ") { e.preventDefault(); fileInput.click(); }
  });
  ["dragenter", "dragover"].forEach(ev => {
    dropzone.addEventListener(ev, (e) => { e.preventDefault(); dropzone.classList.add("drag"); });
  });
  ["dragleave", "drop"].forEach(ev => {
    dropzone.addEventListener(ev, (e) => { e.preventDefault(); dropzone.classList.remove("drag"); });
  });
  dropzone.addEventListener("drop", (e) => {
    if (e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files.length) {
      uploadFiles(Array.from(e.dataTransfer.files));
    }
  });
  fileInput.addEventListener("change", () => {
    if (fileInput.files && fileInput.files.length) {
      uploadFiles(Array.from(fileInput.files));
      fileInput.value = "";
    }
  });

  cancelUploadBtn.addEventListener("click", () => {
    if (activeXhr) {
      activeXhr.abort();
      activeXhr = null;
      uploadProgressCard.classList.remove("show");
      showMsg(uploadMsg, "Upload cancelled.", true);
    }
  });

  function uploadFiles(files) {
    if (!files.length) return;
    if (activeXhr) {
      showMsg(uploadMsg, "Please wait for the current upload to finish or cancel it.", true);
      return;
    }
    clearMsg(uploadMsg);
    const totalBytes = files.reduce((s, f) => s + (f.size || 0), 0);
    const formData = new FormData();
    files.forEach(f => formData.append("file", f, f.name));
    formData.append("totalSize", String(totalBytes));

    uploadFileName.textContent = files.length === 1 ? files[0].name : files.length + " files";
    uploadStats.textContent = "0% • 0.0 MB/s";
    uploadBar.style.width = "0%";
    uploadProgressCard.classList.add("show");

    const startedAt = performance.now();
    const xhr = new XMLHttpRequest();
    activeXhr = xhr;
    xhr.open("POST", "/api/upload", true);
    xhr.setRequestHeader("Authorization", "Bearer " + token);

    xhr.upload.onprogress = (ev) => {
      if (!ev.lengthComputable) return;
      const pct = Math.min(100, Math.round((ev.loaded / ev.total) * 100));
      const elapsedSec = Math.max(0.1, (performance.now() - startedAt) / 1000);
      const speed = (ev.loaded / (1024 * 1024)) / elapsedSec;
      uploadBar.style.width = pct + "%";
      uploadStats.textContent = pct + "% • " + speed.toFixed(1) + " MB/s • " + fmtSize(ev.loaded) + " / " + fmtSize(ev.total);
    };

    xhr.onload = () => {
      activeXhr = null;
      uploadProgressCard.classList.remove("show");
      if (xhr.status === 401) { lockSession("Session expired or closed."); return; }
      const data = (() => { try { return JSON.parse(xhr.responseText); } catch (_) { return {}; } })();
      if (xhr.status >= 200 && xhr.status < 300) {
        const count = data.uploaded || files.length;
        showMsg(uploadMsg, "Uploaded " + count + " file(s) to Downloads/SetuLAN/.", false);
      } else {
        showMsg(uploadMsg, data.message || "Upload rejected. Only Photos, Videos, PDF, APK, ZIP, and .txt files are allowed.", true);
      }
    };

    xhr.onerror = () => {
      activeXhr = null;
      uploadProgressCard.classList.remove("show");
      showMsg(uploadMsg, "Network error while uploading. Verify both devices share the same Wi-Fi.", true);
    };

    xhr.send(formData);
  }

  pinDigits[0].focus();
})();
</script>
</body>
</html>"""
    }
}

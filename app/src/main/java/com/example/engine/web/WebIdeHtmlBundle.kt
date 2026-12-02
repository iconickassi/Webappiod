package com.example.engine.web

import com.example.ui.theme.DesignCustomization

/**
 * Self-contained, 100% air-gapped Enterprise Web App & Browser IDE served directly from the Samsung phone.
 * Includes Primary Operator Chat, multi-file browser upload, v0 live preview with viewport toggles,
 * VS Code-style code editor, sandbox shell, GitHub push, and live synced 5-color Design Studio theme.
 */
object WebIdeHtmlBundle {
    fun renderHtml(design: DesignCustomization = DesignCustomization()): String {
        val primary = sanitizeHex(design.primaryHex, "#10E89A")
        val secondary = sanitizeHex(design.secondaryHex, "#38BDF8")
        val canvas = sanitizeHex(design.canvasHex, "#07090D")
        val surface = sanitizeHex(design.surfaceHex, "#121924")
        val accent = sanitizeHex(design.accentHex, "#F59E0B")
        val fontCss = design.fontOption.cssFallback
        val radiusPx = "${design.cornerStyle.mediumDp}px"

        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>Aegis Enterprise Web App</title>
<style>
  :root {
    --primary: $primary;
    --secondary: $secondary;
    --bg: $canvas;
    --surface: $surface;
    --accent: $accent;
    --border: rgba(255,255,255,0.14);
    --ink: #eef4fb;
    --muted: #93a6bc;
    --radius: $radiusPx;
    --mono: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
    --sans: $fontCss;
  }
  * { box-sizing: border-box; }
  html, body { height: 100%; margin: 0; background: var(--bg); color: var(--ink); font-family: var(--sans); }
  .hidden { display: none !important; }
  .auth-wrap { min-height: 100%; display: flex; align-items: center; justify-content: center; padding: 24px; }
  .auth-card { width: 100%; max-width: 440px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); padding: 28px; }
  .pill { display: inline-flex; align-items: center; gap: 6px; padding: 4px 10px; border-radius: 999px; font-size: 11px; font-weight: 700; font-family: var(--mono); color: var(--primary); border: 1px solid var(--primary); }
  input, select, textarea { width: 100%; background: var(--bg); color: var(--ink); border: 1px solid var(--border); border-radius: 8px; padding: 9px 11px; font-family: var(--mono); font-size: 12px; }
  button { cursor: pointer; border-radius: 8px; border: 1px solid var(--border); padding: 8px 12px; background: rgba(255,255,255,0.06); color: var(--ink); font-weight: 600; font-size: 12px; }
  button.primary { background: var(--primary); color: #051314; border-color: var(--primary); }
  button.secondary { border-color: var(--secondary); color: var(--secondary); }
  button.danger { color: #f87171; border-color: rgba(248,113,113,0.45); }
  .err { color: #f87171; font-size: 12px; margin-top: 8px; font-family: var(--mono); min-height: 16px; }
  .shell { display: flex; flex-direction: column; height: 100%; }
  .topbar { display: flex; align-items: center; gap: 8px; padding: 10px 14px; background: var(--surface); border-bottom: 1px solid var(--border); flex-wrap: wrap; }
  .brand { font-weight: 800; color: var(--primary); font-size: 14px; letter-spacing: 0.04em; }
  .spacer { flex: 1; }
  .grid { flex: 1; display: grid; grid-template-columns: 360px 1fr 380px; min-height: 0; }
  @media (max-width: 1020px) { .grid { grid-template-columns: 1fr; grid-template-rows: 340px 300px 320px; } }
  .pane { border-right: 1px solid var(--border); display: flex; flex-direction: column; min-height: 0; background: var(--surface); }
  .pane:last-child { border-right: none; }
  .pane-head { padding: 9px 12px; border-bottom: 1px solid var(--border); font-family: var(--mono); font-size: 11px; color: var(--muted); display: flex; align-items: center; justify-content: space-between; gap: 6px; }
  .scroll { flex: 1; overflow-y: auto; padding: 10px; display: flex; flex-direction: column; gap: 8px; }
  .msg { padding: 10px; border-radius: 10px; background: var(--bg); border: 1px solid var(--border); font-size: 13px; white-space: pre-wrap; word-break: break-word; }
  .msg.user { border-color: var(--secondary); }
  .msg-role { font-family: var(--mono); font-size: 10px; font-weight: 700; color: var(--primary); margin-bottom: 4px; }
  .msg.user .msg-role { color: var(--secondary); }
  .composer { padding: 10px; border-top: 1px solid var(--border); display: flex; flex-direction: column; gap: 6px; }
  .row { display: flex; gap: 6px; align-items: center; }
  .files-strip { display: flex; gap: 6px; overflow-x: auto; padding: 6px 10px; border-bottom: 1px solid var(--border); background: var(--bg); }
  .file-chip { white-space: nowrap; font-family: var(--mono); font-size: 11px; padding: 4px 8px; }
  .file-chip.active { border-color: var(--primary); color: var(--primary); }
  #codeEditor { flex: 1; border: none; border-radius: 0; resize: none; padding: 12px; background: var(--bg); color: var(--ink); line-height: 1.5; }
  .preview-stage { flex: 1; display: flex; justify-content: center; padding: 10px; background: var(--bg); overflow: auto; }
  iframe.preview-frame { width: 100%; height: 100%; border: 1px solid var(--border); border-radius: 10px; background: #fff; }
  iframe.preview-frame.mobile { max-width: 375px; }
  iframe.preview-frame.tablet { max-width: 720px; }
  .trace-overlay { position: fixed; inset: 52px 0 0 0; background: var(--bg); z-index: 40; display: flex; flex-direction: column; border-top: 1px solid var(--border); }
  .trace-card { background: var(--surface); border: 1px solid var(--border); border-radius: 10px; padding: 12px; display: flex; flex-direction: column; gap: 6px; }
  .trace-pre { background: var(--bg); border: 1px solid var(--border); border-radius: 8px; padding: 8px; font-family: var(--mono); font-size: 11px; white-space: pre-wrap; word-break: break-word; max-height: 200px; overflow-y: auto; margin: 0; }
  .badge-accent { display: inline-block; padding: 2px 7px; border-radius: 999px; font-family: var(--mono); font-size: 10px; border: 1px solid var(--accent); color: var(--accent); }
</style>
</head>
<body>
<div id="authView" class="auth-wrap">
  <div class="auth-card">
    <div class="pill">ZERO-TRUST LOCAL ENTERPRISE WEB APP</div>
    <h2 style="margin:14px 0 6px">Aegis IDE Web Platform</h2>
    <p style="margin:0 0 16px;color:var(--muted);font-size:13px">Paste the 256-bit ephemeral token from your Samsung phone. Kept strictly in browser memory.</p>
    <input id="tokenInput" type="password" autocomplete="off" placeholder="256-bit Bearer session token..." />
    <div style="height:10px"></div>
    <button id="unlockBtn" class="primary" style="width:100%">Unlock Enterprise Session</button>
    <div id="authError" class="err"></div>
  </div>
</div>

<div id="appView" class="shell hidden">
  <header class="topbar">
    <span class="brand">AEGIS // ENTERPRISE WEB APP</span>
    <span id="statusPill" class="pill">CONNECTED</span>
    <select id="accountSelect" style="width:auto;min-width:160px"></select>
    <select id="projectSelect" style="width:auto;min-width:170px"></select>
    <div class="spacer"></div>
    <button id="autoSetupBtn" class="primary">AI Auto-Setup</button>
    <button id="tracesBtn" class="secondary">Thinking &amp; Traces</button>
    <button id="ghPushBtn" class="secondary">GitHub Push</button>
    <button id="saveFileBtn" class="primary">Save Code</button>
    <button id="lockBtn" class="danger">Lock</button>
  </header>

  <main class="grid">
    <!-- Pane 1: Primary Operator Chat + File Upload -->
    <section class="pane">
      <div class="pane-head"><span>PRIMARY OPERATOR CHAT</span><span id="uploadBadge">0 FILES QUEUED</span></div>
      <div id="chatThread" class="scroll"></div>
      <div class="composer">
        <div class="row">
          <input id="fileUploadInput" type="file" multiple style="font-size:11px;padding:5px" />
        </div>
        <div class="row">
          <input id="chatInput" placeholder="Command Operator (builds apps, APIs, audits)..." />
          <button id="sendChatBtn" class="primary">Send</button>
        </div>
      </div>
    </section>

    <!-- Pane 2: Full IDE Editor & Terminal -->
    <section class="pane">
      <div class="pane-head">
        <span id="activeFileLabel">IDE EDITOR</span>
        <div class="row">
          <button id="newFileBtn">+ File</button>
          <button id="toggleTermBtn">Shell</button>
        </div>
      </div>
      <div id="filesStrip" class="files-strip"></div>
      <textarea id="codeEditor" spellcheck="false"></textarea>
      <div id="termBox" class="hidden" style="border-top:1px solid var(--border);padding:8px;background:var(--bg)">
        <div id="termLog" style="max-height:110px;overflow-y:auto;font-family:var(--mono);font-size:11px;white-space:pre-wrap;margin-bottom:6px">Sandbox shell ready.</div>
        <div class="row">
          <input id="termInput" placeholder="ls, analyze, status..." />
          <button id="termRunBtn" class="primary">Exec</button>
        </div>
      </div>
    </section>

    <!-- Pane 3: v0 Live Preview -->
    <section class="pane">
      <div class="pane-head">
        <span>v0 LIVE PREVIEW</span>
        <div class="row">
          <button data-vp="mobile" class="vp-btn">Phone</button>
          <button data-vp="tablet" class="vp-btn">Tab</button>
          <button data-vp="full" class="vp-btn">Full</button>
          <button id="refreshPrevBtn" class="secondary">Reload</button>
        </div>
      </div>
      <div class="preview-stage">
        <iframe id="previewFrame" class="preview-frame" sandbox="allow-scripts"></iframe>
      </div>
    </section>
  </main>

  <section id="tracesDrawer" class="trace-overlay hidden">
    <div class="pane-head" style="background:var(--surface)">
      <div>
        <span class="brand">FULL AI THINKING, MONITORING &amp; TRANSCRIPTS</span>
        <span id="traceSummaryPill" class="badge-accent" style="margin-left:8px">6H AUTO-BACKUP</span>
      </div>
      <div class="row">
        <button id="refreshTracesBtn">Refresh</button>
        <button id="exportTracesBtn" class="primary">Export 6h Backup Now</button>
        <button id="closeTracesBtn" class="danger">Close</button>
      </div>
    </div>
    <div id="runtimeStrip" class="files-strip"></div>
    <div id="tracesList" class="scroll"></div>
  </section>
</div>

<script>
(() => {
  let token = "";
  let activeAccountId = null;
  let activeProjectId = null;
  let activePath = null;
  let queuedAttachments = [];

  const authView = document.getElementById("authView");
  const appView = document.getElementById("appView");
  const tokenInput = document.getElementById("tokenInput");
  const authError = document.getElementById("authError");
  const statusPill = document.getElementById("statusPill");
  const accountSelect = document.getElementById("accountSelect");
  const projectSelect = document.getElementById("projectSelect");
  const chatThread = document.getElementById("chatThread");
  const uploadBadge = document.getElementById("uploadBadge");
  const filesStrip = document.getElementById("filesStrip");
  const activeFileLabel = document.getElementById("activeFileLabel");
  const codeEditor = document.getElementById("codeEditor");
  const previewFrame = document.getElementById("previewFrame");
  const termLog = document.getElementById("termLog");
  const tracesDrawer = document.getElementById("tracesDrawer");
  const tracesList = document.getElementById("tracesList");
  const runtimeStrip = document.getElementById("runtimeStrip");
  const traceSummaryPill = document.getElementById("traceSummaryPill");

  async function api(path, method = "GET", body = null) {
    const headers = { "Authorization": "Bearer " + token };
    if (body !== null) headers["Content-Type"] = "application/json";
    const res = await fetch(path, { method, headers, body: body !== null ? JSON.stringify(body) : undefined });
    const txt = await res.text();
    let json = {};
    try { json = JSON.parse(txt); } catch (_) { json = { raw: txt }; }
    if (!res.ok) throw new Error(json.error || ("HTTP " + res.status));
    return json;
  }

  async function unlock() {
    authError.textContent = "";
    token = tokenInput.value.trim();
    if (!token) { authError.textContent = "Session token required."; return; }
    try {
      const st = await api("/api/status");
      statusPill.textContent = st.device + " · " + st.mode;
      authView.classList.add("hidden");
      appView.classList.remove("hidden");
      tokenInput.value = "";
      await loadAccounts();
    } catch (e) {
      token = "";
      authError.textContent = "Access denied: " + e.message;
    }
  }

  async function loadAccounts() {
    const data = await api("/api/accounts");
    const accounts = data.accounts || [];
    accountSelect.textContent = "";
    accounts.forEach(a => {
      const opt = document.createElement("option");
      opt.value = String(a.id);
      opt.textContent = a.orgName;
      accountSelect.appendChild(opt);
    });
    if (accounts.length > 0) {
      activeAccountId = accounts[0].id;
      await loadProjects();
    }
  }

  async function loadProjects() {
    const data = await api("/api/projects?accountId=" + encodeURIComponent(activeAccountId));
    const projects = data.projects || [];
    projectSelect.textContent = "";
    projects.forEach(p => {
      const opt = document.createElement("option");
      opt.value = String(p.id);
      opt.textContent = p.name;
      projectSelect.appendChild(opt);
    });
    if (projects.length > 0) {
      activeProjectId = projects[0].id;
      await Promise.all([loadChat(), loadFiles(), refreshPreview()]);
    }
  }

  async function loadChat() {
    const data = await api("/api/chat?projectId=" + encodeURIComponent(activeProjectId));
    chatThread.textContent = "";
    (data.messages || []).forEach(m => {
      const box = document.createElement("div");
      box.className = "msg" + (m.role === "USER" ? " user" : "");
      const hdr = document.createElement("div");
      hdr.className = "msg-role";
      hdr.textContent = m.role === "USER" ? "YOU" : (m.provider || "PRIMARY OPERATOR");
      const body = document.createElement("div");
      body.textContent = m.text;
      box.appendChild(hdr); box.appendChild(body);
      chatThread.appendChild(box);
    });
    chatThread.scrollTop = chatThread.scrollHeight;
  }

  async function loadFiles() {
    const data = await api("/api/files?projectId=" + encodeURIComponent(activeProjectId));
    const files = data.files || [];
    filesStrip.textContent = "";
    files.forEach(f => {
      const b = document.createElement("button");
      b.className = "file-chip" + (f.path === activePath ? " active" : "");
      b.textContent = f.path;
      b.addEventListener("click", () => openFile(f.path));
      filesStrip.appendChild(b);
    });
    if (files.length > 0 && (!activePath || !files.some(f => f.path === activePath))) {
      await openFile(files[0].path);
    }
  }

  async function openFile(path) {
    const data = await api("/api/file?projectId=" + encodeURIComponent(activeProjectId) + "&path=" + encodeURIComponent(path));
    activePath = data.path;
    activeFileLabel.textContent = data.path;
    codeEditor.value = data.content || "";
    Array.from(filesStrip.children).forEach(el => el.classList.toggle("active", el.textContent === activePath));
  }

  async function refreshPreview() {
    if (!activeProjectId) return;
    const data = await api("/api/preview?projectId=" + encodeURIComponent(activeProjectId));
    previewFrame.srcdoc = data.html || "";
  }

  async function loadTracesAndRuntime() {
    const [trData, rtData] = await Promise.all([
      api("/api/traces"),
      api("/api/runtime?accountId=" + encodeURIComponent(activeAccountId || 1))
    ]);
    const bs = trData.backupStatus || {};
    traceSummaryPill.textContent = (bs.fullThinkingEnabled ? "FULL THINKING ON" : "THINKING OFF") +
      " · " + (bs.intervalHours || 6) + "H -> " + (bs.emailRecipient || "iconickass@proton.me");

    runtimeStrip.textContent = "";
    const aiP = rtData.aiParams || {};
    const paramBadge = document.createElement("span");
    paramBadge.className = "pill";
    paramBadge.textContent = "MODEL: " + (aiP.modelName || "Sovereign") +
      " | temp=" + Number(aiP.temperature || 0).toFixed(2) +
      " | ctx=" + (aiP.contextWindowTokens || 16384);
    runtimeStrip.appendChild(paramBadge);

    (rtData.assets || []).forEach(a => {
      const chip = document.createElement("span");
      chip.className = "badge-accent";
      chip.textContent = (a.isActive ? "[ACTIVE] " : "") + a.fileName + " (" + a.assetType + ")";
      runtimeStrip.appendChild(chip);
    });

    tracesList.textContent = "";
    const traces = trData.traces || [];
    if (traces.length === 0) {
      const empty = document.createElement("div");
      empty.className = "trace-card";
      empty.textContent = "No AI thinking traces recorded yet. Command the Primary Operator or upload a .gguf/.py file to see live behind-the-scenes reasoning.";
      tracesList.appendChild(empty);
      return;
    }
    traces.forEach(t => {
      const card = document.createElement("div");
      card.className = "trace-card";

      const head = document.createElement("div");
      head.className = "row";
      head.style.justifyContent = "space-between";
      const title = document.createElement("strong");
      title.style.color = "var(--primary)";
      title.style.fontSize = "12px";
      title.textContent = "[" + t.sourceComponent + " / " + t.phase + "] " + t.agentName + " (" + t.modelName + ")";
      const meta = document.createElement("span");
      meta.className = "badge-accent";
      meta.textContent = t.status + " · " + t.durationMs + "ms · ~" + t.estimatedTokens + " tok";
      head.appendChild(title);
      head.appendChild(meta);
      card.appendChild(head);

      if (t.inputPrompt) {
        const lbl = document.createElement("div");
        lbl.className = "msg-role";
        lbl.textContent = "INPUT PROMPT";
        const pre = document.createElement("pre");
        pre.className = "trace-pre";
        pre.textContent = t.inputPrompt;
        card.appendChild(lbl);
        card.appendChild(pre);
      }
      if (t.thinkingTrace) {
        const lbl = document.createElement("div");
        lbl.className = "msg-role";
        lbl.style.color = "var(--accent)";
        lbl.textContent = "BEHIND-THE-SCENES THINKING TRACE";
        const pre = document.createElement("pre");
        pre.className = "trace-pre";
        pre.textContent = t.thinkingTrace;
        card.appendChild(lbl);
        card.appendChild(pre);
      }
      if (t.outputTranscript) {
        const lbl = document.createElement("div");
        lbl.className = "msg-role";
        lbl.style.color = "var(--secondary)";
        lbl.textContent = "OUTPUT TRANSCRIPT";
        const pre = document.createElement("pre");
        pre.className = "trace-pre";
        pre.textContent = t.outputTranscript;
        card.appendChild(lbl);
        card.appendChild(pre);
      }
      tracesList.appendChild(card);
    });
  }

  document.getElementById("fileUploadInput").addEventListener("change", async (e) => {
    queuedAttachments = [];
    const list = Array.from(e.target.files || []);
    for (const file of list) {
      const txt = await file.text().catch(() => "");
      const cleanName = file.name.replace(/[^a-zA-Z0-9._-]/g, "_");
      queuedAttachments.push({
        fileName: cleanName,
        mimeType: file.type || "text/plain",
        sizeBytes: file.size,
        textSnippet: txt.slice(0, 12000),
        workspacePath: "uploads/" + cleanName
      });
    }
    uploadBadge.textContent = queuedAttachments.length + " FILES QUEUED";
  });

  document.getElementById("sendChatBtn").addEventListener("click", async () => {
    const input = document.getElementById("chatInput");
    const prompt = input.value.trim();
    if (!prompt || !activeProjectId) return;
    input.value = "";
    const toSend = queuedAttachments;
    queuedAttachments = [];
    uploadBadge.textContent = "OPERATOR BUILDING...";
    try {
      await api("/api/agent", "POST", {
        accountId: activeAccountId,
        projectId: activeProjectId,
        prompt,
        activePath,
        attachments: toSend
      });
      await Promise.all([loadChat(), loadFiles(), refreshPreview()]);
    } catch (e) {
      alert("Operator error: " + e.message);
    } finally {
      uploadBadge.textContent = "0 FILES QUEUED";
    }
  });

  document.getElementById("saveFileBtn").addEventListener("click", async () => {
    if (!activeProjectId || !activePath) return;
    await api("/api/file", "PUT", { projectId: activeProjectId, path: activePath, content: codeEditor.value });
    await refreshPreview();
  });

  document.getElementById("newFileBtn").addEventListener("click", async () => {
    const p = window.prompt("New relative file path:");
    if (!p || !p.trim()) return;
    await api("/api/file", "PUT", { projectId: activeProjectId, path: p.trim(), content: "" });
    activePath = p.trim();
    await loadFiles();
    await openFile(activePath);
  });

  document.getElementById("ghPushBtn").addEventListener("click", async () => {
    try {
      const r = await api("/api/github/push", "POST", { projectId: activeProjectId });
      alert(r.message || "Pushed to GitHub");
    } catch (e) { alert("GitHub Push: " + e.message); }
  });

  document.getElementById("toggleTermBtn").addEventListener("click", () => {
    document.getElementById("termBox").classList.toggle("hidden");
  });

  document.getElementById("termRunBtn").addEventListener("click", async () => {
    const ti = document.getElementById("termInput");
    const cmd = ti.value.trim();
    if (!cmd) return;
    ti.value = "";
    const r = await api("/api/command", "POST", { projectId: activeProjectId, command: cmd });
    termLog.textContent += "\n$ " + cmd + "\n" + r.output;
    termLog.scrollTop = termLog.scrollHeight;
  });

  document.querySelectorAll(".vp-btn").forEach(btn => {
    btn.addEventListener("click", () => {
      previewFrame.classList.remove("mobile", "tablet");
      if (btn.dataset.vp === "mobile") previewFrame.classList.add("mobile");
      if (btn.dataset.vp === "tablet") previewFrame.classList.add("tablet");
    });
  });

  document.getElementById("tracesBtn").addEventListener("click", async () => {
    tracesDrawer.classList.remove("hidden");
    try { await loadTracesAndRuntime(); } catch (e) { alert("Traces error: " + e.message); }
  });
  document.getElementById("refreshTracesBtn").addEventListener("click", async () => {
    try { await loadTracesAndRuntime(); } catch (e) { alert("Traces error: " + e.message); }
  });
  document.getElementById("exportTracesBtn").addEventListener("click", async () => {
    try {
      const r = await api("/api/traces/export", "POST", {});
      alert(r.summary || "Trace backup exported");
      await loadTracesAndRuntime();
    } catch (e) { alert("Export error: " + e.message); }
  });
  document.getElementById("closeTracesBtn").addEventListener("click", () => {
    tracesDrawer.classList.add("hidden");
  });

  document.getElementById("autoSetupBtn").addEventListener("click", async () => {
    const btn = document.getElementById("autoSetupBtn");
    btn.disabled = true;
    btn.textContent = "Setting up...";
    try {
      const r = await api("/api/auto-setup", "POST", {});
      await loadAccounts();
      const note = document.createElement("div");
      note.className = "msg";
      const role = document.createElement("div");
      role.className = "msg-role";
      role.textContent = "OMA AI AUTO-SETUP";
      const body = document.createElement("div");
      body.textContent = r.summary || "Autonomous setup completed.";
      note.appendChild(role);
      note.appendChild(body);
      chatThread.appendChild(note);
      chatThread.scrollTop = chatThread.scrollHeight;
    } catch (e) {
      alert("Auto-Setup error: " + e.message);
    } finally {
      btn.disabled = false;
      btn.textContent = "AI Auto-Setup";
    }
  });

  document.getElementById("unlockBtn").addEventListener("click", unlock);
  tokenInput.addEventListener("keydown", e => { if (e.key === "Enter") unlock(); });
  document.getElementById("refreshPrevBtn").addEventListener("click", refreshPreview);
  document.getElementById("lockBtn").addEventListener("click", () => { token = ""; tracesDrawer.classList.add("hidden"); appView.classList.add("hidden"); authView.classList.remove("hidden"); });
  accountSelect.addEventListener("change", async () => { activeAccountId = Number(accountSelect.value); activePath = null; await loadProjects(); });
  projectSelect.addEventListener("change", async () => { activeProjectId = Number(projectSelect.value); activePath = null; await Promise.all([loadChat(), loadFiles(), refreshPreview()]); });

  // Zero-friction one-tap auto-unlock from #token= URL fragment (immediately scrubbed from address bar)
  const rawHash = window.location.hash || "";
  if (rawHash.startsWith("#token=")) {
    const autoToken = decodeURIComponent(rawHash.slice(7)).trim();
    try { window.history.replaceState(null, "", window.location.pathname); } catch (_) {}
    if (autoToken) {
      tokenInput.value = autoToken;
      unlock();
    }
  }
})();
</script>
</body>
</html>
        """.trimIndent()
    }

    private fun sanitizeHex(raw: String, fallback: String): String {
        val cleaned = raw.trim()
        return if (Regex("^#[0-9A-Fa-f]{6}$").matches(cleaned)) cleaned else fallback
    }
}

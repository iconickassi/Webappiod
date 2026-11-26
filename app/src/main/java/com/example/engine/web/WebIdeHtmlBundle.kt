package com.example.engine.web

/**
 * Self-contained, 100% air-gapped HTML5/CSS3/ES6 Browser Web IDE served directly by the Samsung phone.
 * Zero external CDNs, zero third-party fonts, zero telemetry, in-memory Bearer token auth only,
 * and safe DOM textContent rendering.
 */
object WebIdeHtmlBundle {
    fun renderHtml(): String = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>Aegis Sovereign Web IDE</title>
<style>
  :root {
    --bg: #07090d;
    --surface: #0d121a;
    --elevated: #141c27;
    --border: #253447;
    --emerald: #10e89a;
    --cyan: #38bdf8;
    --crimson: #ef4444;
    --ink: #ebf2fa;
    --muted: #8ea3ba;
    --mono: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
    --sans: system-ui, -apple-system, BlinkMacSystemFont, sans-serif;
  }
  * { box-sizing: border-box; }
  html, body { height: 100%; margin: 0; background: var(--bg); color: var(--ink); font-family: var(--sans); }
  .hidden { display: none !important; }
  .auth-wrap {
    min-height: 100%; display: flex; align-items: center; justify-content: center; padding: 24px;
    background: radial-gradient(circle at 80% 15%, rgba(16,232,154,.12), transparent 42%), var(--bg);
  }
  .auth-card {
    width: 100%; max-width: 440px; background: var(--surface); border: 1px solid var(--border);
    border-radius: 18px; padding: 28px;
  }
  .pill {
    display: inline-flex; align-items: center; gap: 6px; padding: 4px 10px; border-radius: 999px;
    font-size: 11px; font-weight: 700; letter-spacing: .08em; font-family: var(--mono);
    color: var(--emerald); background: rgba(16,232,154,.12); border: 1px solid rgba(16,232,154,.35);
  }
  .dot { width: 7px; height: 7px; border-radius: 50%; background: var(--emerald); }
  h1 { margin: 14px 0 8px; font-size: 24px; letter-spacing: -0.02em; }
  p { margin: 0 0 18px; color: var(--muted); font-size: 14px; line-height: 1.5; }
  input, select, textarea {
    width: 100%; background: var(--bg); color: var(--ink); border: 1px solid var(--border);
    border-radius: 10px; padding: 10px 12px; font-family: var(--mono); font-size: 13px;
  }
  input:focus, textarea:focus { outline: none; border-color: var(--emerald); }
  button {
    cursor: pointer; border-radius: 10px; border: 1px solid var(--border); padding: 9px 14px;
    background: var(--elevated); color: var(--ink); font-weight: 600; font-size: 13px;
  }
  button.primary { background: var(--emerald); color: #022619; border-color: var(--emerald); }
  button.danger { background: rgba(239,68,68,.15); color: #f87171; border-color: rgba(239,68,68,.4); }
  .err { color: #f87171; font-size: 12px; margin-top: 10px; min-height: 18px; font-family: var(--mono); }

  /* IDE Shell */
  .ide { display: flex; flex-direction: column; height: 100%; }
  .topbar {
    display: flex; align-items: center; gap: 10px; padding: 10px 14px;
    background: var(--surface); border-bottom: 1px solid var(--border); flex-wrap: wrap;
  }
  .brand { font-weight: 800; font-size: 15px; letter-spacing: -0.01em; color: var(--emerald); }
  .spacer { flex: 1; }
  .workspace { flex: 1; display: grid; grid-template-columns: 240px 1fr 340px; min-height: 0; }
  @media (max-width: 960px) {
    .workspace { grid-template-columns: 1fr; grid-template-rows: auto 1fr 260px; }
  }
  .pane { border-right: 1px solid var(--border); display: flex; flex-direction: column; min-height: 0; background: var(--surface); }
  .pane:last-child { border-right: none; }
  .pane-head {
    padding: 10px 12px; border-bottom: 1px solid var(--border); font-size: 11px;
    font-family: var(--mono); letter-spacing: .08em; color: var(--muted);
    display: flex; align-items: center; justify-content: space-between; gap: 8px;
  }
  .file-list { flex: 1; overflow-y: auto; padding: 8px; display: flex; flex-direction: column; gap: 4px; }
  .file-item {
    text-align: left; padding: 8px 10px; border-radius: 8px; border: 1px solid transparent;
    background: transparent; color: var(--ink); font-family: var(--mono); font-size: 12px;
  }
  .file-item.active { background: rgba(16,232,154,.12); border-color: rgba(16,232,154,.35); color: var(--emerald); }
  .editor-wrap { flex: 1; display: flex; flex-direction: column; min-height: 0; background: var(--bg); }
  #codeEditor {
    flex: 1; border: none; border-radius: 0; resize: none; padding: 14px;
    line-height: 1.55; font-size: 13px; background: var(--bg); color: var(--ink);
  }
  .status-line {
    padding: 6px 12px; border-top: 1px solid var(--border); background: var(--surface);
    font-family: var(--mono); font-size: 11px; color: var(--muted); display: flex; justify-content: space-between;
  }
  .tabs { display: flex; gap: 4px; }
  .tab-btn { padding: 5px 9px; font-size: 11px; font-family: var(--mono); }
  .tab-btn.active { background: rgba(56,189,248,.16); border-color: rgba(56,189,248,.4); color: var(--cyan); }
  .panel-body { flex: 1; overflow-y: auto; padding: 12px; display: flex; flex-direction: column; gap: 10px; }
  .log-box {
    flex: 1; overflow-y: auto; background: var(--bg); border: 1px solid var(--border);
    border-radius: 10px; padding: 10px; font-family: var(--mono); font-size: 12px;
    white-space: pre-wrap; word-break: break-word;
  }
  .row { display: flex; gap: 6px; }
  iframe.preview-frame { flex: 1; width: 100%; border: 1px solid var(--border); border-radius: 10px; background: #fff; }
</style>
</head>
<body>

<div id="authView" class="auth-wrap">
  <div class="auth-card">
    <div class="pill"><span class="dot"></span>ZERO-TRUST LOCAL BRIDGE</div>
    <h1>Aegis Web IDE</h1>
    <p>Enter the 256-bit ephemeral session token displayed inside Aegis IDE on your Samsung device. Tokens stay strictly in browser memory.</p>
    <input id="tokenInput" type="password" autocomplete="off" placeholder="Paste session token..." />
    <div style="height:12px"></div>
    <button id="unlockBtn" class="primary" style="width:100%">Authenticate Session</button>
    <div id="authError" class="err"></div>
  </div>
</div>

<div id="ideView" class="ide hidden">
  <header class="topbar">
    <span class="brand">AEGIS // WEB IDE</span>
    <span id="deviceBadge" class="pill"><span class="dot"></span>CONNECTED</span>
    <select id="projectSelect" style="width:auto; min-width:190px;"></select>
    <div class="spacer"></div>
    <button id="newFileBtn">+ File</button>
    <button id="saveBtn" class="primary">Save File</button>
    <button id="lockBtn" class="danger">Lock</button>
  </header>

  <main class="workspace">
    <aside class="pane">
      <div class="pane-head">
        <span>SANDBOX FILES</span>
        <span id="fileCount">0</span>
      </div>
      <div id="fileList" class="file-list"></div>
    </aside>

    <section class="pane">
      <div class="pane-head">
        <span id="activeFileLabel">No file selected</span>
        <span id="dirtyBadge" style="color:var(--emerald)">SYNCED</span>
      </div>
      <div class="editor-wrap">
        <textarea id="codeEditor" spellcheck="false"></textarea>
      </div>
      <div class="status-line">
        <span id="statusLeft">Zero-Trust Air-Gap Bridge</span>
        <span id="statusRight">UTF-8</span>
      </div>
    </section>

    <aside class="pane">
      <div class="pane-head">
        <div class="tabs">
          <button class="tab-btn active" data-tab="agent">AGENT</button>
          <button class="tab-btn" data-tab="terminal">SHELL</button>
          <button class="tab-btn" data-tab="preview">PREVIEW</button>
        </div>
      </div>

      <div id="tabAgent" class="panel-body">
        <div id="agentLog" class="log-box">Sovereign Autonomous Agent ready. Describe a task to generate or audit files on your phone.</div>
        <div class="row">
          <input id="agentPrompt" placeholder="e.g. Audit security or build calculator" />
          <button id="agentRunBtn" class="primary">Run</button>
        </div>
      </div>

      <div id="tabTerminal" class="panel-body hidden">
        <div id="termLog" class="log-box">Type 'help', 'ls', 'analyze', or 'status'</div>
        <div class="row">
          <input id="termInput" placeholder="sandbox$ ls" />
          <button id="termRunBtn" class="primary">Exec</button>
        </div>
      </div>

      <div id="tabPreview" class="panel-body hidden">
        <button id="refreshPreviewBtn">Refresh Sandboxed Preview</button>
        <iframe id="previewFrame" class="preview-frame" sandbox="allow-scripts"></iframe>
      </div>
    </aside>
  </main>
</div>

<script>
(() => {
  // Strictly in-memory session token (never persisted to localStorage/sessionStorage)
  let sessionToken = "";
  let projects = [];
  let activeProjectId = null;
  let files = [];
  let activePath = null;

  const authView = document.getElementById("authView");
  const ideView = document.getElementById("ideView");
  const tokenInput = document.getElementById("tokenInput");
  const authError = document.getElementById("authError");
  const deviceBadge = document.getElementById("deviceBadge");
  const projectSelect = document.getElementById("projectSelect");
  const fileList = document.getElementById("fileList");
  const fileCount = document.getElementById("fileCount");
  const activeFileLabel = document.getElementById("activeFileLabel");
  const dirtyBadge = document.getElementById("dirtyBadge");
  const codeEditor = document.getElementById("codeEditor");
  const statusLeft = document.getElementById("statusLeft");
  const agentLog = document.getElementById("agentLog");
  const termLog = document.getElementById("termLog");
  const previewFrame = document.getElementById("previewFrame");

  async function api(path, method = "GET", body = null) {
    const headers = { "Authorization": "Bearer " + sessionToken };
    if (body !== null) headers["Content-Type"] = "application/json";
    const res = await fetch(path, {
      method,
      headers,
      body: body !== null ? JSON.stringify(body) : undefined
    });
    const text = await res.text();
    let json = {};
    try { json = JSON.parse(text); } catch (_) { json = { raw: text }; }
    if (!res.ok) throw new Error(json.error || ("HTTP " + res.status));
    return json;
  }

  async function unlock() {
    authError.textContent = "";
    sessionToken = tokenInput.value.trim();
    if (!sessionToken) {
      authError.textContent = "Session token is required.";
      return;
    }
    try {
      const status = await api("/api/status");
      deviceBadge.textContent = status.device + " · " + status.mode;
      authView.classList.add("hidden");
      ideView.classList.remove("hidden");
      tokenInput.value = "";
      await loadProjects();
    } catch (e) {
      sessionToken = "";
      authError.textContent = "Authentication denied: " + e.message;
    }
  }

  async function loadProjects() {
    const data = await api("/api/projects");
    projects = data.projects || [];
    projectSelect.textContent = "";
    projects.forEach(p => {
      const opt = document.createElement("option");
      opt.value = String(p.id);
      opt.textContent = p.name;
      projectSelect.appendChild(opt);
    });
    if (projects.length > 0) {
      activeProjectId = projects[0].id;
      projectSelect.value = String(activeProjectId);
      await loadFiles();
    }
  }

  async function loadFiles() {
    if (!activeProjectId) return;
    const data = await api("/api/files?projectId=" + encodeURIComponent(activeProjectId));
    files = data.files || [];
    fileCount.textContent = String(files.length);
    fileList.textContent = "";
    files.forEach(f => {
      const btn = document.createElement("button");
      btn.className = "file-item" + (f.path === activePath ? " active" : "");
      btn.textContent = f.path;
      btn.addEventListener("click", () => openFile(f.path));
      fileList.appendChild(btn);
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
    dirtyBadge.textContent = "SYNCED · " + (data.sha256 || "").slice(0, 8);
    Array.from(fileList.children).forEach(el => {
      el.classList.toggle("active", el.textContent === activePath);
    });
  }

  async function saveActiveFile() {
    if (!activeProjectId || !activePath) return;
    dirtyBadge.textContent = "SAVING...";
    const res = await api("/api/file", "PUT", {
      projectId: activeProjectId,
      path: activePath,
      content: codeEditor.value
    });
    dirtyBadge.textContent = "SAVED · " + (res.sha256 || "").slice(0, 8);
    statusLeft.textContent = "Saved " + activePath + " to phone sandbox";
  }

  async function createNewFile() {
    const name = window.prompt("New relative file path (e.g. src/helper.js):");
    if (!name || !name.trim()) return;
    await api("/api/file", "PUT", { projectId: activeProjectId, path: name.trim(), content: "" });
    activePath = name.trim();
    await loadFiles();
    await openFile(activePath);
  }

  async function runAgent() {
    const input = document.getElementById("agentPrompt");
    const prompt = input.value.trim();
    if (!prompt || !activeProjectId) return;
    agentLog.textContent = "Running sovereign autonomous agent...\n";
    input.value = "";
    try {
      const res = await api("/api/agent", "POST", {
        projectId: activeProjectId,
        prompt,
        activePath
      });
      agentLog.textContent = "[" + res.provider + "]\n" + res.summary +
        "\n\nPatches (" + (res.patches || []).length + "):\n" +
        (res.patches || []).map(p => "- " + p.action + " " + p.path + " (" + p.rationale + ")").join("\n");
      await loadFiles();
    } catch (e) {
      agentLog.textContent = "Agent error: " + e.message;
    }
  }

  async function runTerminal() {
    const input = document.getElementById("termInput");
    const cmd = input.value.trim();
    if (!cmd || !activeProjectId) return;
    input.value = "";
    if (cmd === "clear") { termLog.textContent = ""; return; }
    try {
      const res = await api("/api/command", "POST", { projectId: activeProjectId, command: cmd });
      termLog.textContent += "\n$ " + cmd + "\n" + res.output + "\n";
      termLog.scrollTop = termLog.scrollHeight;
      await loadFiles();
    } catch (e) {
      termLog.textContent += "\nError: " + e.message + "\n";
    }
  }

  async function refreshPreview() {
    if (!activeProjectId) return;
    const htmlFile = files.find(f => f.path.endsWith(".html")) || files[0];
    if (!htmlFile) return;
    const data = await api("/api/preview?projectId=" + encodeURIComponent(activeProjectId));
    previewFrame.srcdoc = data.html || "<h3>No HTML entry file found.</h3>";
  }

  document.getElementById("unlockBtn").addEventListener("click", unlock);
  tokenInput.addEventListener("keydown", e => { if (e.key === "Enter") unlock(); });
  projectSelect.addEventListener("change", async () => {
    activeProjectId = Number(projectSelect.value);
    activePath = null;
    await loadFiles();
  });
  codeEditor.addEventListener("input", () => { dirtyBadge.textContent = "MODIFIED"; });
  document.getElementById("saveBtn").addEventListener("click", saveActiveFile);
  document.getElementById("newFileBtn").addEventListener("click", createNewFile);
  document.getElementById("lockBtn").addEventListener("click", () => {
    sessionToken = "";
    ideView.classList.add("hidden");
    authView.classList.remove("hidden");
  });
  document.getElementById("agentRunBtn").addEventListener("click", runAgent);
  document.getElementById("termRunBtn").addEventListener("click", runTerminal);
  document.getElementById("termInput").addEventListener("keydown", e => { if (e.key === "Enter") runTerminal(); });
  document.getElementById("refreshPreviewBtn").addEventListener("click", refreshPreview);

  document.querySelectorAll(".tab-btn").forEach(btn => {
    btn.addEventListener("click", () => {
      document.querySelectorAll(".tab-btn").forEach(b => b.classList.remove("active"));
      btn.classList.add("active");
      const target = btn.dataset.tab;
      document.getElementById("tabAgent").classList.toggle("hidden", target !== "agent");
      document.getElementById("tabTerminal").classList.toggle("hidden", target !== "terminal");
      document.getElementById("tabPreview").classList.toggle("hidden", target !== "preview");
      if (target === "preview") refreshPreview();
    });
  });
})();
</script>
</body>
</html>
    """.trimIndent()
}

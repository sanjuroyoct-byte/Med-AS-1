import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PORT = Number(process.env.DEFAULT_APP_PORT || 3000);
const HOST = '0.0.0.0';

const APK_CANDIDATES = [
  path.join(__dirname, '.build-outputs', 'app-debug.apk'),
  path.join(__dirname, 'app', 'build', 'outputs', 'apk', 'debug', 'app-debug.apk'),
];

const ASSETS_DIR = path.join(__dirname, 'app', 'src', 'main', 'assets');
const GOOGLE_SERVICES_PATH = path.join(__dirname, 'app', 'google-services.json');
const FIREBASE_APPLET_XML_PATH = path.join(
  __dirname,
  'app',
  'src',
  'main',
  'res',
  'values',
  'firebase_applet_config.xml',
);

function findApk() {
  for (const candidate of APK_CANDIDATES) {
    try {
      const stat = fs.statSync(candidate);
      if (stat.isFile()) {
        return {
          available: true,
          filePath: candidate,
          sizeBytes: stat.size,
          sizeMb: (stat.size / (1024 * 1024)).toFixed(1),
          updatedAt: stat.mtime.toISOString(),
        };
      }
    } catch {
      // Try next candidate
    }
  }
  return {
    available: false,
    filePath: null,
    sizeBytes: 0,
    sizeMb: '0.0',
    updatedAt: null,
  };
}

function readFirebaseMetadata() {
  let projectId = 'Not configured';
  let storageBucket = '';
  let databaseId = '';

  try {
    const raw = JSON.parse(fs.readFileSync(GOOGLE_SERVICES_PATH, 'utf8'));
    if (raw?.project_info?.project_id) {
      projectId = String(raw.project_info.project_id);
    }
    if (raw?.project_info?.storage_bucket) {
      storageBucket = String(raw.project_info.storage_bucket);
    }
  } catch {
    // Missing or unreadable google-services.json
  }

  try {
    const xml = fs.readFileSync(FIREBASE_APPLET_XML_PATH, 'utf8');
    const match = xml.match(/name="firestore_database_id"[^>]*>([^<]+)</);
    if (match?.[1]) {
      databaseId = match[1].trim();
    }
  } catch {
    // Missing firebase_applet_config.xml
  }

  return { projectId, storageBucket, databaseId };
}

function summarizeBundledAssets() {
  const summary = {
    qbankFiles: [],
    noteFiles: [],
  };

  try {
    const qbankDir = path.join(ASSETS_DIR, 'tm_qbank');
    if (fs.existsSync(qbankDir)) {
      summary.qbankFiles = fs
        .readdirSync(qbankDir)
        .filter((name) => name.endsWith('.json'))
        .sort()
        .map((name) => ({
          name: name.replace(/\.json$/, '').replace(/_/g, ' ').toUpperCase(),
          file: name,
        }));
    }
  } catch {
    // Ignore read errors
  }

  try {
    const notesDir = path.join(ASSETS_DIR, 'pregenerated_notes');
    if (fs.existsSync(notesDir)) {
      summary.noteFiles = fs
        .readdirSync(notesDir)
        .filter((name) => name.endsWith('.json'))
        .sort()
        .map((name) => ({
          name: name.replace(/\.json$/, '').replace(/_/g, ' ').toUpperCase(),
          file: name,
        }));
    }
  } catch {
    // Ignore read errors
  }

  return summary;
}

const MODULES = [
  {
    code: 'M1',
    title: 'Daily Academic Schedule',
    summary:
      'Day-wise & subject-wise MBBS syllabus schedule with Not Started, In Progress, Completed, and Overdue states, completion timestamps, and mandatory topic gating.',
    role: 'Admin schedules · Student completes',
  },
  {
    code: 'M2',
    title: 'Daily Theory Assessment',
    summary:
      'Unlocks strictly after completing all mandatory daily topics. Generates non-repeating MBBS short-answer, long-answer, clinical case, and structured questions with typed and handwritten uploads.',
    role: 'Timed test · Auto-save · Locked submit',
  },
  {
    code: 'M3',
    title: 'Formal Examination Centre',
    summary:
      'Separate institutional examination workflow with drafts, publishing, scheduled start/end windows, configurable passing marks, manual or AI question authoring, and result release.',
    role: 'Separate from Daily Assessment',
  },
  {
    code: 'M4',
    title: 'Strict AI Theory Evaluation Engine',
    summary:
      'Evaluates typed responses and handwritten photographs/PDFs against per-question marking rubrics, medical terminology accuracy, missing points, and model answers.',
    role: 'Rubric-based marking · Admin review',
  },
  {
    code: 'M5',
    title: 'Admin Dashboard & Review Console',
    summary:
      'Role-protected administrator console for managing daily schedules, authoring formal examinations, reviewing AI evaluations, overriding marks with audit reasons, and publishing results.',
    role: 'RBAC Firestore & Storage rules',
  },
  {
    code: 'M6',
    title: 'Academic Performance Analytics',
    summary:
      'Tracks daily completion trends, daily theory vs. formal examination scores, subject-wise strengths and weak areas, and historical assessment outcomes.',
    role: 'Room v8 offline cache + Cloud sync',
  },
];

const HTML_PAGE = `<!doctype html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Med AS</title>
  <meta name="description" content="Complete MBBS Theory Preparation Application for structured exam notes, labelled medical diagrams, TM question banks, and focused revision." />
  <meta property="og:title" content="Med AS" />
  <meta property="og:description" content="Complete MBBS Theory Preparation Application for structured exam notes, labelled medical diagrams, TM question banks, and focused revision." />
  <style>
    :root {
      --bg: #f6f8fa;
      --surface: #ffffff;
      --surface-subtle: #f0f4f8;
      --ink: #0f172a;
      --ink-muted: #475569;
      --border: #dce4ee;
      --accent: #0f766e;
      --accent-hover: #0d5e58;
      --navy: #162a45;
    }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      font-family: "Inter", -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: var(--bg);
      color: var(--ink);
      line-height: 1.55;
      -webkit-font-smoothing: antialiased;
    }
    .topbar {
      background: var(--navy);
      color: #ffffff;
      border-bottom: 1px solid rgba(255, 255, 255, 0.08);
    }
    .topbar-inner {
      max-width: 1120px;
      margin: 0 auto;
      padding: 16px 24px;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 16px;
      flex-wrap: wrap;
    }
    .brand {
      display: flex;
      align-items: center;
      gap: 12px;
    }
    .brand-mark {
      width: 36px;
      height: 36px;
      border-radius: 8px;
      background: var(--accent);
      display: grid;
      place-items: center;
      font-weight: 700;
      font-size: 15px;
      letter-spacing: 0.02em;
    }
    .brand-title {
      font-size: 16px;
      font-weight: 600;
      margin: 0;
    }
    .brand-sub {
      font-size: 12px;
      color: #cbd5e1;
      margin: 0;
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
    }
    .download-btn {
      display: inline-flex;
      align-items: center;
      gap: 8px;
      background: var(--accent);
      color: #ffffff;
      text-decoration: none;
      font-weight: 600;
      font-size: 14px;
      padding: 10px 16px;
      border-radius: 8px;
      border: 1px solid rgba(255, 255, 255, 0.14);
      transition: background 150ms ease;
    }
    .download-btn:hover { background: var(--accent-hover); }
    .download-btn[aria-disabled="true"] {
      opacity: 0.55;
      pointer-events: none;
    }
    main {
      max-width: 1120px;
      margin: 0 auto;
      padding: 32px 24px 56px;
    }
    .hero {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 14px;
      padding: 28px 32px;
      margin-bottom: 28px;
      display: grid;
      grid-template-columns: 1.45fr 1fr;
      gap: 28px;
      align-items: center;
    }
    @media (max-width: 820px) {
      .hero { grid-template-columns: 1fr; padding: 22px; }
    }
    .eyebrow {
      font-size: 12px;
      font-weight: 600;
      text-transform: uppercase;
      letter-spacing: 0.08em;
      color: var(--accent);
      margin: 0 0 8px;
    }
    h1 {
      font-size: clamp(24px, 3vw, 32px);
      line-height: 1.2;
      margin: 0 0 12px;
      letter-spacing: -0.02em;
    }
    .lead {
      margin: 0;
      color: var(--ink-muted);
      font-size: 15px;
    }
    .apk-card {
      background: var(--surface-subtle);
      border: 1px solid var(--border);
      border-radius: 10px;
      padding: 18px 20px;
    }
    .apk-card h2 {
      font-size: 14px;
      font-weight: 600;
      margin: 0 0 12px;
      color: var(--navy);
    }
    .spec-list {
      margin: 0;
      padding: 0;
      list-style: none;
      display: grid;
      gap: 8px;
      font-size: 13px;
    }
    .spec-row {
      display: flex;
      justify-content: space-between;
      gap: 12px;
      border-bottom: 1px solid var(--border);
      padding-bottom: 6px;
    }
    .spec-row:last-child { border-bottom: none; padding-bottom: 0; }
    .spec-key { color: var(--ink-muted); flex-shrink: 0; }
    .spec-val {
      font-weight: 600;
      color: var(--ink);
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      text-align: right;
      word-break: break-all;
    }
    .section-head {
      display: flex;
      align-items: baseline;
      justify-content: space-between;
      margin: 0 0 14px;
      gap: 12px;
    }
    .section-head h2 {
      font-size: 18px;
      margin: 0;
      letter-spacing: -0.01em;
    }
    .section-head span {
      font-size: 13px;
      color: var(--ink-muted);
    }
    .grid {
      display: grid;
      grid-template-columns: repeat(3, minmax(0, 1fr));
      gap: 16px;
      margin-bottom: 32px;
    }
    @media (max-width: 960px) {
      .grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
    }
    @media (max-width: 640px) {
      .grid { grid-template-columns: 1fr; }
    }
    .card {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 12px;
      padding: 20px;
      display: flex;
      flex-direction: column;
      gap: 8px;
    }
    .card-code {
      font-size: 11px;
      font-weight: 700;
      color: var(--accent);
      letter-spacing: 0.06em;
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
    }
    .card h3 {
      margin: 0;
      font-size: 15px;
      color: var(--navy);
    }
    .card p {
      margin: 0;
      font-size: 13.5px;
      color: var(--ink-muted);
      flex: 1;
    }
    .card-meta {
      margin-top: 8px;
      padding-top: 10px;
      border-top: 1px solid var(--border);
      font-size: 12px;
      font-weight: 500;
      color: var(--ink);
    }
    .assets-grid {
      display: grid;
      grid-template-columns: repeat(2, minmax(0, 1fr));
      gap: 16px;
    }
    @media (max-width: 720px) {
      .assets-grid { grid-template-columns: 1fr; }
    }
    .asset-list {
      list-style: none;
      margin: 8px 0 0;
      padding: 0;
      display: grid;
      gap: 6px;
    }
    .asset-item {
      display: flex;
      justify-content: space-between;
      align-items: center;
      padding: 8px 10px;
      border-radius: 8px;
      background: var(--surface-subtle);
      font-size: 12.5px;
      gap: 8px;
    }
    .asset-file {
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      color: var(--ink-muted);
      font-size: 11.5px;
    }
  </style>
</head>
<body>
  <header class="topbar">
    <div class="topbar-inner">
      <div class="brand">
        <div class="brand-mark">MA</div>
        <div>
          <p class="brand-title">Med AS — MBBS Academic Management</p>
          <p class="brand-sub">com.aistudio.medas.qrmkpt · Kotlin + Jetpack Compose</p>
        </div>
      </div>
      <a id="download-apk" class="download-btn" href="/download/med-as-debug.apk" aria-disabled="true">
        Download Android APK
      </a>
    </div>
  </header>

  <main>
    <section class="hero">
      <div>
        <p class="eyebrow">Native Android Application</p>
        <h1>Official Academic Schedule, Daily Theory Test &amp; Formal Examination System</h1>
        <p class="lead">
          Med AS is compiled as a native Android application using Kotlin, Jetpack Compose, Room v8, Firebase Authentication, Firestore, Storage, and Gemini AI evaluation. Download and install the debug APK on an Android device or emulator to launch the full mobile experience.
        </p>
      </div>
      <aside class="apk-card">
        <h2>Build &amp; Backend Configuration</h2>
        <ul class="spec-list">
          <li class="spec-row"><span class="spec-key">Package</span><span class="spec-val">com.aistudio.medas.qrmkpt</span></li>
          <li class="spec-row"><span class="spec-key">Firebase Project</span><span class="spec-val" id="fb-project">Loading…</span></li>
          <li class="spec-row"><span class="spec-key">Local Database</span><span class="spec-val">Room v8 (MIGRATION_7_8)</span></li>
          <li class="spec-row"><span class="spec-key">APK Size</span><span class="spec-val" id="apk-size">Checking…</span></li>
          <li class="spec-row"><span class="spec-key">Last Built</span><span class="spec-val" id="apk-updated">Checking…</span></li>
        </ul>
      </aside>
    </section>

    <div class="section-head">
      <h2>Implemented Academic Modules</h2>
      <span>6 core modules · Student &amp; Administrator roles</span>
    </div>
    <section id="modules-grid" class="grid"></section>

    <div class="section-head">
      <h2>Bundled Offline MBBS Assets</h2>
      <span id="asset-summary">Loading assets…</span>
    </div>
    <section class="assets-grid">
      <div class="card">
        <span class="card-code">TM QUESTION BANKS</span>
        <h3>Pre-loaded Subject Q-Banks</h3>
        <ul id="qbank-list" class="asset-list"></ul>
      </div>
      <div class="card">
        <span class="card-code">COMPENDIUM NOTES</span>
        <h3>Pre-generated MBBS Notes</h3>
        <ul id="notes-list" class="asset-list"></ul>
      </div>
    </section>
  </main>

  <script>
    async function hydrate() {
      try {
        const res = await fetch('/api/overview');
        const data = await res.json();

        const dlBtn = document.getElementById('download-apk');
        const apkSize = document.getElementById('apk-size');
        const apkUpdated = document.getElementById('apk-updated');
        const fbProject = document.getElementById('fb-project');

        fbProject.textContent = (data.firebase && data.firebase.projectId) || 'Not configured';

        if (data.apk && data.apk.available) {
          dlBtn.setAttribute('aria-disabled', 'false');
          dlBtn.textContent = 'Download APK (' + data.apk.sizeMb + ' MB)';
          apkSize.textContent = data.apk.sizeMb + ' MB';
          apkUpdated.textContent = new Date(data.apk.updatedAt).toLocaleString();
        } else {
          apkSize.textContent = 'Not built yet';
          apkUpdated.textContent = 'Pending Gradle build';
        }

        const grid = document.getElementById('modules-grid');
        grid.textContent = '';
        for (const mod of data.modules || []) {
          const article = document.createElement('article');
          article.className = 'card';

          const code = document.createElement('span');
          code.className = 'card-code';
          code.textContent = mod.code;

          const h3 = document.createElement('h3');
          h3.textContent = mod.title;

          const p = document.createElement('p');
          p.textContent = mod.summary;

          const meta = document.createElement('div');
          meta.className = 'card-meta';
          meta.textContent = mod.role;

          article.append(code, h3, p, meta);
          grid.appendChild(article);
        }

        const qbankList = document.getElementById('qbank-list');
        const notesList = document.getElementById('notes-list');
        qbankList.textContent = '';
        notesList.textContent = '';

        const qbanks = (data.assets && data.assets.qbankFiles) || [];
        const notes = (data.assets && data.assets.noteFiles) || [];
        document.getElementById('asset-summary').textContent =
          qbanks.length + ' Q-banks · ' + notes.length + ' note packs bundled in APK';

        for (const item of qbanks) {
          const li = document.createElement('li');
          li.className = 'asset-item';
          const left = document.createElement('span');
          left.textContent = item.name;
          const right = document.createElement('span');
          right.className = 'asset-file';
          right.textContent = item.file;
          li.append(left, right);
          qbankList.appendChild(li);
        }

        for (const item of notes) {
          const li = document.createElement('li');
          li.className = 'asset-item';
          const left = document.createElement('span');
          left.textContent = item.name;
          const right = document.createElement('span');
          right.className = 'asset-file';
          right.textContent = item.file;
          li.append(left, right);
          notesList.appendChild(li);
        }
      } catch {
        document.getElementById('apk-size').textContent = 'Unavailable';
      }
    }
    hydrate();
  </script>
</body>
</html>`;

const server = http.createServer((req, res) => {
  const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);

  if (url.pathname === '/health') {
    res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
    res.end(JSON.stringify({ ok: true }));
    return;
  }

  if (url.pathname === '/api/overview') {
    const apk = findApk();
    const assets = summarizeBundledAssets();
    const firebase = readFirebaseMetadata();
    res.writeHead(200, {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
    });
    res.end(
      JSON.stringify({
        app: {
          name: 'Med AS',
          packageName: 'com.aistudio.medas.qrmkpt',
        },
        firebase,
        apk: {
          available: apk.available,
          sizeBytes: apk.sizeBytes,
          sizeMb: apk.sizeMb,
          updatedAt: apk.updatedAt,
        },
        modules: MODULES,
        assets,
      }),
    );
    return;
  }

  if (url.pathname === '/download/med-as-debug.apk' || url.pathname === '/download/app-debug.apk') {
    const apk = findApk();
    if (!apk.available || !apk.filePath) {
      res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
      res.end('Debug APK not found. Run Gradle assembleDebug first.');
      return;
    }
    res.writeHead(200, {
      'Content-Type': 'application/vnd.android.package-archive',
      'Content-Length': String(apk.sizeBytes),
      'Content-Disposition': 'attachment; filename="med-as-debug.apk"',
      'Cache-Control': 'no-store',
    });
    fs.createReadStream(apk.filePath).pipe(res);
    return;
  }

  res.writeHead(200, {
    'Content-Type': 'text/html; charset=utf-8',
    'Cache-Control': 'no-cache',
  });
  res.end(HTML_PAGE);
});

server.listen(PORT, HOST, () => {
  console.log(`Med AS companion preview server listening on http://${HOST}:${PORT}`);
});

function shutdown() {
  server.close(() => process.exit(0));
}

process.on('SIGINT', shutdown);
process.on('SIGTERM', shutdown);

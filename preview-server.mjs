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
const FIRESTORE_RULES_PATH = path.join(__dirname, 'firestore.rules');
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

function loadQbankSamples(subjectKey = 'ent') {
  const map = {
    ent: 'ent_tm_1e.json',
    ophth: 'ophthalmology_tm_1e.json',
    spm: 'spm_tm_2e.json',
    fmt: 'fmt_tm_1e.json',
  };
  const fileName = map[subjectKey] || map.ent;
  const fullPath = path.join(ASSETS_DIR, 'tm_qbank', fileName);
  try {
    const parsed = JSON.parse(fs.readFileSync(fullPath, 'utf8'));
    const items = [];
    for (const ch of parsed.chapters || []) {
      for (const q of ch.questions || []) {
        if (items.length >= 24) break;
        items.push({
          chapter: String(ch.title || ''),
          type: String(q.type || 'SAQ'),
          stars: String(q.stars || '***'),
          text: String(q.text || ''),
          marksHint: q.marksHint ? String(q.marksHint) : '',
          page: q.page || null,
        });
      }
      if (items.length >= 24) break;
    }
    return {
      subject: String(parsed.sourceTitle || subjectKey.toUpperCase()),
      edition: String(parsed.edition || ''),
      totalChapters: (parsed.chapters || []).length,
      items,
    };
  } catch {
    return { subject: subjectKey.toUpperCase(), edition: '', totalChapters: 0, items: [] };
  }
}

function loadNoteSamples() {
  const fullPath = path.join(ASSETS_DIR, 'pregenerated_notes', 'instant_notes_seed.json');
  try {
    const parsed = JSON.parse(fs.readFileSync(fullPath, 'utf8'));
    const notes = (parsed.notes || []).slice(0, 12).map((n) => ({
      id: String(n.questionId || ''),
      subject: String(n.subjectName || ''),
      chapter: String(n.chapterTitle || ''),
      question: String(n.originalQuestion || ''),
      marks: Number(n.marks || 10),
      understand: String(n.level1Understand || ''),
      learn: String(n.level2Learn || ''),
    }));
    return { count: (parsed.notes || []).length, notes };
  } catch {
    return { count: 0, notes: [] };
  }
}

const HTML_PAGE = `<!doctype html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>MED SIGN</title>
  <meta name="description" content="MED SIGN — Complete MBBS Academic Learning, Theory Testing, AI Exam Notes, Post-Test Analysis, and Parent Monitoring Platform." />
  <meta property="og:title" content="MED SIGN" />
  <meta property="og:description" content="MED SIGN — Complete MBBS Academic Learning, Theory Testing, AI Exam Notes, Post-Test Analysis, and Parent Monitoring Platform." />
  <link rel="preconnect" href="https://fonts.googleapis.com" />
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin />
  <link href="https://fonts.googleapis.com/css2?family=IBM+Plex+Mono:wght@400;500;600&family=Plus+Jakarta+Sans:wght@400;500;600;700&display=swap" rel="stylesheet" />
  <style>
    :root {
      --canvas: #f4f6f9;
      --surface: #ffffff;
      --surface-alt: #eef2f6;
      --ink: #102033;
      --ink-muted: #52637a;
      --border: #dce3ec;
      --accent: #0d7377;
      --accent-hover: #0a5b5e;
      --accent-soft: #e6f4f4;
      --navy: #13294b;
      --danger: #b42318;
      --danger-soft: #fef3f2;
      --warn: #b54708;
      --warn-soft: #fffaeb;
      --ok: #067647;
      --ok-soft: #ecfdf3;
      --font-sans: "Plus Jakarta Sans", -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
      --font-mono: "IBM Plex Mono", ui-monospace, SFMono-Regular, Menlo, monospace;
    }

    * { box-sizing: border-box; }
    html, body {
      margin: 0;
      padding: 0;
      font-family: var(--font-sans);
      background: var(--canvas);
      color: var(--ink);
      line-height: 1.5;
      -webkit-font-smoothing: antialiased;
    }

    button, input, select, textarea {
      font-family: inherit;
    }
    button:focus-visible, input:focus-visible, select:focus-visible, textarea:focus-visible, a:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 2px;
    }

    /* 3-zone top bar contract */
    .topbar {
      background: var(--surface);
      border-bottom: 1px solid var(--border);
      position: sticky;
      top: 0;
      z-index: 50;
    }
    .topbar-inner {
      max-width: 1380px;
      margin: 0 auto;
      padding: 12px 24px;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 32px;
    }
    .brand-wordmark {
      font-size: 18px;
      font-weight: 700;
      letter-spacing: -0.02em;
      color: var(--navy);
      text-decoration: none;
      white-space: nowrap;
      flex-shrink: 0;
    }
    .top-nav {
      display: flex;
      align-items: center;
      gap: 24px;
    }
    .top-nav button {
      background: none;
      border: none;
      padding: 8px 2px;
      font-size: 14px;
      font-weight: 500;
      color: var(--ink-muted);
      cursor: pointer;
      white-space: nowrap;
      flex-shrink: 0;
      border-bottom: 2px solid transparent;
      transition: color 150ms ease, border-color 150ms ease;
    }
    .top-nav button:hover, .top-nav button.active {
      color: var(--navy);
      border-bottom-color: var(--accent);
    }
    .cta-primary {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      padding: 9px 18px;
      min-height: 40px;
      border-radius: 10px;
      background: var(--navy);
      color: #ffffff;
      text-decoration: none;
      font-size: 13px;
      font-weight: 600;
      white-space: nowrap;
      flex-shrink: 0;
      transition: background 150ms ease, transform 150ms ease;
    }
    .cta-primary:hover { background: var(--accent); }
    .cta-primary[aria-disabled="true"] { opacity: 0.55; pointer-events: none; }

    /* Workbench layout */
    .workbench {
      max-width: 1380px;
      margin: 0 auto;
      padding: 24px;
      display: grid;
      grid-template-columns: minmax(420px, 1fr) minmax(360px, 460px);
      gap: 28px;
      align-items: start;
    }
    body.fullscreen-mobile .topbar { display: none; }
    body.fullscreen-mobile .workbench {
      max-width: 440px;
      padding: 0;
      grid-template-columns: 1fr;
    }
    body.fullscreen-mobile .inspector-col { display: none; }
    body.fullscreen-mobile .device-stage {
      padding: 0;
      background: transparent;
      border: none;
    }
    body.fullscreen-mobile .phone-shell {
      width: 100% !important;
      height: 100dvh;
      max-height: none;
      border-radius: 0;
      border: none;
      box-shadow: none;
    }
    body.fullscreen-mobile .fullscreen-exit-bar { display: flex; }

    .fullscreen-exit-bar {
      display: none;
      align-items: center;
      justify-content: space-between;
      padding: 8px 14px;
      background: var(--navy);
      color: #fff;
      font-size: 12px;
    }
    .fullscreen-exit-bar button {
      background: rgba(255, 255, 255, 0.14);
      color: #fff;
      border: none;
      border-radius: 8px;
      padding: 6px 12px;
      font-size: 12px;
      font-weight: 600;
      cursor: pointer;
    }

    /* Stage holding the Android Mobile Display */
    .device-stage {
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 16px;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 20px;
      padding: 22px 20px 28px;
    }
    .stage-toolbar {
      width: 100%;
      display: flex;
      align-items: center;
      justify-content: space-between;
      flex-wrap: wrap;
      gap: 12px;
      padding-bottom: 14px;
      border-bottom: 1px solid var(--border);
    }
    .seg-group {
      display: inline-flex;
      background: var(--surface-alt);
      padding: 3px;
      border-radius: 10px;
      gap: 2px;
    }
    .seg-btn {
      border: none;
      background: transparent;
      color: var(--ink-muted);
      font-size: 12px;
      font-weight: 600;
      padding: 7px 12px;
      min-height: 34px;
      border-radius: 8px;
      cursor: pointer;
      white-space: nowrap;
      transition: background 150ms ease, color 150ms ease;
    }
    .seg-btn.active {
      background: var(--surface);
      color: var(--navy);
      box-shadow: 0 1px 2px rgba(16, 32, 51, 0.08);
    }
    .ghost-btn {
      border: 1px solid var(--border);
      background: var(--surface);
      color: var(--ink);
      font-size: 12px;
      font-weight: 600;
      padding: 7px 12px;
      min-height: 36px;
      border-radius: 9px;
      cursor: pointer;
      white-space: nowrap;
    }
    .ghost-btn:hover { background: var(--surface-alt); }

    /* Mobile Phone Viewport */
    .phone-shell {
      width: 390px;
      max-width: 100%;
      height: 780px;
      background: var(--m-bg);
      color: var(--m-ink);
      border-radius: 34px;
      border: 10px solid #162231;
      box-shadow: 0 22px 50px rgba(16, 32, 51, 0.16);
      display: flex;
      flex-direction: column;
      overflow: hidden;
      position: relative;
      transition: width 200ms cubic-bezier(0.16, 1, 0.3, 1);
    }

    /* Mobile light/dark tokens */
    .phone-shell[data-theme="light"] {
      --m-bg: #f6f8fb;
      --m-surface: #ffffff;
      --m-surface-alt: #edf2f7;
      --m-ink: #0f1f33;
      --m-muted: #52647c;
      --m-border: #dde4ee;
      --m-accent: #0d7377;
      --m-accent-ink: #ffffff;
      --m-accent-soft: #e6f4f4;
      --m-nav-bg: rgba(255, 255, 255, 0.94);
    }
    .phone-shell[data-theme="dark"] {
      --m-bg: #0c1420;
      --m-surface: #142031;
      --m-surface-alt: #1c2c42;
      --m-ink: #eef3f9;
      --m-muted: #9eb0c7;
      --m-border: #253852;
      --m-accent: #22b3b8;
      --m-accent-ink: #07191a;
      --m-accent-soft: rgba(34, 179, 184, 0.14);
      --m-nav-bg: rgba(20, 32, 49, 0.94);
    }

    /* Mobile Status & Top Bar (<= 15% combined with bottom nav) */
    .m-statusbar {
      height: 24px;
      padding: 0 18px;
      display: flex;
      align-items: center;
      justify-content: space-between;
      font-size: 11px;
      font-weight: 600;
      font-family: var(--font-mono);
      font-variant-numeric: tabular-nums;
      background: var(--m-surface);
      color: var(--m-muted);
      flex-shrink: 0;
    }
    .m-appbar {
      height: 52px;
      padding: 0 16px;
      background: var(--m-surface);
      border-bottom: 1px solid var(--m-border);
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      flex-shrink: 0;
    }
    .m-appbar-title {
      font-size: 16px;
      font-weight: 700;
      letter-spacing: -0.01em;
      margin: 0;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .m-role-toggle {
      min-height: 36px;
      padding: 0 12px;
      border-radius: 10px;
      border: 1px solid var(--m-border);
      background: var(--m-surface-alt);
      color: var(--m-ink);
      font-size: 12px;
      font-weight: 600;
      cursor: pointer;
      white-space: nowrap;
      flex-shrink: 0;
    }

    /* Scrollable Mobile Content */
    .m-body {
      flex: 1;
      overflow-y: auto;
      padding: 16px;
      display: flex;
      flex-direction: column;
      gap: 14px;
      -webkit-overflow-scrolling: touch;
    }

    /* Bottom Navigation Bar */
    .m-bottomnav {
      height: 62px;
      background: var(--m-nav-bg);
      backdrop-filter: blur(10px);
      border-top: 1px solid var(--m-border);
      display: grid;
      grid-template-columns: repeat(5, 1fr);
      flex-shrink: 0;
    }
    .m-nav-btn {
      border: none;
      background: transparent;
      color: var(--m-muted);
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      gap: 3px;
      min-height: 48px;
      cursor: pointer;
      padding: 4px 2px;
      font-size: 10.5px;
      font-weight: 600;
      transition: color 140ms ease;
    }
    .m-nav-btn svg {
      width: 20px;
      height: 20px;
      stroke: currentColor;
      fill: none;
      stroke-width: 1.9;
      stroke-linecap: round;
      stroke-linejoin: round;
    }
    .m-nav-btn.active {
      color: var(--m-accent);
    }

    /* Mobile UI primitives */
    .m-card {
      background: var(--m-surface);
      border: 1px solid var(--m-border);
      border-radius: 16px;
      padding: 16px;
      display: flex;
      flex-direction: column;
      gap: 10px;
    }
    .m-card-tight {
      padding: 14px 16px;
    }
    .m-kicker {
      font-size: 12px;
      color: var(--m-muted);
      font-weight: 500;
      margin: 0;
    }
    .m-h2 {
      font-size: 17px;
      font-weight: 700;
      margin: 0;
      letter-spacing: -0.015em;
    }
    .m-h3 {
      font-size: 14.5px;
      font-weight: 700;
      margin: 0;
    }
    .m-text {
      font-size: 13.5px;
      color: var(--m-muted);
      margin: 0;
    }
    .m-meta {
      font-size: 12px;
      color: var(--m-muted);
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 6px;
    }
    .m-metrics-2 {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 10px;
    }
    .m-stat {
      background: var(--m-surface);
      border: 1px solid var(--m-border);
      border-radius: 14px;
      padding: 14px;
      display: flex;
      flex-direction: column;
      gap: 4px;
    }
    .m-stat-val {
      font-size: 22px;
      font-weight: 700;
      font-family: var(--font-mono);
      font-variant-numeric: tabular-nums;
      letter-spacing: -0.02em;
    }
    .m-stat-lbl {
      font-size: 12px;
      color: var(--m-muted);
    }
    .m-progress-track {
      width: 100%;
      height: 8px;
      border-radius: 99px;
      background: var(--m-surface-alt);
      overflow: hidden;
    }
    .m-progress-fill {
      height: 100%;
      background: var(--m-accent);
      border-radius: 99px;
      transition: width 180ms ease;
    }
    .m-btn {
      width: 100%;
      min-height: 46px;
      padding: 10px 16px;
      border-radius: 12px;
      border: none;
      background: var(--m-accent);
      color: var(--m-accent-ink);
      font-size: 14px;
      font-weight: 600;
      cursor: pointer;
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 8px;
      transition: opacity 140ms ease, transform 120ms ease;
    }
    .m-btn:active { transform: scale(0.985); }
    .m-btn:disabled { opacity: 0.48; cursor: not-allowed; }
    .m-btn-secondary {
      background: var(--m-surface-alt);
      color: var(--m-ink);
      border: 1px solid var(--m-border);
    }
    .m-btn-danger {
      background: var(--danger);
      color: #ffffff;
    }
    .m-btn-sm {
      width: auto;
      min-height: 40px;
      padding: 8px 14px;
      font-size: 12.5px;
      border-radius: 10px;
    }
    .m-row-between {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
    }
    .m-row-wrap {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
    }
    .m-divider {
      height: 1px;
      background: var(--m-border);
      margin: 4px 0;
    }
    .m-input, .m-textarea, .m-select {
      width: 100%;
      min-height: 44px;
      padding: 10px 12px;
      border-radius: 10px;
      border: 1px solid var(--m-border);
      background: var(--m-bg);
      color: var(--m-ink);
      font-size: 13.5px;
    }
    .m-textarea {
      min-height: 92px;
      resize: vertical;
      line-height: 1.5;
    }
    .m-label {
      display: block;
      font-size: 12px;
      font-weight: 600;
      color: var(--m-muted);
      margin-bottom: 5px;
    }
    .m-check-row {
      display: flex;
      align-items: flex-start;
      gap: 12px;
    }
    .m-checkbox {
      width: 24px;
      height: 24px;
      min-width: 24px;
      margin-top: 2px;
      accent-color: var(--m-accent);
      cursor: pointer;
    }
    .m-state-ok { color: var(--ok); font-weight: 600; }
    .m-state-warn { color: var(--warn); font-weight: 600; }
    .m-state-danger { color: var(--danger); font-weight: 600; }
    .m-mono {
      font-family: var(--font-mono);
      font-variant-numeric: tabular-nums;
    }
    .m-tabs {
      display: flex;
      gap: 4px;
      background: var(--m-surface-alt);
      padding: 3px;
      border-radius: 11px;
      overflow-x: auto;
    }
    .m-tab {
      flex: 1;
      border: none;
      background: transparent;
      color: var(--m-muted);
      font-size: 12.5px;
      font-weight: 600;
      min-height: 38px;
      padding: 6px 10px;
      border-radius: 8px;
      cursor: pointer;
      white-space: nowrap;
    }
    .m-tab.active {
      background: var(--m-surface);
      color: var(--m-ink);
    }
    .m-toast {
      position: absolute;
      left: 16px;
      right: 16px;
      bottom: 72px;
      background: #102033;
      color: #ffffff;
      padding: 12px 14px;
      border-radius: 12px;
      font-size: 13px;
      font-weight: 500;
      z-index: 20;
      box-shadow: 0 10px 24px rgba(0, 0, 0, 0.25);
      display: none;
    }
    .m-toast.show { display: block; }

    /* Right column: Manual Test Guide & Controls */
    .inspector-col {
      display: flex;
      flex-direction: column;
      gap: 20px;
    }
    .panel {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 16px;
      padding: 20px;
      display: flex;
      flex-direction: column;
      gap: 14px;
    }
    .panel h2 {
      font-size: 17px;
      margin: 0;
      color: var(--navy);
      letter-spacing: -0.015em;
    }
    .panel p {
      font-size: 13.5px;
      color: var(--ink-muted);
      margin: 0;
    }
    .qa-list {
      list-style: none;
      margin: 0;
      padding: 0;
      display: flex;
      flex-direction: column;
      gap: 10px;
    }
    .qa-item {
      border: 1px solid var(--border);
      border-radius: 12px;
      padding: 12px 14px;
      display: flex;
      flex-direction: column;
      gap: 8px;
      background: var(--canvas);
    }
    .qa-item-top {
      display: flex;
      align-items: flex-start;
      gap: 10px;
    }
    .qa-item-title {
      font-size: 13.5px;
      font-weight: 600;
      color: var(--ink);
    }
    .qa-item-desc {
      font-size: 12.5px;
      color: var(--ink-muted);
    }
    .qa-jump {
      align-self: flex-start;
      border: 1px solid var(--border);
      background: var(--surface);
      color: var(--navy);
      font-size: 12px;
      font-weight: 600;
      padding: 6px 12px;
      min-height: 34px;
      border-radius: 8px;
      cursor: pointer;
    }
    .qa-jump:hover { background: var(--accent-soft); border-color: var(--accent); color: var(--accent); }

    .spec-list {
      list-style: none;
      margin: 0;
      padding: 0;
      display: grid;
      gap: 8px;
      font-size: 13px;
    }
    .spec-row {
      display: flex;
      justify-content: space-between;
      gap: 12px;
      padding-bottom: 8px;
      border-bottom: 1px solid var(--border);
    }
    .spec-row:last-child { border-bottom: none; padding-bottom: 0; }
    .spec-k { color: var(--ink-muted); }
    .spec-v {
      font-family: var(--font-mono);
      font-weight: 500;
      color: var(--ink);
      text-align: right;
      word-break: break-all;
    }

    @media (max-width: 1023px) {
      .topbar-inner { padding: 10px 14px; gap: 12px; }
      .top-nav { display: none; }
      .workbench {
        grid-template-columns: 1fr;
        padding: 12px;
        gap: 18px;
      }
      .device-stage {
        padding: 12px;
        border-radius: 16px;
      }
      .phone-shell {
        width: 100% !important;
        height: 76dvh;
        min-height: 580px;
        border-radius: 22px;
        border-width: 6px;
      }
    }
  </style>
</head>
<body>
  <header class="topbar">
    <div class="topbar-inner">
      <a href="#top" class="brand-wordmark" style="display:inline-flex;align-items:center;gap:9px;">
        <svg width="26" height="26" viewBox="0 0 64 64" aria-hidden="true" style="flex-shrink:0;">
          <path d="M32 6L53 13.5V32.5C53 45.2 43.8 53.8 32 58.5C20.2 53.8 11 45.2 11 32.5V13.5Z" fill="#0B2545" stroke="#2DD4BF" stroke-width="3"/>
          <path d="M28.6 17.5H35.4V26.6H44.5V33.4H35.4V42.5H28.6V33.4H19.5V26.6H28.6Z" fill="#FFFFFF"/>
          <path d="M16.5 46.5H25L28.2 40.8L32 50.8L35.8 43.5L39 46.5H47.5" fill="none" stroke="#2DD4BF" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>
        </svg>
        <span>MED SIGN</span>
      </a>
      <nav class="top-nav" aria-label="Quick screen navigation">
        <button type="button" data-jump="home" class="active">Home</button>
        <button type="button" data-jump="schedule">Daily Schedule</button>
        <button type="button" data-jump="dailytest">Daily Test</button>
        <button type="button" data-jump="formalexam">Formal Exams</button>
        <button type="button" data-jump="analytics">Analytics &amp; Admin</button>
      </nav>
      <a id="download-apk" class="cta-primary" href="/download/med-sign-debug.apk" aria-disabled="true">Download APK</a>
    </div>
  </header>

  <div class="fullscreen-exit-bar">
    <span>MED SIGN Mobile Fullscreen Preview</span>
    <button type="button" id="exit-fullscreen-btn">Exit Fullscreen</button>
  </div>

  <main class="workbench" id="top">
    <section class="device-stage" aria-label="Interactive mobile viewport">
      <div class="stage-toolbar">
        <div class="seg-group" role="group" aria-label="Mobile screen width">
          <button type="button" class="seg-btn" data-width="360">360px</button>
          <button type="button" class="seg-btn active" data-width="390">390px</button>
          <button type="button" class="seg-btn" data-width="412">412px</button>
        </div>

        <div class="seg-group" role="group" aria-label="App role">
          <button type="button" class="seg-btn active" data-role="student">Student Role</button>
          <button type="button" class="seg-btn" data-role="parent">Parent Role</button>
          <button type="button" class="seg-btn" data-role="admin">Admin Role</button>
        </div>

        <div style="display:flex; gap:8px; align-items:center;">
          <button type="button" class="ghost-btn" id="toggle-theme-btn">Dark Theme</button>
          <button type="button" class="ghost-btn" id="fullscreen-btn">Full Screen</button>
          <button type="button" class="ghost-btn" id="reset-state-btn">Reset</button>
        </div>
      </div>

      <div class="phone-shell" id="phone-shell" data-theme="light">
        <div class="m-statusbar">
          <span id="m-clock">09:41</span>
          <span id="m-role-indicator">STUDENT · MBBS</span>
        </div>

        <div class="m-appbar">
          <h1 class="m-appbar-title" id="m-screen-title">MED SIGN Home</h1>
          <button type="button" class="m-role-toggle" id="m-quick-role-btn">Switch to Admin</button>
        </div>

        <div class="m-body" id="m-body"></div>

        <div class="m-toast" id="m-toast" role="status" aria-live="polite"></div>

        <nav class="m-bottomnav" aria-label="Mobile app navigation">
          <button type="button" class="m-nav-btn active" data-tab="home">
            <svg viewBox="0 0 24 24"><path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/></svg>
            <span>Home</span>
          </button>
          <button type="button" class="m-nav-btn" data-tab="schedule">
            <svg viewBox="0 0 24 24"><rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4M8 2v4M3 10h18M9 15l2 2 4-4"/></svg>
            <span>Schedule</span>
          </button>
          <button type="button" class="m-nav-btn" data-tab="dailytest">
            <svg viewBox="0 0 24 24"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6M9 13h6M9 17h4"/></svg>
            <span>Daily Test</span>
          </button>
          <button type="button" class="m-nav-btn" data-tab="formalexam">
            <svg viewBox="0 0 24 24"><path d="M22 10v6M2 10l10-5 10 5-10 5z"/><path d="M6 12v5c0 1.7 2.7 3 6 3s6-1.3 6-3v-5"/></svg>
            <span>Exams</span>
          </button>
          <button type="button" class="m-nav-btn" data-tab="analytics">
            <svg viewBox="0 0 24 24"><path d="M18 20V10M12 20V4M6 20v-6"/></svg>
            <span id="m-tab5-label">Analytics</span>
          </button>
        </nav>
      </div>
    </section>

    <aside class="inspector-col">
      <section class="panel">
        <h2>Manual Test Checklist</h2>
        <p>Tap through each workflow inside the mobile display on the left to inspect all MED SIGN student, parent, and administrator features.</p>
        <ul class="qa-list" id="qa-list"></ul>
      </section>

      <section class="panel">
        <h2>Android Build &amp; Firebase</h2>
        <ul class="spec-list">
          <li class="spec-row"><span class="spec-k">Package Name</span><span class="spec-v">com.aistudio.medas.qrmkpt</span></li>
          <li class="spec-row"><span class="spec-k">Firebase Project</span><span class="spec-v" id="fb-project">Checking…</span></li>
          <li class="spec-row"><span class="spec-k">Firestore DB</span><span class="spec-v" id="fb-db">Checking…</span></li>
          <li class="spec-row"><span class="spec-k">Debug APK Size</span><span class="spec-v" id="apk-size">Checking…</span></li>
          <li class="spec-row"><span class="spec-k">Last Built</span><span class="spec-v" id="apk-updated">Checking…</span></li>
        </ul>
        <div style="display:flex; gap:8px; flex-wrap:wrap; margin-top:12px;">
          <button type="button" class="cta-primary" id="copy-rules-btn" style="border:none; cursor:pointer; font-size:13px;">Copy Full firestore.rules</button>
          <a class="ghost-btn" href="/copy-rules" style="text-decoration:none; display:inline-flex; align-items:center;">Open Full Copy Page</a>
        </div>
      </section>
    </aside>
  </main>

  <script>
    const TODAY_LABEL = new Date().toLocaleDateString('en-US', {
      weekday: 'short',
      month: 'short',
      day: 'numeric',
      year: 'numeric',
    });

    function createInitialState() {
      return {
        role: 'student',
        tab: 'home',
        theme: 'light',
        scheduleDay: 'today',
        scheduleSubjectFilter: 'All',
        selectedLibraryTab: 'qbank',
        selectedQbankSubject: 'ent',
        topics: [
          {
            id: 't1',
            day: 'today',
            subject: 'ENT',
            chapter: 'Diseases of Middle Ear',
            title: 'Anatomy of Middle Ear & Medial Wall',
            subtopics: 'Boundaries, Promontory, Oval & Round windows, Intratympanic muscles',
            expectedMinutes: 45,
            mandatory: true,
            status: 'COMPLETED',
            completedAt: '08:15 AM',
          },
          {
            id: 't2',
            day: 'today',
            subject: 'Ophthalmology',
            chapter: 'Diseases of Conjunctiva',
            title: 'Trachoma — WHO Grading & SAFE Strategy',
            subtopics: 'TF/TI/TS/TT/CO grading, Herbert pits, Arlt line, Azithromycin regimen',
            expectedMinutes: 40,
            mandatory: true,
            status: 'IN_PROGRESS',
            completedAt: null,
          },
          {
            id: 't3',
            day: 'today',
            subject: 'PSM',
            chapter: 'Epidemiology',
            title: 'Case-Control vs Cohort Study Designs',
            subtopics: 'Odds ratio, Relative risk, Attributable risk, Confounding bias',
            expectedMinutes: 50,
            mandatory: true,
            status: 'NOT_STARTED',
            completedAt: null,
          },
          {
            id: 't4',
            day: 'yesterday',
            subject: 'FMT',
            chapter: 'Forensic Thanatology',
            title: 'Rigor Mortis & Postmortem Lividity',
            subtopics: 'Time since death estimation, Cadaveric spasm vs Rigor mortis',
            expectedMinutes: 35,
            mandatory: true,
            status: 'OVERDUE',
            completedAt: null,
          },
          {
            id: 't5',
            day: 'tomorrow',
            subject: 'ENT',
            chapter: 'Diseases of Ear',
            title: 'CSOM — Safe vs Unsafe Type & Complications',
            subtopics: 'Cholesteatoma pathogenesis, Mastoiditis, Lateral sinus thrombosis',
            expectedMinutes: 55,
            mandatory: true,
            status: 'NOT_STARTED',
            completedAt: null,
          },
        ],
        dailyTest: {
          title: 'Daily Theory Assessment — Today',
          durationSec: 25 * 60,
          remainingSec: 25 * 60,
          maxMarks: 20,
          started: false,
          submitted: false,
          submittedAt: null,
          timerId: null,
          questions: [
            {
              id: 'dq1',
              type: 'Short Answer',
              subject: 'ENT',
              topic: 'Anatomy of Middle Ear & Medial Wall',
              marks: 5,
              prompt: 'Enumerate the structures forming the medial (labyrinthine) wall of the middle ear and state the nerve supply of tensor tympani and stapedius.',
              rubricKeywords: ['promontory', 'oval window', 'round window', 'facial', 'mandibular', 'tensor tympani', 'stapedius'],
              modelAnswer: 'Medial wall: promontory (basal turn of cochlea), oval window (fenestra vestibuli), round window (fenestra cochleae), horizontal part of facial nerve canal, lateral semicircular canal prominence, processus cochleariformis. Tensor tympani: mandibular nerve (V3); Stapedius: nerve to stapedius (branch of facial nerve VII).',
              answer: '',
              attachmentName: '',
            },
            {
              id: 'dq2',
              type: 'Clinical Case',
              subject: 'Ophthalmology',
              topic: 'Trachoma — WHO Grading & SAFE Strategy',
              marks: 10,
              prompt: 'A 42-year-old rural patient presents with upper lid inward eyelash rubbing and linear tarsal scarring. Identify the diagnosis, give the WHO FISTO grading, and outline the SAFE strategy.',
              rubricKeywords: ['trachoma', 'chlamydia', 'arlt', 'herbert', 'trichiasis', 'surgery', 'azithromycin', 'facial', 'environmental'],
              modelAnswer: 'Diagnosis: Cicatricial Trachoma with trichiasis (Chlamydia trachomatis A, B, Ba, C). Signs: Arlt line, Herbert pits. WHO FISTO: TF (>=5 follicles >=0.5mm), TI, TS, TT (trichiasis), CO (corneal opacity). SAFE: Surgery for trichiasis, Antibiotics (single-dose oral azithromycin 20 mg/kg or 1g adult), Facial cleanliness, Environmental improvement.',
              answer: '',
              attachmentName: '',
            },
            {
              id: 'dq3',
              type: 'Structured',
              subject: 'PSM',
              topic: 'Case-Control vs Cohort Study Designs',
              marks: 5,
              prompt: 'Differentiate between Odds Ratio and Relative Risk, and mention two methods to control confounding at the design stage.',
              rubricKeywords: ['odds ratio', 'relative risk', 'cohort', 'case-control', 'matching', 'randomization', 'restriction'],
              modelAnswer: 'Relative Risk (cohort) = incidence in exposed / incidence in unexposed. Odds Ratio (case-control) = ad/bc, estimates RR when disease is rare. Design-stage confounding control: Randomization, Restriction, and Matching.',
              answer: '',
              attachmentName: '',
            },
          ],
        },
        formalExams: [
          {
            id: 'fe1',
            subject: 'Ophthalmology',
            title: 'MBBS III Part 1 — Ophthalmology Internal Assessment I',
            date: TODAY_LABEL,
            window: '09:00 AM – 06:00 PM',
            durationMin: 45,
            maxMarks: 30,
            passingMarks: 15,
            status: 'AVAILABLE',
            instructions: 'Answer all structured theory questions in clear MBBS examination format. Upload handwritten sheets if preferred.',
            questions: [
              {
                id: 'fq1',
                type: 'Long Answer',
                marks: 15,
                prompt: 'Describe the etiopathogenesis, clinical stages, signs, and management of Acute Congestive Angle-Closure Glaucoma.',
                rubricKeywords: ['pupillary block', 'shallow anterior chamber', 'iop', 'corneal edema', 'acetazolamide', 'mannitol', 'pilocarpine', 'iridotomy'],
                modelAnswer: 'Pupillary block in anatomically predisposed hypermetropic eye with shallow AC leads to rapid IOP rise. Stages: prodromal, constant instability, acute congestive, chronic, absolute. Emergency management: IV mannitol, oral/IV acetazolamide, topical timolol + pilocarpine once IOP lowers, followed by definitive Nd:YAG laser peripheral iridotomy in both eyes.',
                answer: '',
                attachmentName: '',
              },
              {
                id: 'fq2',
                type: 'Clinical Case',
                marks: 15,
                prompt: 'A 65-year-old diabetic presents with painless progressive diminution of vision and white pupillary reflex. Discuss differential diagnosis of leukocoria in adults and surgical management of senile cataract.',
                rubricKeywords: ['cataract', 'leukocoria', 'phacoemulsification', 'sics', 'iol', 'biometry', 'posterior capsule'],
                modelAnswer: 'Mature senile cataract is the commonest cause of adult leukocoria. Pre-op workup: visual acuity, IOP, syringing, keratometry & A-scan biometry (SRK-T), glycemic control. Surgery: Phacoemulsification with foldable PCIOL or Small Incision Cataract Surgery (SICS) under peribulbar/topical anesthesia.',
                answer: '',
                attachmentName: '',
              },
            ],
          },
          {
            id: 'fe2',
            subject: 'Community Medicine (PSM)',
            title: 'Preventive & Social Medicine — Mid-Term University Mock',
            date: 'Scheduled Next Week',
            window: '10:00 AM – 01:00 PM',
            durationMin: 180,
            maxMarks: 100,
            passingMarks: 50,
            status: 'UPCOMING',
            instructions: 'University-pattern Paper I covering Epidemiology, Screening, Nutrition, and National Health Programmes.',
            questions: [],
          },
        ],
        activeFormalExamId: null,
        submissions: [
          {
            id: 'sub_hist_1',
            kind: 'FORMAL_EXAM',
            title: 'ENT — Pre-Internal Theory Examination',
            subject: 'ENT',
            studentName: 'MBBS Student',
            submittedAt: '2 days ago · 04:18 PM',
            publishedAt: 'Yesterday · 11:05 AM',
            checksum: 'a4f91e30c82b7d14',
            evaluationVersion: 2,
            maxMarks: 25,
            passingMarks: 12.5,
            aiMarks: 20.5,
            finalMarks: 21.0,
            status: 'PUBLISHED',
            adminReason: 'Awarded +0.5 for neat labelled tympanic membrane diagram.',
            sheets: [
              { pageOrder: 1, fileName: 'ENT_PreInternal_Page1_TympanicMembrane.jpg', mimeType: 'image/jpeg', sha256: '9f84b2c1d0', ocrSnippet: 'Tympanic membrane has 3 layers: outer stratified squamous epithelium, middle fibrous layer (radiating + circular), inner mucosal layer. Nerve supply: auriculotemporal (V3), Arnold nerve (X), Jacobson nerve (IX).' },
              { pageOrder: 2, fileName: 'ENT_PreInternal_Page2_ASOM_Management.pdf', mimeType: 'application/pdf', sha256: '3c17e9a4b8', ocrSnippet: 'ASOM stages: (1) Tubal occlusion (2) Presuppuration (3) Suppuration (4) Resolution/Complication. Treatment: Oral Amoxicillin, analgesics, nasal decongestants, myringotomy when drum bulges with severe pain.' },
            ],
            versions: [
              { version: 1, action: 'AI Provisional Generated', actor: 'Strict MBBS AI Evaluator', role: 'SYSTEM_AI', aiMarks: 20.5, finalMarks: null, reason: 'Provisional rubric evaluation completed (hidden from student & parent).', time: '2 days ago · 04:20 PM' },
              { version: 2, action: 'Approved & Published', actor: 'Administrator', role: 'ADMIN', aiMarks: 20.5, finalMarks: 21.0, reason: 'Awarded +0.5 for neat labelled tympanic membrane diagram.', time: 'Yesterday · 11:05 AM' },
            ],
            questionResults: [
              {
                id: 'hq1',
                topic: 'Tympanic Membrane Anatomy',
                prompt: 'Describe the layers, blood supply, and nerve supply of the Tympanic Membrane.',
                studentAnswer: 'Tympanic membrane consists of outer epithelial, middle fibrous, and inner mucosal layers. Lateral surface supplied by auriculotemporal nerve (V3) and Arnold nerve (X); medial surface by tympanic branch of IX. Cone of light seen anteriorly.',
                maxMarks: 10,
                aiMarks: 8.5,
                finalMarks: 9.0,
                correctPoints: ['Outer epithelial, middle fibrous, inner mucosal layers identified', 'Auriculotemporal (V3) and Arnold nerve (X) lateral supply accurate'],
                equivalentWording: ['"tympanic branch of IX" credited as Jacobson nerve'],
                missingPoints: ['Cone of light anteroinferior quadrant detail omitted', 'Deep auricular & anterior tympanic arterial supply not enumerated'],
                incorrectStatements: [],
                contradictions: [],
                detailedExplanation: 'Strong anatomical structure and nerve supply coverage. Half a mark was initially deducted for omitting the specific anteroinferior quadrant of the cone of light and arterial branches; Admin added +0.5 for the accurately labelled diagram.',
                improvementSuggestions: ['Always specify anteroinferior quadrant for the cone of light', 'Add 2-line arterial supply (deep auricular + anterior tympanic arteries)'],
                textbookReference: 'Dhingra — Diseases of Ear, Nose and Throat, Ch. 1',
                modelAnswer: 'Three layers: outer stratified squamous, middle fibrous (radiating + circular, absent in pars flaccida), inner ciliated columnar/cuboidal mucosa. Cone of light: anteroinferior quadrant. Arterial supply: deep auricular (outer) & anterior tympanic/stylomastoid (inner). Sensory supply: auriculotemporal (V3), auricular branch of vagus (X) laterally; tympanic branch of glossopharyngeal (IX) medially.',
              },
              {
                id: 'hq2',
                topic: 'Acute Suppurative Otitis Media (ASOM)',
                prompt: 'Classify Otitis Media and outline management of Acute Suppurative Otitis Media (ASOM).',
                studentAnswer: 'Otitis media includes ASOM, CSOM, and OME. ASOM stages are tubal occlusion, presuppuration, suppuration, and resolution. Manage with oral amoxicillin, analgesics, decongestants, and myringotomy if bulging drum with persistent severe pain.',
                maxMarks: 15,
                aiMarks: 12.0,
                finalMarks: 12.0,
                correctPoints: ['All 4 stages of ASOM sequenced properly', 'Amoxicillin first-line therapy and myringotomy indications listed'],
                equivalentWording: ['"OME" credited as Otitis Media with Effusion'],
                missingPoints: ['Duration of antibiotic course (7–10 days) and pediatric dosage (40–50 mg/kg/day) omitted', 'Dry mopping & ear toilet steps not mentioned'],
                incorrectStatements: ['Omitted explicit distinction between safe (tubotympanic) and unsafe (atticoantral) CSOM in classification'],
                contradictions: [],
                detailedExplanation: 'Clear staging and surgical indication for myringotomy, but 3 marks deducted because MBBS theory rubrics require explicit antibiotic dose/duration and complete CSOM sub-classification.',
                improvementSuggestions: ['Memorize exact first-line antibiotic dosing & 7–10 day duration', 'Draw a quick tree diagram for Otitis Media classification'],
                textbookReference: 'Dhingra — Diseases of Ear, Nose and Throat, Ch. 11',
                modelAnswer: 'Stages: tubal occlusion, presuppuration, suppuration, resolution/complication. Management: oral amoxicillin (40–50 mg/kg/day for 7–10 days) or amoxicillin-clavulanate, nasal decongestants, analgesics, dry mopping, and myringotomy if bulging drum with persistent severe pain.',
              },
            ],
          },
        ],
        mistakeNotebook: [
          {
            id: 'mst_sub_hist_1_hq1',
            submissionId: 'sub_hist_1',
            assessmentTitle: 'ENT — Pre-Internal Theory Examination',
            subject: 'ENT',
            topic: 'Tympanic Membrane Anatomy',
            prompt: 'Describe the layers, blood supply, and nerve supply of the Tympanic Membrane.',
            awardedMarks: 9.0,
            maxMarks: 10,
            missingPoints: ['Cone of light anteroinferior quadrant detail omitted', 'Deep auricular & anterior tympanic arterial supply not enumerated'],
            incorrectStatements: [],
            modelAnswer: 'Outer stratified squamous, middle fibrous (absent in pars flaccida), inner mucosal. Cone of light: anteroinferior quadrant. Blood supply: deep auricular (outer) & anterior tympanic (inner).',
            masteryStatus: 'NEEDS_REVISION',
            revisionCount: 0,
            retryAttempts: [],
            personalNotes: '',
          },
          {
            id: 'mst_sub_hist_1_hq2',
            submissionId: 'sub_hist_1',
            assessmentTitle: 'ENT — Pre-Internal Theory Examination',
            subject: 'ENT',
            topic: 'Acute Suppurative Otitis Media (ASOM)',
            prompt: 'Classify Otitis Media and outline management of Acute Suppurative Otitis Media (ASOM).',
            awardedMarks: 12.0,
            maxMarks: 15,
            missingPoints: ['Duration of antibiotic course (7–10 days) and pediatric dosage (40–50 mg/kg/day) omitted', 'Dry mopping & ear toilet steps not mentioned'],
            incorrectStatements: ['Omitted explicit distinction between safe (tubotympanic) and unsafe (atticoantral) CSOM in classification'],
            modelAnswer: 'Amoxicillin 40–50 mg/kg/day for 7–10 days, analgesics, nasal decongestants, dry mopping, myringotomy for bulging TM with persistent pain.',
            masteryStatus: 'IN_REVISION',
            revisionCount: 1,
            retryAttempts: [],
            personalNotes: 'Remember SAFE = Tubotympanic, UNSAFE = Atticoantral (cholesteatoma).',
          },
        ],
        postTestReviewSubId: 'sub_hist_1',
        postTestReviewTab: 'results',
        answerPaperViewMode: 'original',
        retryingMistakeId: null,
        reviewingSubmissionId: null,
        auditLogs: [
          { time: '08:15 AM', actor: 'Student', action: 'Marked ENT topic "Anatomy of Middle Ear & Medial Wall" as Completed.' },
          { time: 'Yesterday', actor: 'Administrator', action: 'Published ENT Pre-Internal Theory Examination result (21.0 / 25).' },
        ],
        qaChecks: {
          q1: false,
          q2: false,
          q3: false,
          q4: false,
          q5: false,
          q6: false,
          q7: false,
        },
        adminSection: 'evaluations',
        reviewPolicy: {
          gracePeriodHours: 12,
          lowRatingThreshold: 2,
        },
        parentDailyReviews: [
          {
            id: 'stu_301_yesterday',
            dayKey: 'yesterday',
            dayLabel: 'Yesterday',
            studentUid: 'stu_301',
            studentCode: 'MED-301',
            studentName: 'Aarav Sharma',
            parentUid: 'parent_demo_meera',
            parentName: 'Meera Sharma',
            relationship: 'Mother',
            starRating: 4,
            feedback: 'Good consistency on ENT revision; please watch FMT overdue topic.',
            submittedAt: 'Yesterday · 08:45 PM',
            isLowRating: false,
            adminReviewed: false,
            adminReviewNote: '',
            isAdminCorrected: false,
            originalStarRating: null,
            correctionReason: '',
          },
        ],
        tomorrowUnlockOverride: {
          active: false,
          adminName: '',
          reason: '',
          time: '',
          simulatedGraceExpired: false,
        },
        draftReviewRating: 0,
        draftReviewFeedback: '',
        studentActiveStudyPkgId: null,
        studentStudyTab: 'notes',
        studentSelectedMarks: 5,
        studentFlashcardIndex: 0,
        studentFlashcardRevealed: false,
        studentFlashcardFilter: 'ALL',
        adminSelectedNotesPkgId: 'pkg_ent_middle_ear',
        adminNotesSubTab: 'library',
        notesStudioPackages: [
          {
            packageId: 'pkg_ent_middle_ear',
            mbbsYear: '3rd MBBS',
            subject: 'ENT',
            unit: 'Unit I — Otology',
            chapter: 'Diseases of Middle Ear',
            topic: 'Anatomy of Middle Ear & Medial Wall',
            subtopic: 'Boundaries, Promontory, Oval & Round Windows',
            linkedScheduleTopicId: 't1',
            sourceType: 'Handwritten Notes',
            workflowStatus: 'APPROVED_PUBLISHED',
            versionNumber: 4,
            configuredMarks: [2, 5, 10, 15],
            pages: [
              { pageOrder: 1, fileName: 'ENT_MiddleEar_Page1.jpg', sizeKb: 420 },
              { pageOrder: 2, fileName: 'ENT_MiddleEar_MedialWall_Diagram.jpg', sizeKb: 515 },
            ],
            ocr: {
              verified: true,
              text: '[Page 1] Middle Ear (Tympanic Cavity): 6-walled air-filled cleft in petrous temporal bone. Roof: Tegmen tympani. Floor: Jugular bulb. Medial wall: Promontory (basal turn of cochlea), Oval window (stapes footplate), Round window (secondary TM), Horizontal facial canal, Lateral SCC.\\n[Page 2] Diagram: Medial wall landmarks — Processus cochleariformis (tensor tympani tendon), Pyramid (stapedius), Sinus tympani. [UNREADABLE: faint margin note on Prussak space dimensions — verified manually by Admin].',
              unclearSections: [
                { page: 2, hint: 'Bottom margin', reason: 'Faint pencil annotation — resolved by Admin during verification' },
              ],
              diagrams: [
                { page: 2, title: 'Medial Wall of Middle Ear', labels: ['Promontory', 'Oval Window', 'Round Window', 'Facial Canal', 'Processus Cochleariformis'] },
              ],
            },
            examNotes: {
              summary: 'Comprehensive MBBS university exam notes for Middle Ear anatomy and medial wall landmarks, preserving uploaded faculty notes with separated AI clarifications.',
              sections: [
                {
                  title: '1. Definition & Boundaries',
                  sourcePages: [1],
                  uploadedPoints: [
                    'Air-filled six-walled cleft in the petrous temporal bone between tympanic membrane and inner ear.',
                    'Roof formed by tegmen tympani separating middle ear from middle cranial fossa; floor overlies jugular bulb.',
                  ],
                  aiSupplementary: [
                    'Clinically divided into epitympanum (attic), mesotympanum, and hypotympanum relative to the tympanic membrane.',
                  ],
                },
                {
                  title: '2. Medial Wall Landmarks & Clinical Correlations',
                  sourcePages: [1, 2],
                  uploadedPoints: [
                    'Promontory formed by basal turn of cochlea; oval window lodges stapes footplate; round window closed by secondary tympanic membrane.',
                    'Horizontal segment of facial nerve canal runs just superior to the oval window; processus cochleariformis hooks tensor tympani tendon.',
                  ],
                  aiSupplementary: [
                    'Dehiscent facial nerve canal above the oval window places CN VII at high risk during middle ear surgery.',
                  ],
                },
              ],
              markWise: [
                { marks: 2, prompt: 'Enumerate 4 landmarks on the medial wall of the middle ear.', intro: 'The medial (labyrinthine) wall separates the middle ear from the inner ear.', sourcePoints: ['Promontory (basal turn of cochlea)', 'Oval window (fenestra vestibuli)', 'Round window (fenestra cochleae)', 'Horizontal facial canal & lateral SCC prominence'], suppPoints: ['Draw a quick 4-label box diagram to score full 2/2.'] },
                { marks: 5, prompt: 'Write a short note on the Medial Wall of the Middle Ear.', intro: 'The medial wall forms the lateral boundary of the inner ear and houses critical surgical landmarks.', sourcePoints: ['Promontory with tympanic plexus', 'Oval window closed by stapes footplate and annular ligament', 'Round window covered by secondary tympanic membrane', 'Facial nerve canal (tympanic segment) and processus cochleariformis'], suppPoints: ['Clinical note: Sinus tympani lies medial to the pyramidal eminence and hides residual cholesteatoma.'] },
                { marks: 10, prompt: 'Describe the boundaries, contents, and applied anatomy of the Middle Ear cleft.', intro: 'The middle ear cleft comprises the Eustachian tube, tympanic cavity, aditus, antrum, and mastoid air cells.', sourcePoints: ['All 6 walls: Roof (tegmen), Floor (jugular bulb), Medial (promontory/windows/CN VII), Lateral (TM), Anterior (Eustachian tube + ICA), Posterior (aditus + pyramid)', 'Contents: Ossicles (malleus, incus, stapes), tensor tympani & stapedius muscles, chorda tympani, tympanic plexus'], suppPoints: ['Applied anatomy: Tegmen erosion -> temporal lobe abscess; jugular bulb dehiscence -> pulsatile tinnitus.'] },
                { marks: 15, prompt: 'Give a detailed account of Middle Ear anatomy with labelled diagrams and surgical correlations.', intro: 'Systematic university long-essay structure covering walls, compartments, ossicular chain, neurovascular supply, and surgical landmarks.', sourcePoints: ['Complete 6-wall anatomy traced to Pages 1–2', 'Medial wall diagram with Promontory, Oval/Round windows, Facial Canal, Processus Cochleariformis', 'Intratympanic muscles & nerve supply (V3 to tensor tympani; VII to stapedius)'], suppPoints: ['Surgical relevance in mastoidectomy, myringoplasty, and stapedotomy; highlight facial recess & sinus tympani.'] },
              ],
              recallQuestions: [
                { id: 'rq1', q: 'Which structure forms the promontory on the medial wall?', a: 'Basal turn of the cochlea (Page 1).' },
                { id: 'rq2', q: 'Which nerve canal lies immediately superior to the oval window?', a: 'Horizontal (tympanic) segment of the Facial Nerve (CN VII) (Page 1–2).' },
              ],
            },
            flashcards: [
              { id: 'fc1', category: 'Definition & Classification', front: 'What forms the roof and floor of the tympanic cavity?', back: 'Roof: Tegmen tympani. Floor: Superior bulb of internal jugular vein.', pageRef: 1, supp: false, difficult: false, reps: 1, intervalDays: 1, lapses: 0 },
              { id: 'fc2', category: 'Q & A', front: 'Which structure closes the oval window (fenestra vestibuli)?', back: 'Footplate of the stapes held by the annular ligament.', pageRef: 1, supp: false, difficult: false, reps: 0, intervalDays: 0, lapses: 0 },
              { id: 'fc3', category: 'Facts & Differences', front: 'Compare nerve supply: Tensor tympani vs Stapedius.', back: 'Tensor tympani: Mandibular nerve (V3). Stapedius: Nerve to stapedius from Facial nerve (CN VII).', pageRef: 2, supp: true, difficult: true, reps: 0, intervalDays: 0, lapses: 1 },
              { id: 'fc4', category: 'Clinical Case', front: 'A patient with CSOM develops temporal lobe abscess. Which wall of the middle ear eroded?', back: 'The roof (Tegmen tympani), which separates the middle ear from the middle cranial fossa.', pageRef: 1, supp: true, difficult: false, reps: 0, intervalDays: 0, lapses: 0 },
              { id: 'fc5', category: 'Investigation & Diagnosis', front: 'Why is HRCT temporal bone critical before middle ear surgery?', back: 'Detects tegmen dehiscence, dehiscent facial canal above the oval window, and high-riding jugular bulb.', pageRef: 2, supp: true, difficult: false, reps: 0, intervalDays: 0, lapses: 0 },
              { id: 'fc6', category: 'High-Yield Exam', front: 'What is the landmark for the anterior end of the horizontal facial canal?', back: 'Processus cochleariformis (pulley for tensor tympani tendon).', pageRef: 2, supp: false, difficult: false, reps: 0, intervalDays: 0, lapses: 0 },
            ],
            versions: [
              { v: 4, action: 'APPROVED_AND_PUBLISHED', by: 'Admin', summary: 'Approved & published ENT Middle Ear notes (6 flashcards) to Student Schedule.', time: 'Yesterday · 07:10 PM' },
              { v: 3, action: 'AI_GENERATED_DRAFT', by: 'Admin', summary: 'Generated 2/5/10/15-mark notes & 6 flashcards via free-tier Gemini.', time: 'Yesterday · 07:05 PM' },
              { v: 2, action: 'OCR_VERIFIED', by: 'Admin', summary: 'Verified OCR across 2 pages and resolved 1 unclear margin note.', time: 'Yesterday · 07:02 PM' },
              { v: 1, action: 'UPLOADED', by: 'Admin', summary: 'Uploaded 2 handwritten pages in original order.', time: 'Yesterday · 06:58 PM' },
            ],
            revisionCount: 0,
          },
        ],
        students: [
          { uid: 'stu_301', code: 'MED-301', name: 'Aarav Sharma', year: '3rd MBBS Part-I' },
          { uid: 'stu_302', code: 'MED-302', name: 'Diya Verma', year: '2nd MBBS' },
        ],
        parentAuth: {
          loggedIn: false,
          method: 'email',
          registerMode: true,
          parentUid: '',
          parentName: '',
          contact: '',
          contactVerified: false,
          otpSent: false,
          showAddLinkForm: false,
        },
        selectedAdminStudentUid: 'stu_301',
        lastGeneratedInviteCode: null,
        parentInvitations: [],
        parentLinkRequests: [],
        parentLinks: [
          {
            id: 'link_demo_1',
            parentUid: 'parent_demo_meera',
            parentName: 'Meera Sharma',
            verifiedContact: 'meera.sharma@family.com',
            studentUid: 'stu_301',
            studentCode: 'MED-301',
            studentName: 'Aarav Sharma',
            relationship: 'Mother',
            status: 'ACTIVE',
            approvedAt: 'Yesterday · 10:15 AM',
            revokeReason: '',
          },
        ],
        selectedLinkedStudentUid: 'stu_301',
        parentSubTab: 'overview',
        parentNotificationPrefs: {
          dailyScheduleCompleted: true,
          dailyTestSubmitted: true,
          formalExamCompleted: true,
          resultsPublished: true,
          missedTests: true,
          overdueTopics: true,
          weeklyReportAvailable: true,
        },
        parentMessages: [
          {
            id: 'pm1',
            sender: 'PARENT',
            senderName: 'Meera Sharma (Mother)',
            time: 'Yesterday · 06:10 PM',
            subject: 'Ophthalmology Overdue Topic',
            body: 'Could you confirm whether the Trachoma clinical case topic will be reviewed before the Internal Assessment?',
          },
          {
            id: 'pm2',
            sender: 'ADMIN',
            senderName: 'Dr. Academic Coordinator',
            time: 'Yesterday · 07:05 PM',
            subject: 'Re: Ophthalmology Overdue Topic',
            body: 'Yes, faculty will cover Trachoma WHO grading tomorrow morning and students must complete today’s topic before the daily test.',
          },
        ],
        qbankCache: {},
        notesCache: null,
      };
    }

    let state = createInitialState();

    const QA_SCENARIOS = [
      {
        id: 'q1',
        title: '1. Daily Schedule & Test Unlock Gate',
        desc: 'Check off the remaining mandatory Today topics on Schedule. Confirm progress hits 100% and unlocks Daily Theory Test.',
        jump: { tab: 'schedule', role: 'student' },
      },
      {
        id: 'q2',
        title: '2. Daily Theory Test + AI Evaluation',
        desc: 'Start the unlocked Daily Theory Test, type an answer or attach a photo/PDF, submit, and inspect per-question rubric evaluation.',
        jump: { tab: 'dailytest', role: 'student' },
      },
      {
        id: 'q3',
        title: '3. Separate Formal Examination Centre',
        desc: 'Open Formal Exams, start the available Ophthalmology Internal Assessment, submit answers, and confirm it stays separate from Daily Tests.',
        jump: { tab: 'formalexam', role: 'student' },
      },
      {
        id: 'q4',
        title: '4. Admin Review, Override & Publish',
        desc: 'Switch to Admin Role, open a submitted test in Evaluation Review, adjust marks with a reason, and publish final results.',
        jump: { tab: 'analytics', role: 'admin' },
      },
      {
        id: 'q5',
        title: '5. Real Bundled MBBS Q-Banks & Notes',
        desc: 'On Home, browse the actual Times Medico Q-Bank questions and pre-generated compendium notes loaded from app assets.',
        jump: { tab: 'home', role: 'student' },
      },
      {
        id: 'q6',
        title: '6. Parent Login, Invite Linking & Admin Approval',
        desc: 'Open Admin -> Parent Linking to generate a 24h single-use code, then switch to Parent Role to register/login, redeem the code, approve in Admin, and inspect the read-only published portal.',
        jump: { tab: 'home', role: 'parent' },
      },
      {
        id: 'q7',
        title: '7. Parent Daily Satisfaction Review & Next-Day Unlock Gate',
        desc: 'Complete Today’s topics + Daily Test, check Schedule -> Tomorrow (locked), submit a 1–5★ review in Parent Role -> Daily Review (or grant an Admin Override in Admin -> Satisfaction) to unlock Tomorrow.',
        jump: { tab: 'schedule', role: 'student' },
      },
    ];

    function showToast(msg) {
      const el = document.getElementById('m-toast');
      el.textContent = msg;
      el.classList.add('show');
      clearTimeout(el._t);
      el._t = setTimeout(() => el.classList.remove('show'), 2600);
    }

    function getTodayStats() {
      const todayMandatory = state.topics.filter((t) => t.day === 'today' && t.mandatory);
      const completed = todayMandatory.filter((t) => t.status === 'COMPLETED').length;
      const total = todayMandatory.length;
      const pct = total === 0 ? 100 : Math.round((completed / total) * 100);
      return { total, completed, remaining: total - completed, pct, unlocked: total > 0 && completed === total };
    }

    function getTomorrowUnlockGate() {
      const stats = getTodayStats();
      const topicsDone = stats.unlocked;
      const testSubmitted = Boolean(state.dailyTest.submitted);
      const todayReview = state.parentDailyReviews.find((r) => r.dayKey === 'today') || null;
      const override = state.tomorrowUnlockOverride;
      const reviewSubmitted = Boolean(todayReview);
      const isUnlocked = Boolean(override.active) || (topicsDone && testSubmitted && reviewSubmitted);
      const readyForParentReview = topicsDone && testSubmitted && !reviewSubmitted && !override.active;
      return {
        topicsDone,
        testSubmitted,
        reviewSubmitted,
        todayReview,
        overrideActive: Boolean(override.active),
        overrideReason: override.reason || '',
        graceExpired: Boolean(override.simulatedGraceExpired) && readyForParentReview,
        readyForParentReview,
        isUnlocked,
        completedCount: stats.completed,
        totalCount: stats.total,
      };
    }

    function evaluateQuestions(questions) {
      return questions.map((q) => {
        const text = (q.answer || '').toLowerCase();
        const hasAttachment = Boolean(q.attachmentName);
        const matched = q.rubricKeywords.filter((kw) => text.includes(kw));
        const missing = q.rubricKeywords.filter((kw) => !text.includes(kw));
        let ratio = q.rubricKeywords.length ? matched.length / q.rubricKeywords.length : 0;
        if (hasAttachment && ratio < 0.65) {
          ratio = Math.max(ratio, 0.72);
        }
        if (text.trim().length > 40 && ratio === 0) {
          ratio = 0.35;
        }
        const aiMarks = Math.round(q.marks * Math.min(1, ratio) * 2) / 2;
        return {
          prompt: q.prompt,
          maxMarks: q.marks,
          aiMarks,
          finalMarks: aiMarks,
          studentAnswer: q.answer || (hasAttachment ? '[Handwritten sheet uploaded: ' + q.attachmentName + ']' : '[No answer entered]'),
          attachmentName: q.attachmentName || '',
          correctPoints: matched.length
            ? matched.slice(0, 4).map((k) => 'Covered key medical concept: ' + k)
            : hasAttachment
              ? ['Handwritten answer sheet parsed and mapped to rubric criteria']
              : ['No rubric keywords matched in submitted response'],
          missingPoints: missing.length
            ? missing.slice(0, 3).map((k) => 'Missing essential point: ' + k)
            : ['All core rubric points addressed'],
          modelAnswer: q.modelAnswer,
        };
      });
    }

    function el(tag, props = {}, ...children) {
      const node = document.createElement(tag);
      for (const [k, v] of Object.entries(props)) {
        if (k === 'className') node.className = v;
        else if (k === 'text') node.textContent = v;
        else if (k === 'style' && typeof v === 'object') Object.assign(node.style, v);
        else if (k.startsWith('on') && typeof v === 'function') node.addEventListener(k.slice(2).toLowerCase(), v);
        else if (v !== null && v !== undefined && v !== false) node.setAttribute(k, v === true ? '' : String(v));
      }
      for (const child of children.flat()) {
        if (child === null || child === undefined || child === false) continue;
        node.appendChild(typeof child === 'string' ? document.createTextNode(child) : child);
      }
      return node;
    }

    function formatClock(sec) {
      const m = Math.floor(sec / 60);
      const s = sec % 60;
      return String(m).padStart(2, '0') + ':' + String(s).padStart(2, '0');
    }

    function startDailyTimer() {
      if (state.dailyTest.timerId) return;
      state.dailyTest.timerId = setInterval(() => {
        if (!state.dailyTest.started || state.dailyTest.submitted) {
          clearInterval(state.dailyTest.timerId);
          state.dailyTest.timerId = null;
          return;
        }
        state.dailyTest.remainingSec = Math.max(0, state.dailyTest.remainingSec - 1);
        const clockEl = document.getElementById('daily-timer-val');
        if (clockEl) clockEl.textContent = formatClock(state.dailyTest.remainingSec);
      }, 1000);
    }

    function renderHome(body) {
      const stats = getTodayStats();
      const pendingReviewCount = state.submissions.filter((s) => s.status !== 'PUBLISHED').length;
      const publishedSubs = state.submissions.filter((s) => s.status === 'PUBLISHED');
      const avgPct = publishedSubs.length
        ? Math.round(publishedSubs.reduce((acc, s) => acc + (s.finalMarks / s.maxMarks) * 100, 0) / publishedSubs.length)
        : 0;

      body.append(
        el('div', { className: 'm-card' },
          el('p', { className: 'm-kicker', text: TODAY_LABEL + ' · ' + (state.role === 'admin' ? 'Administrator Mode' : 'MBBS Student Workspace') }),
          el('h2', { className: 'm-h2', text: state.role === 'admin' ? 'Academic Control Overview' : 'Today’s MBBS Study Focus' }),
          el('div', { className: 'm-progress-track' },
            el('div', { className: 'm-progress-fill', style: { width: stats.pct + '%' } }),
          ),
          el('div', { className: 'm-meta' },
            el('span', { className: 'm-mono', text: stats.completed + '/' + stats.total + ' mandatory topics done' }),
            el('span', { text: '·' }),
            el('span', {
              className: stats.unlocked ? 'm-state-ok' : 'm-state-warn',
              text: stats.unlocked ? 'Daily Test Unlocked' : stats.remaining + ' left to unlock Daily Test',
            }),
          ),
          el('button', {
            type: 'button',
            className: 'm-btn',
            text: stats.unlocked ? 'Open Daily Theory Test' : 'Continue Daily Schedule',
            onClick: () => setTab(stats.unlocked ? 'dailytest' : 'schedule'),
          }),
        ),
        el('div', { className: 'm-metrics-2' },
          el('div', { className: 'm-stat' },
            el('span', { className: 'm-stat-val', text: stats.pct + '%' }),
            el('span', { className: 'm-stat-lbl', text: 'Today Completion' }),
          ),
          el('div', { className: 'm-stat' },
            el('span', { className: 'm-stat-val', text: state.role === 'admin' ? String(pendingReviewCount) : avgPct + '%' }),
            el('span', { className: 'm-stat-lbl', text: state.role === 'admin' ? 'Pending Reviews' : 'Published Average' }),
          ),
        ),
      );

      // Bundled offline MBBS asset browser
      const libCard = el('div', { className: 'm-card' },
        el('div', { className: 'm-row-between' },
          el('h3', { className: 'm-h3', text: 'Bundled MBBS Study Assets' }),
          el('span', { className: 'm-kicker', text: 'Offline APK data' }),
        ),
        el('div', { className: 'm-tabs' },
          el('button', {
            type: 'button',
            className: 'm-tab' + (state.selectedLibraryTab === 'qbank' ? ' active' : ''),
            text: 'TM Q-Bank',
            onClick: () => { state.selectedLibraryTab = 'qbank'; renderMobile(); },
          }),
          el('button', {
            type: 'button',
            className: 'm-tab' + (state.selectedLibraryTab === 'notes' ? ' active' : ''),
            text: 'Compendium Notes',
            onClick: () => { state.selectedLibraryTab = 'notes'; renderMobile(); },
          }),
        ),
      );

      if (state.selectedLibraryTab === 'qbank') {
        const subjRow = el('div', { className: 'm-tabs' });
        for (const [k, label] of [['ent', 'ENT'], ['ophth', 'Ophth'], ['spm', 'PSM'], ['fmt', 'FMT']]) {
          subjRow.append(
            el('button', {
              type: 'button',
              className: 'm-tab' + (state.selectedQbankSubject === k ? ' active' : ''),
              text: label,
              onClick: () => { state.selectedQbankSubject = k; loadQbank(k); },
            }),
          );
        }
        libCard.append(subjRow);
        const cached = state.qbankCache[state.selectedQbankSubject];
        if (!cached) {
          libCard.append(el('p', { className: 'm-text', text: 'Loading bundled TM question bank…' }));
          loadQbank(state.selectedQbankSubject);
        } else {
          libCard.append(el('p', { className: 'm-kicker', text: cached.subject + ' · ' + cached.totalChapters + ' chapters' }));
          for (const item of cached.items.slice(0, 5)) {
            libCard.append(
              el('div', { style: { paddingTop: '8px', borderTop: '1px solid var(--m-border)' } },
                el('div', { className: 'm-meta' },
                  el('span', { text: item.chapter }),
                  el('span', { text: '·' }),
                  el('span', { className: 'm-mono', text: item.stars }),
                ),
                el('p', { style: { margin: '4px 0 0', fontSize: '13px', fontWeight: '500' }, text: item.text }),
              ),
            );
          }
        }
      } else {
        if (!state.notesCache) {
          libCard.append(el('p', { className: 'm-text', text: 'Loading pre-generated MBBS notes…' }));
          loadNotes();
        } else {
          libCard.append(el('p', { className: 'm-kicker', text: state.notesCache.count + ' pre-generated notes bundled in APK' }));
          for (const note of state.notesCache.notes.slice(0, 4)) {
            libCard.append(
              el('div', { style: { paddingTop: '8px', borderTop: '1px solid var(--m-border)' } },
                el('div', { className: 'm-meta' },
                  el('span', { text: note.subject }),
                  el('span', { text: '·' }),
                  el('span', { text: note.chapter }),
                  el('span', { text: '·' }),
                  el('span', { className: 'm-mono', text: note.marks + 'M' }),
                ),
                el('p', { style: { margin: '4px 0', fontSize: '13.5px', fontWeight: '600' }, text: note.question }),
                el('p', { className: 'm-text', text: note.understand.slice(0, 170) + (note.understand.length > 170 ? '…' : '') }),
              ),
            );
          }
        }
      }

      body.append(libCard);
    }

    function renderSchedule(body) {
      if (state.role === 'student' && state.studentActiveStudyPkgId) {
        const pkg = state.notesStudioPackages.find(
          (p) => p.packageId === state.studentActiveStudyPkgId && p.workflowStatus === 'APPROVED_PUBLISHED',
        );
        if (pkg) {
          renderStudentTopicStudyView(body, pkg);
          return;
        }
        state.studentActiveStudyPkgId = null;
      }
      const stats = getTodayStats();

      body.append(
        el('div', { className: 'm-card m-card-tight' },
          el('div', { className: 'm-row-between' },
            el('div', {},
              el('p', { className: 'm-kicker', text: TODAY_LABEL }),
              el('h2', { className: 'm-h2', text: 'Daily Academic Schedule' }),
            ),
            el('span', { className: 'm-stat-val', style: { fontSize: '20px' }, text: stats.pct + '%' }),
          ),
          el('div', { className: 'm-progress-track' },
            el('div', { className: 'm-progress-fill', style: { width: stats.pct + '%' } }),
          ),
          el('div', { className: 'm-tabs' },
            ...[['yesterday', 'Yesterday'], ['today', 'Today'], ['tomorrow', 'Tomorrow']].map(([d, lbl]) =>
              el('button', {
                type: 'button',
                className: 'm-tab' + (state.scheduleDay === d ? ' active' : ''),
                text: lbl,
                onClick: () => { state.scheduleDay = d; renderMobile(); },
              }),
            ),
          ),
          el('div', { className: 'm-tabs' },
            ...['All', 'ENT', 'Ophthalmology', 'PSM', 'FMT'].map((subj) =>
              el('button', {
                type: 'button',
                className: 'm-tab' + (state.scheduleSubjectFilter === subj ? ' active' : ''),
                text: subj === 'Ophthalmology' ? 'Ophth' : subj,
                onClick: () => { state.scheduleSubjectFilter = subj; renderMobile(); },
              }),
            ),
          ),
        ),
      );

      if (state.role === 'admin') {
        const subjectIn = el('select', { className: 'm-select' },
          ...['ENT', 'Ophthalmology', 'PSM', 'FMT'].map((s) => el('option', { value: s, text: s })),
        );
        const chapterIn = el('input', { className: 'm-input', placeholder: 'Chapter (e.g. Diseases of Lens)' });
        const titleIn = el('input', { className: 'm-input', placeholder: 'Topic title' });
        const minsIn = el('input', { className: 'm-input', type: 'number', value: '45', min: '10', max: '180' });

        body.append(
          el('div', { className: 'm-card' },
            el('h3', { className: 'm-h3', text: 'Admin · Assign Scheduled Topic' }),
            el('div', {}, el('label', { className: 'm-label', text: 'Subject' }), subjectIn),
            el('div', {}, el('label', { className: 'm-label', text: 'Chapter' }), chapterIn),
            el('div', {}, el('label', { className: 'm-label', text: 'Topic Title' }), titleIn),
            el('div', {}, el('label', { className: 'm-label', text: 'Expected Minutes' }), minsIn),
            el('button', {
              type: 'button',
              className: 'm-btn',
              text: 'Add Topic to ' + state.scheduleDay,
              onClick: () => {
                const title = titleIn.value.trim();
                if (!title) { showToast('Enter a topic title first.'); return; }
                state.topics.unshift({
                  id: 't_' + Date.now(),
                  day: state.scheduleDay,
                  subject: subjectIn.value,
                  chapter: chapterIn.value.trim() || 'Core Syllabus',
                  title,
                  subtopics: 'Administrator-assigned mandatory revision topic',
                  expectedMinutes: Number(minsIn.value) || 45,
                  mandatory: true,
                  status: 'NOT_STARTED',
                  completedAt: null,
                });
                state.auditLogs.unshift({
                  time: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
                  actor: 'Administrator',
                  action: 'Scheduled "' + title + '" (' + subjectIn.value + ') for ' + state.scheduleDay + '.',
                });
                showToast('Topic scheduled for ' + state.scheduleDay + '.');
                renderMobile();
              },
            }),
          ),
        );
      }

      const filtered = state.topics.filter(
        (t) =>
          t.day === state.scheduleDay &&
          (state.scheduleSubjectFilter === 'All' || t.subject === state.scheduleSubjectFilter),
      );

      const tomorrowGate = getTomorrowUnlockGate();
      const isTomorrowLockedForStudent = state.scheduleDay === 'tomorrow' && state.role === 'student' && !tomorrowGate.isUnlocked;

      if (state.scheduleDay === 'tomorrow') {
        body.append(
          el('div', {
            className: 'm-card m-card-tight',
            style: {
              borderColor: tomorrowGate.isUnlocked ? 'var(--ok)' : tomorrowGate.graceExpired ? 'var(--danger)' : 'var(--warn)',
            },
          },
            el('div', { className: 'm-row-between' },
              el('h3', {
                className: 'm-h3 ' + (tomorrowGate.isUnlocked ? 'm-state-ok' : 'm-state-warn'),
                text: tomorrowGate.overrideActive
                  ? 'Tomorrow Unlocked (Admin Override)'
                  : tomorrowGate.isUnlocked
                    ? 'Tomorrow’s Schedule Unlocked'
                    : 'Tomorrow’s Schedule Locked',
              }),
              el('span', {
                className: 'm-mono',
                style: { fontSize: '11.5px' },
                text: tomorrowGate.isUnlocked ? 'OPEN' : 'LOCKED',
              }),
            ),
            el('p', {
              className: 'm-text',
              text: '1. Today’s mandatory topics: ' + (tomorrowGate.topicsDone ? 'Done (' + tomorrowGate.completedCount + '/' + tomorrowGate.totalCount + ')' : 'Pending (' + tomorrowGate.completedCount + '/' + tomorrowGate.totalCount + ')'),
            }),
            el('p', {
              className: 'm-text',
              text: '2. Today’s Daily Theory Test: ' + (tomorrowGate.testSubmitted ? 'Submitted' : 'Not Submitted'),
            }),
            el('p', {
              className: 'm-text',
              text: '3. Parent Daily Satisfaction Review: ' + (tomorrowGate.overrideActive
                ? 'Admin Override Active (' + tomorrowGate.overrideReason + ')'
                : tomorrowGate.reviewSubmitted
                  ? 'Submitted (' + tomorrowGate.todayReview.starRating + '/5 ★)'
                  : tomorrowGate.graceExpired
                    ? 'Grace Period Expired — Admin Notified for Override'
                    : 'Pending Guardian Rating (Grace: ' + state.reviewPolicy.gracePeriodHours + 'h)'),
            }),
            !tomorrowGate.isUnlocked && tomorrowGate.readyForParentReview
              ? el('div', { style: { display: 'flex', gap: '8px', marginTop: '4px' } },
                  el('button', {
                    type: 'button',
                    className: 'm-btn m-btn-sm',
                    style: { flex: '1' },
                    text: 'Open Parent Review',
                    onClick: () => {
                      state.parentAuth.loggedIn = true;
                      state.parentAuth.parentUid = 'parent_demo_meera';
                      state.parentAuth.parentName = 'Meera Sharma';
                      state.parentAuth.contact = 'meera.sharma@family.com';
                      state.parentAuth.contactVerified = true;
                      state.parentSubTab = 'dailyreview';
                      setRole('parent');
                    },
                  }),
                  el('button', {
                    type: 'button',
                    className: 'm-btn m-btn-sm m-btn-secondary',
                    style: { flex: '1' },
                    text: 'Admin Override',
                    onClick: () => {
                      state.adminSection = 'satisfaction';
                      state.role = 'admin';
                      state.tab = 'analytics';
                      renderMobile();
                    },
                  }),
                )
              : null,
          ),
        );
      }

      if (!filtered.length) {
        body.append(el('div', { className: 'm-card' }, el('p', { className: 'm-text', text: 'No topics scheduled for this filter.' })));
      }

      for (const topic of filtered) {
        const isDone = topic.status === 'COMPLETED';
        const statusClass =
          topic.status === 'COMPLETED' ? 'm-state-ok' : topic.status === 'OVERDUE' ? 'm-state-danger' : 'm-state-warn';
        const statusLabel = topic.status.replace('_', ' ');

        const card = el('div', { className: 'm-card m-card-tight', style: isTomorrowLockedForStudent ? { opacity: '0.68' } : {} },
          el('div', { className: 'm-check-row' },
            el('input', {
              type: 'checkbox',
              className: 'm-checkbox',
              checked: isDone,
              disabled: isTomorrowLockedForStudent,
              'aria-label': 'Mark ' + topic.title + ' completed',
              onChange: (ev) => {
                if (isTomorrowLockedForStudent) {
                  ev.target.checked = false;
                  showToast('Tomorrow is locked until Today’s topics, Daily Test, and Parent Review are complete.');
                  return;
                }
                const checked = ev.target.checked;
                const nowStr = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
                topic.status = checked ? 'COMPLETED' : 'IN_PROGRESS';
                topic.completedAt = checked ? nowStr : null;
                state.auditLogs.unshift({
                  time: nowStr,
                  actor: state.role === 'admin' ? 'Administrator' : 'Student',
                  action: (checked ? 'Completed' : 'Reopened') + ' "' + topic.title + '" (' + topic.subject + ').',
                });
                const nextStats = getTodayStats();
                if (checked && nextStats.unlocked) {
                  showToast('All mandatory topics done — Daily Theory Test unlocked!');
                } else {
                  showToast(checked ? 'Completion timestamp recorded (' + nowStr + ').' : 'Status reverted and logged.');
                }
                renderMobile();
              },
            }),
            el('div', { style: { flex: '1', display: 'flex', flexDirection: 'column', gap: '4px' } },
              el('div', { className: 'm-meta' },
                el('span', { text: topic.subject }),
                el('span', { text: '·' }),
                el('span', { text: topic.chapter }),
                el('span', { text: '·' }),
                el('span', { className: 'm-mono', text: topic.expectedMinutes + ' min' }),
              ),
              el('h3', { className: 'm-h3', text: topic.title }),
              el('p', { className: 'm-text', text: topic.subtopics }),
              el('div', { className: 'm-meta' },
                el('span', { className: statusClass, text: statusLabel }),
                topic.completedAt ? el('span', { text: '· Completed ' + topic.completedAt }) : null,
                topic.mandatory ? el('span', { text: '· Mandatory' }) : null,
              ),
            ),
          ),
        );

        const approvedPacks = state.notesStudioPackages.filter(
          (p) => p.workflowStatus === 'APPROVED_PUBLISHED' && p.linkedScheduleTopicId === topic.id,
        );
        if (approvedPacks.length > 0 && state.role === 'student') {
          const firstPack = approvedPacks[0];
          card.append(
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm',
              disabled: isTomorrowLockedForStudent,
              text: 'Study Approved Notes (' + approvedPacks.length + ') & Flashcards (' + firstPack.flashcards.length + ')',
              onClick: () => {
                state.studentActiveStudyPkgId = firstPack.packageId;
                state.studentStudyTab = 'notes';
                state.studentFlashcardIndex = 0;
                state.studentFlashcardRevealed = false;
                renderMobile();
              },
            }),
          );
        }

        if (state.role === 'student' && topic.status === 'NOT_STARTED') {
          card.append(
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-secondary m-btn-sm',
              text: 'Mark In Progress (Does not unlock test)',
              onClick: () => {
                topic.status = 'IN_PROGRESS';
                showToast('Marked In Progress. Complete checkbox to unlock Daily Test.');
                renderMobile();
              },
            }),
          );
        }

        if (state.role === 'admin') {
          card.append(
            el('div', { className: 'm-row-wrap' },
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-secondary m-btn-sm',
                text: isDone ? 'Reopen Topic' : 'Reschedule to Tomorrow',
                onClick: () => {
                  if (isDone) {
                    topic.status = 'IN_PROGRESS';
                    topic.completedAt = null;
                    showToast('Admin reopened topic.');
                  } else {
                    topic.day = 'tomorrow';
                    showToast('Topic rescheduled to Tomorrow.');
                  }
                  renderMobile();
                },
              }),
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-danger m-btn-sm',
                text: 'Delete',
                onClick: () => {
                  state.topics = state.topics.filter((x) => x.id !== topic.id);
                  showToast('Topic deleted by Administrator.');
                  renderMobile();
                },
              }),
            ),
          );
        }

        body.append(card);
      }

      if (state.scheduleDay === 'today') {
        body.append(
          el('button', {
            type: 'button',
            className: 'm-btn',
            disabled: !stats.unlocked,
            text: stats.unlocked ? 'Daily Theory Test Unlocked — Start Now' : 'Complete ' + stats.remaining + ' more mandatory topic(s) to unlock Daily Test',
            onClick: () => setTab('dailytest'),
          }),
        );
      }
    }

    function renderDailyTest(body) {
      const stats = getTodayStats();
      const dt = state.dailyTest;

      if (!stats.unlocked && !dt.submitted) {
        body.append(
          el('div', { className: 'm-card' },
            el('p', { className: 'm-kicker', text: 'Locked Assessment' }),
            el('h2', { className: 'm-h2', text: 'Daily Theory Test Locked' }),
            el('p', {
              className: 'm-text',
              text: 'Complete all ' + stats.total + ' mandatory topics in today’s Daily Academic Schedule first (' + stats.completed + '/' + stats.total + ' completed). Opening a topic alone does not unlock the test.',
            }),
            el('div', { className: 'm-progress-track' },
              el('div', { className: 'm-progress-fill', style: { width: stats.pct + '%' } }),
            ),
            el('button', {
              type: 'button',
              className: 'm-btn',
              text: 'Go to Daily Schedule',
              onClick: () => setTab('schedule'),
            }),
          ),
        );
        return;
      }

      if (!dt.started && !dt.submitted) {
        body.append(
          el('div', { className: 'm-card' },
            el('p', { className: 'm-kicker', text: 'Daily Theory Assessment · Unlocked' }),
            el('h2', { className: 'm-h2', text: dt.title }),
            el('div', { className: 'm-meta' },
              el('span', { className: 'm-mono', text: dt.questions.length + ' Questions' }),
              el('span', { text: '·' }),
              el('span', { className: 'm-mono', text: dt.maxMarks + ' Marks' }),
              el('span', { text: '·' }),
              el('span', { className: 'm-mono', text: '25 Min' }),
            ),
            el('p', {
              className: 'm-text',
              text: 'Questions strictly cover today’s scheduled topics (Middle Ear Anatomy, Trachoma SAFE Strategy, and Study Designs). You may type answers or attach handwritten answer photos/PDFs. Editing locks after final submission.',
            }),
            el('button', {
              type: 'button',
              className: 'm-btn',
              text: 'Start Timed Daily Theory Test',
              onClick: () => {
                dt.started = true;
                startDailyTimer();
                showToast('Timer started. Answers auto-save as you type.');
                renderMobile();
              },
            }),
          ),
        );
        return;
      }

      if (dt.submitted) {
        const sub = state.submissions.find((s) => s.kind === 'DAILY_TEST');
        body.append(
          el('div', { className: 'm-card' },
            el('p', { className: 'm-kicker', text: 'Submission Locked · ' + dt.submittedAt }),
            el('h2', { className: 'm-h2', text: 'Daily Theory Test Submitted' }),
            el('p', {
              className: 'm-text',
              text: sub && sub.status === 'PUBLISHED'
                ? 'Administrator published your final result: ' + sub.finalMarks + ' / ' + sub.maxMarks + ' marks.'
                : 'AI rubric evaluation completed (' + (sub ? sub.aiMarks : 0) + ' / ' + dt.maxMarks + ' provisional). Awaiting Administrator approval before official publication.',
            }),
            el('button', {
              type: 'button',
              className: 'm-btn',
              text: state.role === 'admin' ? 'Review & Publish in Admin Console' : 'Switch to Admin to Review & Publish',
              onClick: () => {
                setRole('admin');
                if (sub) state.reviewingSubmissionId = sub.id;
                setTab('analytics');
              },
            }),
          ),
        );
        if (sub && sub.status === 'PUBLISHED') {
          renderRubricBreakdown(body, sub);
        }
        return;
      }

      // Active test attempt
      body.append(
        el('div', { className: 'm-card m-card-tight' },
          el('div', { className: 'm-row-between' },
            el('div', {},
              el('p', { className: 'm-kicker', text: 'In Progress · Auto-saved' }),
              el('h3', { className: 'm-h3', text: dt.title }),
            ),
            el('span', {
              id: 'daily-timer-val',
              className: 'm-stat-val',
              style: { fontSize: '18px', color: 'var(--m-accent)' },
              text: formatClock(dt.remainingSec),
            }),
          ),
        ),
      );

      dt.questions.forEach((q, idx) => {
        const fileInput = el('input', {
          type: 'file',
          accept: 'image/*,.pdf',
          style: { display: 'none' },
          onChange: (ev) => {
            const f = ev.target.files && ev.target.files[0];
            if (f) {
              q.attachmentName = f.name;
              showToast('Attached ' + f.name + ' to Q' + (idx + 1));
              renderMobile();
            }
          },
        });
        body.append(
          el('div', { className: 'm-card' },
            el('div', { className: 'm-meta' },
              el('span', { className: 'm-mono', text: 'Q' + (idx + 1) }),
              el('span', { text: '·' }),
              el('span', { text: q.subject }),
              el('span', { text: '·' }),
              el('span', { text: q.type }),
              el('span', { text: '·' }),
              el('span', { className: 'm-mono', text: q.marks + 'M' }),
            ),
            el('p', { style: { margin: 0, fontSize: '13.5px', fontWeight: '600' }, text: q.prompt }),
            el('textarea', {
              className: 'm-textarea',
              placeholder: 'Type structured MBBS theory answer here…',
              onInput: (ev) => { q.answer = ev.target.value; },
            }, q.answer),
            fileInput,
            el('div', { className: 'm-row-between' },
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-secondary m-btn-sm',
                text: q.attachmentName ? 'Replace Sheet' : 'Upload Photo / PDF',
                onClick: () => fileInput.click(),
              }),
              el('span', { className: 'm-kicker', text: q.attachmentName || 'Typed or handwritten supported' }),
            ),
          ),
        );
      });

      body.append(
        el('button', {
          type: 'button',
          className: 'm-btn',
          text: 'Submit Final Answers for AI Evaluation',
          onClick: () => {
            dt.submitted = true;
            dt.started = false;
            dt.submittedAt = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
            const evaluated = evaluateQuestions(dt.questions);
            const totalAi = evaluated.reduce((s, r) => s + r.aiMarks, 0);
            const newSub = {
              id: 'sub_daily_' + Date.now(),
              kind: 'DAILY_TEST',
              title: dt.title,
              subject: 'ENT · Ophth · PSM',
              studentName: 'MBBS Student',
              submittedAt: 'Today · ' + dt.submittedAt,
              maxMarks: dt.maxMarks,
              passingMarks: dt.maxMarks * 0.5,
              aiMarks: totalAi,
              finalMarks: totalAi,
              status: 'PENDING_ADMIN_REVIEW',
              adminReason: '',
              questionResults: evaluated,
            };
            state.submissions.unshift(newSub);
            state.auditLogs.unshift({
              time: dt.submittedAt,
              actor: 'Student',
              action: 'Submitted Daily Theory Test (AI provisional ' + totalAi + '/' + dt.maxMarks + ').',
            });
            showToast('Submitted & evaluated! Ready for Admin Review.');
            renderMobile();
          },
        }),
      );
    }

    function renderFormalExams(body) {
      if (state.activeFormalExamId) {
        const exam = state.formalExams.find((e) => e.id === state.activeFormalExamId);
        if (exam) {
          body.append(
            el('div', { className: 'm-card m-card-tight' },
              el('div', { className: 'm-row-between' },
                el('div', {},
                  el('p', { className: 'm-kicker', text: 'Formal Examination · In Progress' }),
                  el('h3', { className: 'm-h3', text: exam.title }),
                ),
                el('button', {
                  type: 'button',
                  className: 'm-btn m-btn-secondary m-btn-sm',
                  text: 'Back',
                  onClick: () => { state.activeFormalExamId = null; renderMobile(); },
                }),
              ),
              el('div', { className: 'm-meta' },
                el('span', { className: 'm-mono', text: exam.maxMarks + ' Max' }),
                el('span', { text: '·' }),
                el('span', { className: 'm-mono', text: exam.passingMarks + ' Pass' }),
                el('span', { text: '·' }),
                el('span', { className: 'm-mono', text: exam.durationMin + ' Min' }),
              ),
            ),
          );

          exam.questions.forEach((q, idx) => {
            const fileInput = el('input', {
              type: 'file',
              accept: 'image/*,.pdf',
              style: { display: 'none' },
              onChange: (ev) => {
                const f = ev.target.files && ev.target.files[0];
                if (f) { q.attachmentName = f.name; renderMobile(); }
              },
            });
            body.append(
              el('div', { className: 'm-card' },
                el('div', { className: 'm-meta' },
                  el('span', { className: 'm-mono', text: 'Q' + (idx + 1) }),
                  el('span', { text: '·' }),
                  el('span', { text: q.type }),
                  el('span', { text: '·' }),
                  el('span', { className: 'm-mono', text: q.marks + ' Marks' }),
                ),
                el('p', { style: { margin: 0, fontSize: '13.5px', fontWeight: '600' }, text: q.prompt }),
                el('textarea', {
                  className: 'm-textarea',
                  placeholder: 'Write formal university-style answer…',
                  onInput: (ev) => { q.answer = ev.target.value; },
                }, q.answer),
                fileInput,
                el('div', { className: 'm-row-between' },
                  el('button', {
                    type: 'button',
                    className: 'm-btn m-btn-secondary m-btn-sm',
                    text: q.attachmentName ? 'Replace Sheet' : 'Upload Handwritten PDF/Photo',
                    onClick: () => fileInput.click(),
                  }),
                  el('span', { className: 'm-kicker', text: q.attachmentName || 'Optional upload' }),
                ),
              ),
            );
          });

          body.append(
            el('button', {
              type: 'button',
              className: 'm-btn',
              text: 'Submit Formal Examination',
              onClick: () => {
                exam.status = 'SUBMITTED';
                const nowStr = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
                const evaluated = evaluateQuestions(exam.questions);
                const totalAi = evaluated.reduce((s, r) => s + r.aiMarks, 0);
                state.submissions.unshift({
                  id: 'sub_fe_' + Date.now(),
                  kind: 'FORMAL_EXAM',
                  title: exam.title,
                  subject: exam.subject,
                  studentName: 'MBBS Student',
                  submittedAt: 'Today · ' + nowStr,
                  maxMarks: exam.maxMarks,
                  passingMarks: exam.passingMarks,
                  aiMarks: totalAi,
                  finalMarks: totalAi,
                  status: 'PENDING_ADMIN_REVIEW',
                  adminReason: '',
                  questionResults: evaluated,
                });
                state.activeFormalExamId = null;
                showToast('Formal Exam submitted! Awaiting Admin publication.');
                renderMobile();
              },
            }),
          );
          return;
        }
      }

      body.append(
        el('div', { className: 'm-card m-card-tight' },
          el('p', { className: 'm-kicker', text: 'Separate Institutional Module' }),
          el('h2', { className: 'm-h2', text: 'Formal Examination Centre' }),
          el('p', { className: 'm-text', text: 'Official college and university-pattern theory examinations managed independently from Daily Theory Tests.' }),
        ),
      );

      if (state.role === 'admin') {
        const subjIn = el('select', { className: 'm-select' },
          ...['Ophthalmology', 'ENT', 'Community Medicine (PSM)', 'Forensic Medicine (FMT)'].map((s) => el('option', { value: s, text: s })),
        );
        const titleIn = el('input', { className: 'm-input', placeholder: 'Examination title' });
        const maxIn = el('input', { className: 'm-input', type: 'number', value: '50' });
        const passIn = el('input', { className: 'm-input', type: 'number', value: '25' });

        body.append(
          el('div', { className: 'm-card' },
            el('h3', { className: 'm-h3', text: 'Admin · Create Formal Examination' }),
            el('div', {}, el('label', { className: 'm-label', text: 'Subject' }), subjIn),
            el('div', {}, el('label', { className: 'm-label', text: 'Exam Title' }), titleIn),
            el('div', { className: 'm-metrics-2' },
              el('div', {}, el('label', { className: 'm-label', text: 'Max Marks' }), maxIn),
              el('div', {}, el('label', { className: 'm-label', text: 'Passing Marks' }), passIn),
            ),
            el('div', { className: 'm-row-wrap' },
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm',
                text: 'Publish Now',
                onClick: () => createFormalExam(subjIn.value, titleIn.value, Number(maxIn.value) || 50, Number(passIn.value) || 25, 'AVAILABLE'),
              }),
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-secondary m-btn-sm',
                text: 'Save as Draft',
                onClick: () => createFormalExam(subjIn.value, titleIn.value, Number(maxIn.value) || 50, Number(passIn.value) || 25, 'DRAFT'),
              }),
            ),
          ),
        );
      }

      for (const exam of state.formalExams) {
        if (state.role === 'student' && exam.status === 'DRAFT') continue;
        const stClass =
          exam.status === 'AVAILABLE' ? 'm-state-ok' : exam.status === 'CANCELLED' ? 'm-state-danger' : 'm-state-warn';

        const card = el('div', { className: 'm-card' },
          el('div', { className: 'm-meta' },
            el('span', { text: exam.subject }),
            el('span', { text: '·' }),
            el('span', { className: stClass, text: exam.status }),
          ),
          el('h3', { className: 'm-h3', text: exam.title }),
          el('div', { className: 'm-meta' },
            el('span', { text: exam.date }),
            el('span', { text: '·' }),
            el('span', { className: 'm-mono', text: exam.maxMarks + 'M (Pass ' + exam.passingMarks + ')' }),
            el('span', { text: '·' }),
            el('span', { className: 'm-mono', text: exam.durationMin + ' min' }),
          ),
          el('p', { className: 'm-text', text: exam.instructions }),
        );

        if (state.role === 'student' && exam.status === 'AVAILABLE') {
          card.append(
            el('button', {
              type: 'button',
              className: 'm-btn',
              text: 'Enter Examination Hall',
              onClick: () => { state.activeFormalExamId = exam.id; renderMobile(); },
            }),
          );
        }

        if (state.role === 'admin') {
          card.append(
            el('div', { className: 'm-row-wrap' },
              exam.status !== 'AVAILABLE'
                ? el('button', {
                    type: 'button',
                    className: 'm-btn m-btn-sm',
                    text: 'Publish / Open',
                    onClick: () => { exam.status = 'AVAILABLE'; showToast('Examination published.'); renderMobile(); },
                  })
                : null,
              exam.status !== 'CANCELLED'
                ? el('button', {
                    type: 'button',
                    className: 'm-btn m-btn-danger m-btn-sm',
                    text: 'Cancel Exam',
                    onClick: () => {
                      exam.status = 'CANCELLED';
                      state.auditLogs.unshift({
                        time: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
                        actor: 'Administrator',
                        action: 'Cancelled formal exam "' + exam.title + '" (recorded reason: Rescheduled).',
                      });
                      showToast('Examination cancelled & logged.');
                      renderMobile();
                    },
                  })
                : null,
            ),
          );
        }

        body.append(card);
      }
    }

    function createFormalExam(subject, rawTitle, maxMarks, passingMarks, status) {
      const title = (rawTitle || '').trim();
      if (!title) { showToast('Enter an examination title.'); return; }
      state.formalExams.unshift({
        id: 'fe_' + Date.now(),
        subject,
        title,
        date: TODAY_LABEL,
        window: '09:00 AM – 06:00 PM',
        durationMin: 60,
        maxMarks,
        passingMarks,
        status,
        instructions: 'Administrator-authored formal MBBS theory examination.',
        questions: [
          {
            id: 'fq_' + Date.now(),
            type: 'Long Answer',
            marks: maxMarks,
            prompt: 'Discuss etiology, clinical features, investigations, and university-standard management for the assigned ' + subject + ' case.',
            rubricKeywords: ['etiology', 'clinical', 'investigation', 'management', 'complication'],
            modelAnswer: 'Structured MBBS response covering definition, etiology, clinical presentation, diagnostic workup, treatment protocol, and complications.',
            answer: '',
            attachmentName: '',
          },
        ],
      });
      showToast(status === 'DRAFT' ? 'Saved formal exam as draft.' : 'Formal exam published to students.');
      renderMobile();
    }

    function renderRubricBreakdown(body, sub) {
      for (const qr of sub.questionResults || []) {
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('div', { className: 'm-row-between' },
              el('span', { className: 'm-kicker', text: 'Question Rubric Evaluation' }),
              el('span', { className: 'm-mono m-state-ok', text: qr.finalMarks + ' / ' + qr.maxMarks + ' M' }),
            ),
            el('p', { style: { margin: 0, fontSize: '13.5px', fontWeight: '600' }, text: qr.prompt }),
            el('p', { className: 'm-text', text: 'Correct: ' + (qr.correctPoints || []).join('; ') }),
            el('p', { className: 'm-text', text: 'Missing: ' + (qr.missingPoints || []).join('; ') }),
            el('p', { className: 'm-text', text: 'Model Answer: ' + qr.modelAnswer }),
          ),
        );
      }
    }

    function renderAnalyticsOrAdmin(body) {
      if (state.role === 'admin') {
        if (state.reviewingSubmissionId) {
          const sub = state.submissions.find((s) => s.id === state.reviewingSubmissionId);
          if (sub) {
            if (!Array.isArray(sub.versions)) sub.versions = [];
            const reasonIn = el('input', {
              className: 'm-input',
              value: sub.adminReason || '',
              placeholder: 'Mandatory reason for override, rejection, or withdrawal',
            });

            body.append(
              el('div', { className: 'm-card m-card-tight' },
                el('div', { className: 'm-row-between' },
                  el('div', {},
                    el('p', { className: 'm-kicker', text: 'Admin Evaluation Review · v' + (sub.evaluationVersion || 1) }),
                    el('h3', { className: 'm-h3', text: sub.title }),
                  ),
                  el('button', {
                    type: 'button',
                    className: 'm-btn m-btn-secondary m-btn-sm',
                    text: 'Back',
                    onClick: () => { state.reviewingSubmissionId = null; renderMobile(); },
                  }),
                ),
                el('div', { className: 'm-meta' },
                  el('span', { className: 'm-mono', text: 'AI Provisional: ' + sub.aiMarks + '/' + sub.maxMarks }),
                  el('span', { text: '·' }),
                  el('span', { className: 'm-mono m-state-ok', text: 'Final: ' + sub.finalMarks + '/' + sub.maxMarks }),
                  el('span', { text: '·' }),
                  el('span', { text: sub.status.replace(/_/g, ' ') }),
                ),
                el('p', { className: 'm-text', text: 'Original Submission Locked (SHA-256: ' + (sub.checksum || 'verified') + ') · Never overwritten during evaluation.' }),
              ),
            );

            // Original Uploaded Answer Sheets inspection for Admin
            if (Array.isArray(sub.sheets) && sub.sheets.length > 0) {
              const sheetCard = el('div', { className: 'm-card m-card-tight' },
                el('h3', { className: 'm-h3', text: 'Original Answer Sheets (' + sub.sheets.length + ' · Page Order Preserved)' }),
              );
              for (const sh of sub.sheets) {
                sheetCard.append(
                  el('div', { style: { paddingTop: '6px', borderTop: '1px solid var(--m-border)' } },
                    el('strong', { style: { fontSize: '12px' }, text: 'Page ' + sh.pageOrder + ': ' + sh.fileName + ' (' + sh.mimeType + ')' }),
                    sh.ocrSnippet ? el('p', { className: 'm-text', text: 'OCR Extract: ' + sh.ocrSnippet }) : null,
                  ),
                );
              }
              body.append(sheetCard);
            }

            sub.questionResults.forEach((qr, idx) => {
              const markIn = el('input', {
                className: 'm-input m-mono',
                type: 'number',
                step: '0.5',
                min: '0',
                max: String(qr.maxMarks),
                value: String(qr.finalMarks),
                onInput: (ev) => {
                  const val = Math.max(0, Math.min(qr.maxMarks, Number(ev.target.value) || 0));
                  qr.finalMarks = val;
                  sub.finalMarks = Math.round(sub.questionResults.reduce((a, b) => a + b.finalMarks, 0) * 2) / 2;
                },
              });

              body.append(
                el('div', { className: 'm-card m-card-tight' },
                  el('span', { className: 'm-kicker', text: 'Q' + (idx + 1) + ' · AI Provisional ' + qr.aiMarks + ' / ' + qr.maxMarks }),
                  el('p', { style: { margin: 0, fontSize: '13px', fontWeight: '600' }, text: qr.prompt }),
                  qr.studentAnswer ? el('p', { className: 'm-text', text: 'Original Student Answer: ' + qr.studentAnswer }) : null,
                  qr.correctPoints && qr.correctPoints.length ? el('p', { className: 'm-state-ok', style: { fontSize: '11.5px', margin: '2px 0' }, text: 'Correct: ' + qr.correctPoints.join('; ') }) : null,
                  qr.equivalentWording && qr.equivalentWording.length ? el('p', { className: 'm-state-ok', style: { fontSize: '11.5px', margin: '2px 0' }, text: 'Equivalent Wording: ' + qr.equivalentWording.join('; ') }) : null,
                  qr.missingPoints && qr.missingPoints.length ? el('p', { className: 'm-state-danger', style: { fontSize: '11.5px', margin: '2px 0' }, text: 'Missing: ' + qr.missingPoints.join('; ') }) : null,
                  qr.incorrectStatements && qr.incorrectStatements.length ? el('p', { className: 'm-state-danger', style: { fontSize: '11.5px', margin: '2px 0' }, text: 'Factual Errors: ' + qr.incorrectStatements.join('; ') }) : null,
                  qr.detailedExplanation ? el('p', { className: 'm-text', text: 'AI Explanation: ' + qr.detailedExplanation }) : null,
                  el('div', {}, el('label', { className: 'm-label', text: 'Admin Final Marks (Max ' + qr.maxMarks + ')' }), markIn),
                ),
              );
            });

            body.append(
              el('div', { className: 'm-card' },
                el('label', { className: 'm-label', text: 'Mandatory Audit Reason (for Mark Override, Rejection, or Withdrawal)' }),
                reasonIn,
                el('div', { style: { display: 'flex', gap: '6px', flexWrap: 'wrap' } },
                  el('button', {
                    type: 'button',
                    className: 'm-btn',
                    style: { flex: '1' },
                    text: 'Approve & Publish',
                    onClick: () => {
                      const computed = Math.round(sub.questionResults.reduce((a, b) => a + b.finalMarks, 0) * 2) / 2;
                      const modified = Math.abs(computed - sub.aiMarks) > 0.01;
                      const reason = reasonIn.value.trim();
                      if ((modified || sub.status === 'PUBLISHED') && reason.length < 5) {
                        showToast('Mandatory audit reason (min 5 chars) required for mark overrides or revisions.');
                        return;
                      }
                      sub.adminReason = reason || 'Verified against MBBS marking rubric.';
                      sub.finalMarks = computed;
                      sub.status = 'PUBLISHED';
                      sub.publishedAt = nowTimeStr();
                      sub.evaluationVersion = (sub.evaluationVersion || 1) + 1;
                      sub.versions.unshift({
                        version: sub.evaluationVersion,
                        action: modified ? 'Modified & Published' : 'Approved & Published',
                        actor: 'Administrator',
                        role: 'ADMIN',
                        aiMarks: sub.aiMarks,
                        finalMarks: sub.finalMarks,
                        reason: sub.adminReason,
                        time: nowTimeStr(),
                      });
                      // Auto-populate Mistake Notebook entries for any missed questions
                      sub.questionResults.forEach((qr, i) => {
                        if (qr.finalMarks < qr.maxMarks || (qr.missingPoints && qr.missingPoints.length)) {
                          const mid = 'mst_' + sub.id + '_' + (qr.id || ('q' + i));
                          if (!state.mistakeNotebook.some((m) => m.id === mid)) {
                            state.mistakeNotebook.unshift({
                              id: mid,
                              submissionId: sub.id,
                              assessmentTitle: sub.title,
                              subject: sub.subject,
                              topic: qr.topic || sub.subject,
                              prompt: qr.prompt,
                              awardedMarks: qr.finalMarks,
                              maxMarks: qr.maxMarks,
                              missingPoints: qr.missingPoints || [],
                              incorrectStatements: qr.incorrectStatements || [],
                              modelAnswer: qr.modelAnswer || '',
                              masteryStatus: 'NEEDS_REVISION',
                              revisionCount: 0,
                              retryAttempts: [],
                              personalNotes: '',
                            });
                          }
                        }
                      });
                      state.auditLogs.unshift({
                        time: nowTimeStr(),
                        actor: 'Administrator',
                        action: 'Published v' + sub.evaluationVersion + ' "' + sub.title + '" (' + sub.finalMarks + '/' + sub.maxMarks + '). Reason: ' + sub.adminReason,
                      });
                      showToast('Official result published to Student & Linked Parents!');
                      state.reviewingSubmissionId = null;
                      renderMobile();
                    },
                  }),
                  el('button', {
                    type: 'button',
                    className: 'm-btn m-btn-secondary',
                    text: 'Reject AI Eval',
                    onClick: () => {
                      const reason = reasonIn.value.trim();
                      if (reason.length < 5) {
                        showToast('Enter a mandatory rejection reason (min 5 chars) first.');
                        return;
                      }
                      sub.status = 'REJECTED_FOR_REVALUATION';
                      sub.adminReason = reason;
                      sub.evaluationVersion = (sub.evaluationVersion || 1) + 1;
                      sub.versions.unshift({
                        version: sub.evaluationVersion,
                        action: 'Admin Rejected AI Evaluation',
                        actor: 'Administrator',
                        role: 'ADMIN',
                        aiMarks: sub.aiMarks,
                        finalMarks: null,
                        reason,
                        time: nowTimeStr(),
                      });
                      state.auditLogs.unshift({
                        time: nowTimeStr(),
                        actor: 'Administrator',
                        action: 'Rejected AI evaluation for "' + sub.title + '". Reason: ' + reason,
                      });
                      showToast('AI evaluation rejected & logged. Original answer sheets preserved.');
                      renderMobile();
                    },
                  }),
                ),
                sub.status === 'PUBLISHED'
                  ? el('button', {
                      type: 'button',
                      className: 'm-btn m-btn-secondary m-btn-sm',
                      style: { marginTop: '6px' },
                      text: 'Withdraw Publication (Hide from Student & Parent)',
                      onClick: () => {
                        const reason = reasonIn.value.trim();
                        if (reason.length < 5) {
                          showToast('Enter a mandatory withdrawal reason (min 5 chars).');
                          return;
                        }
                        sub.status = 'EVALUATED_APPROVED';
                        sub.evaluationVersion = (sub.evaluationVersion || 1) + 1;
                        sub.versions.unshift({
                          version: sub.evaluationVersion,
                          action: 'Publication Withdrawn',
                          actor: 'Administrator',
                          role: 'ADMIN',
                          aiMarks: sub.aiMarks,
                          finalMarks: sub.finalMarks,
                          reason,
                          time: nowTimeStr(),
                        });
                        state.auditLogs.unshift({
                          time: nowTimeStr(),
                          actor: 'Administrator',
                          action: 'Withdrew publication for "' + sub.title + '". Reason: ' + reason,
                        });
                        showToast('Publication withdrawn and recorded in immutable version history.');
                        renderMobile();
                      },
                    })
                  : null,
              ),
            );

            // Evaluation Version History Card
            const verCard = el('div', { className: 'm-card m-card-tight' },
              el('h3', { className: 'm-h3', text: 'Evaluation Version History (' + sub.versions.length + ')' }),
            );
            for (const ver of sub.versions) {
              verCard.append(
                el('div', { style: { paddingTop: '6px', borderTop: '1px solid var(--m-border)' } },
                  el('div', { className: 'm-row-between' },
                    el('strong', { style: { fontSize: '12px' }, text: 'v' + ver.version + ' · ' + ver.action }),
                    el('span', { className: 'm-mono', style: { fontSize: '11px' }, text: ver.time }),
                  ),
                  el('p', { className: 'm-text', text: ver.actor + ' (' + ver.role + ') · Final: ' + (ver.finalMarks !== null ? ver.finalMarks + '/' + sub.maxMarks : 'Unpublished') }),
                  ver.reason ? el('p', { className: 'm-text', text: 'Reason: ' + ver.reason }) : null,
                ),
              );
            }
            body.append(verCard);
            return;
          }
        }

        const pendingReqCount = state.parentLinkRequests.filter((r) => r.status === 'PENDING').length;
        const gateForBadge = getTomorrowUnlockGate();
        const lowUnrev = state.parentDailyReviews.filter((r) => r.isLowRating && !r.adminReviewed).length;
        const satAlerts = lowUnrev + (gateForBadge.readyForParentReview ? 1 : 0);
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('p', { className: 'm-kicker', text: 'Administrator Console' }),
            el('h2', {
              className: 'm-h2',
              text: state.adminSection === 'parents'
                ? 'Parent–Student Linking Governance'
                : state.adminSection === 'satisfaction'
                  ? 'Parent Satisfaction & Schedule Control'
                  : state.adminSection === 'notes_studio'
                    ? 'MED SIGN AI Notes Studio'
                    : 'Evaluation Review Queue',
            }),
            el('div', { style: { display: 'flex', flexWrap: 'wrap', gap: '6px', marginTop: '6px' } },
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm ' + (state.adminSection === 'evaluations' ? '' : 'm-btn-secondary'),
                style: { flex: '1' },
                text: 'Evals',
                onClick: () => { state.adminSection = 'evaluations'; renderMobile(); },
              }),
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm ' + (state.adminSection === 'notes_studio' ? '' : 'm-btn-secondary'),
                style: { flex: '1' },
                text: 'AI Notes (' + state.notesStudioPackages.length + ')',
                onClick: () => { state.adminSection = 'notes_studio'; renderMobile(); },
              }),
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm ' + (state.adminSection === 'parents' ? '' : 'm-btn-secondary'),
                style: { flex: '1' },
                text: 'Linking' + (pendingReqCount ? ' (' + pendingReqCount + ')' : ''),
                onClick: () => { state.adminSection = 'parents'; renderMobile(); },
              }),
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm ' + (state.adminSection === 'satisfaction' ? '' : 'm-btn-secondary'),
                style: { flex: '1' },
                text: 'Satisfaction' + (satAlerts ? ' (' + satAlerts + ')' : ''),
                onClick: () => { state.adminSection = 'satisfaction'; renderMobile(); },
              }),
            ),
          ),
        );

        if (state.adminSection === 'notes_studio') {
          renderAdminNotesStudio(body);
          return;
        }
        if (state.adminSection === 'parents') {
          renderAdminParentGovernance(body);
          return;
        }
        if (state.adminSection === 'satisfaction') {
          renderAdminSatisfactionDashboard(body);
          return;
        }

        for (const sub of state.submissions) {
          const isPub = sub.status === 'PUBLISHED';
          body.append(
            el('div', { className: 'm-card m-card-tight' },
              el('div', { className: 'm-meta' },
                el('span', { text: sub.kind === 'DAILY_TEST' ? 'Daily Theory Test' : 'Formal Examination' }),
                el('span', { text: '·' }),
                el('span', { className: isPub ? 'm-state-ok' : 'm-state-warn', text: isPub ? 'Published' : 'Pending Review' }),
              ),
              el('h3', { className: 'm-h3', text: sub.title }),
              el('div', { className: 'm-meta' },
                el('span', { className: 'm-mono', text: 'AI ' + sub.aiMarks + '/' + sub.maxMarks }),
                el('span', { text: '·' }),
                el('span', { className: 'm-mono', text: 'Final ' + sub.finalMarks + '/' + sub.maxMarks }),
                el('span', { text: '·' }),
                el('span', { text: sub.submittedAt }),
              ),
              el('button', {
                type: 'button',
                className: 'm-btn ' + (isPub ? 'm-btn-secondary' : ''),
                text: isPub ? 'Inspect Published Result' : 'Review & Publish Result',
                onClick: () => { state.reviewingSubmissionId = sub.id; renderMobile(); },
              }),
            ),
          );
        }

        const logCard = el('div', { className: 'm-card m-card-tight' },
          el('h3', { className: 'm-h3', text: 'Academic Audit Trail' }),
        );
        for (const entry of state.auditLogs.slice(0, 8)) {
          logCard.append(
            el('div', { style: { paddingTop: '8px', borderTop: '1px solid var(--m-border)' } },
              el('div', { className: 'm-meta' },
                el('span', { className: 'm-mono', text: entry.time }),
                el('span', { text: '·' }),
                el('span', { text: entry.actor }),
              ),
              el('p', { style: { margin: '2px 0 0', fontSize: '12.5px' }, text: entry.action }),
            ),
          );
        }
        body.append(logCard);
        return;
      }

      // Student Analytics
      const stats = getTodayStats();
      const published = state.submissions.filter((s) => s.status === 'PUBLISHED');
      const dailyPub = published.filter((s) => s.kind === 'DAILY_TEST');
      const formalPub = published.filter((s) => s.kind === 'FORMAL_EXAM');
      const avg = (arr) => arr.length ? Math.round(arr.reduce((a, s) => a + (s.finalMarks / s.maxMarks) * 100, 0) / arr.length) + '%' : '—';

      body.append(
        el('div', { className: 'm-card m-card-tight' },
          el('p', { className: 'm-kicker', text: 'MBBS Performance History' }),
          el('h2', { className: 'm-h2', text: 'Academic Analytics' }),
        ),
        el('div', { className: 'm-metrics-2' },
          el('div', { className: 'm-stat' },
            el('span', { className: 'm-stat-val', text: avg(dailyPub) }),
            el('span', { className: 'm-stat-lbl', text: 'Daily Tests Avg' }),
          ),
          el('div', { className: 'm-stat' },
            el('span', { className: 'm-stat-val', text: avg(formalPub) }),
            el('span', { className: 'm-stat-lbl', text: 'Formal Exams Avg' }),
          ),
        ),
        el('div', { className: 'm-card m-card-tight' },
          el('h3', { className: 'm-h3', text: 'Subject Readiness' }),
          ...[
            ['ENT', 84],
            ['Ophthalmology', stats.pct],
            ['Community Medicine (PSM)', 68],
            ['Forensic Medicine (FMT)', 54],
          ].map(([subj, pct]) =>
            el('div', { style: { display: 'flex', flexDirection: 'column', gap: '4px' } },
              el('div', { className: 'm-row-between' },
                el('span', { style: { fontSize: '13px', fontWeight: '600' }, text: subj }),
                el('span', { className: 'm-mono', style: { fontSize: '12.5px' }, text: pct + '%' }),
              ),
              el('div', { className: 'm-progress-track' },
                el('div', { className: 'm-progress-fill', style: { width: pct + '%' } }),
              ),
            ),
          ),
        ),
      );

      for (const sub of published) {
        const passed = sub.finalMarks >= sub.passingMarks;
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('div', { className: 'm-meta' },
              el('span', { text: sub.kind === 'DAILY_TEST' ? 'Daily Test' : 'Formal Exam' }),
              el('span', { text: '·' }),
              el('span', { className: passed ? 'm-state-ok' : 'm-state-danger', text: passed ? 'PASS' : 'NEEDS REVISION' }),
            ),
            el('h3', { className: 'm-h3', text: sub.title }),
            el('div', { className: 'm-meta' },
              el('span', { className: 'm-mono', text: sub.finalMarks + ' / ' + sub.maxMarks + ' Marks' }),
              el('span', { text: '·' }),
              el('span', { text: sub.submittedAt }),
            ),
            sub.adminReason ? el('p', { className: 'm-text', text: 'Examiner Note: ' + sub.adminReason }) : null,
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm',
              style: { marginTop: '4px' },
              text: 'Open Answer Paper, Mistake Analysis & Retry',
              onClick: () => {
                state.postTestReviewSubId = sub.id;
                state.postTestReviewTab = 'paper';
                renderMobile();
              },
            }),
          ),
        );
      }

      // Full 5-Section Student Post-Test Review & Mistake Notebook Module
      renderPostTestReviewPanel(body, false);
    }

    function renderPostTestReviewPanel(body, isParentReadOnly) {
      const published = state.submissions.filter((s) => s.status === 'PUBLISHED');
      const hiddenUnpub = state.submissions.filter((s) => s.status !== 'PUBLISHED').length;

      body.append(
        el('div', { className: 'm-card m-card-tight', style: { borderColor: 'var(--m-accent)' } },
          el('p', { className: 'm-kicker', text: isParentReadOnly ? 'GUARDIAN READ-ONLY · PUBLISHED ONLY' : 'POST-TEST REVIEW & MISTAKE NOTEBOOK' }),
          el('h3', { className: 'm-h3', text: isParentReadOnly ? 'Published Answer Papers & Mistake Analysis' : 'Answer Paper, Mistake Notebook & Trends' }),
          isParentReadOnly
            ? el('p', { className: 'm-text', text: 'Provisional AI marks & unpublished evaluations (' + hiddenUnpub + ') are strictly hidden. Read-only access enforced.' })
            : el('p', { className: 'm-text', text: 'Inspect original locked answer sheets, question-wise AI mistake analysis, retry missed questions safely, and track revision mastery.' }),
          el('div', { style: { display: 'flex', gap: '5px', overflowX: 'auto', marginTop: '6px' } },
            ...[
              ['results', 'Results'],
              ['paper', 'Answer Paper'],
              ['questions', 'Q-Review'],
              ['mistakes', 'Mistakes (' + state.mistakeNotebook.filter((m) => m.masteryStatus !== 'MASTERED').length + ')'],
              ['trends', 'Performance'],
            ].map(([tid, tlabel]) =>
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm ' + (state.postTestReviewTab === tid ? '' : 'm-btn-secondary'),
                style: { whiteSpace: 'nowrap' },
                text: tlabel,
                onClick: () => { state.postTestReviewTab = tid; renderMobile(); },
              }),
            ),
          ),
        ),
      );

      if (published.length === 0) {
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('p', { className: 'm-text', text: 'No administrator-published results available yet. Unpublished or provisional evaluations remain hidden until official publication.' }),
          ),
        );
        return;
      }

      const activeSub = published.find((s) => s.id === state.postTestReviewSubId) || published[0];
      state.postTestReviewSubId = activeSub.id;

      if (state.postTestReviewTab === 'results') {
        const pct = Math.round((activeSub.finalMarks / Math.max(1, activeSub.maxMarks)) * 100);
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('div', { className: 'm-row-between' },
              el('strong', { style: { fontSize: '13px' }, text: activeSub.title }),
              el('span', { className: 'm-mono m-state-ok', text: activeSub.finalMarks + '/' + activeSub.maxMarks + ' (' + pct + '%)' }),
            ),
            el('p', { className: 'm-text', text: 'Admin-Approved Official Marks · Published ' + (activeSub.publishedAt || activeSub.submittedAt) + ' · v' + (activeSub.evaluationVersion || 1) }),
            el('p', { className: 'm-text', text: 'Original Submission Integrity Lock: SHA-256 ' + (activeSub.checksum || 'a4f91e30c82b') }),
            activeSub.adminReason ? el('p', { className: 'm-text', text: 'Examiner Remarks: ' + activeSub.adminReason }) : null,
          ),
        );
      } else if (state.postTestReviewTab === 'paper') {
        const sheets = Array.isArray(activeSub.sheets) ? activeSub.sheets : [];
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('div', { style: { display: 'flex', gap: '6px', marginBottom: '6px' } },
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm ' + (state.answerPaperViewMode === 'original' ? '' : 'm-btn-secondary'),
                style: { flex: '1' },
                text: 'Original Answer Paper',
                onClick: () => { state.answerPaperViewMode = 'original'; renderMobile(); },
              }),
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm ' + (state.answerPaperViewMode === 'evaluated' ? '' : 'm-btn-secondary'),
                style: { flex: '1' },
                text: 'Evaluated Paper Overlay',
                onClick: () => { state.answerPaperViewMode = 'evaluated'; renderMobile(); },
              }),
            ),
            el('p', { className: 'm-text', text: 'Locked Original Sheets (' + sheets.length + ' files, page order preserved · SHA-256 verified):' }),
            ...sheets.map((sh) =>
              el('div', { style: { padding: '8px', marginTop: '6px', borderRadius: '8px', border: '1px solid var(--m-border)', background: 'var(--m-bg)' } },
                el('strong', { style: { fontSize: '12px' }, text: 'Page ' + sh.pageOrder + ' · ' + sh.fileName }),
                el('p', { className: 'm-text', text: 'Type: ' + sh.mimeType + ' · Hash: ' + sh.sha256 }),
                state.answerPaperViewMode === 'evaluated' && sh.ocrSnippet
                  ? el('p', { className: 'm-text', style: { fontFamily: 'monospace', marginTop: '4px' }, text: '[Evaluated OCR] ' + sh.ocrSnippet })
                  : el('p', { className: 'm-text', style: { marginTop: '4px' }, text: 'Original untouched handwritten/PDF page preserved permanently.' }),
              ),
            ),
            ...activeSub.questionResults.map((qr, i) =>
              el('div', { style: { paddingTop: '8px', marginTop: '6px', borderTop: '1px solid var(--m-border)' } },
                el('div', { className: 'm-row-between' },
                  el('strong', { style: { fontSize: '12px' }, text: 'Q' + (i + 1) + ' Original Answer' }),
                  state.answerPaperViewMode === 'evaluated'
                    ? el('span', { className: 'm-mono m-state-ok', text: qr.finalMarks + '/' + qr.maxMarks })
                    : null,
                ),
                el('p', { className: 'm-text', text: qr.studentAnswer || '(Submitted via attached handwritten sheet)' }),
              ),
            ),
          ),
        );
      } else if (state.postTestReviewTab === 'questions') {
        activeSub.questionResults.forEach((qr, idx) => {
          body.append(
            el('div', { className: 'm-card m-card-tight' },
              el('div', { className: 'm-row-between' },
                el('span', { className: 'm-kicker', text: 'Question ' + (idx + 1) + ' · ' + (qr.topic || activeSub.subject) }),
                el('span', { className: 'm-mono m-state-ok', text: qr.finalMarks + ' / ' + qr.maxMarks }),
              ),
              el('p', { style: { margin: '2px 0', fontSize: '12.5px', fontWeight: '600' }, text: qr.prompt }),
              qr.studentAnswer ? el('p', { className: 'm-text', text: 'Submitted Answer: ' + qr.studentAnswer }) : null,
              qr.correctPoints && qr.correctPoints.length ? el('p', { className: 'm-state-ok', style: { fontSize: '11.5px', margin: '2px 0' }, text: '✓ Correct: ' + qr.correctPoints.join('; ') }) : null,
              qr.equivalentWording && qr.equivalentWording.length ? el('p', { className: 'm-state-ok', style: { fontSize: '11.5px', margin: '2px 0' }, text: '✓ Equivalent Wording Credited: ' + qr.equivalentWording.join('; ') }) : null,
              qr.missingPoints && qr.missingPoints.length ? el('p', { className: 'm-state-danger', style: { fontSize: '11.5px', margin: '2px 0' }, text: '✕ Missing Points: ' + qr.missingPoints.join('; ') }) : null,
              qr.incorrectStatements && qr.incorrectStatements.length ? el('p', { className: 'm-state-danger', style: { fontSize: '11.5px', margin: '2px 0' }, text: '✕ Incorrect Statements: ' + qr.incorrectStatements.join('; ') }) : null,
              qr.detailedExplanation ? el('p', { className: 'm-text', text: 'AI Mistake Explanation: ' + qr.detailedExplanation }) : null,
              qr.modelAnswer ? el('p', { className: 'm-text', text: 'Model Answer: ' + qr.modelAnswer }) : null,
              qr.improvementSuggestions && qr.improvementSuggestions.length ? el('p', { className: 'm-text', text: 'Improvements: ' + qr.improvementSuggestions.join(' · ') }) : null,
            ),
          );
        });
      } else if (state.postTestReviewTab === 'mistakes') {
        for (const m of state.mistakeNotebook) {
          const isRetrying = !isParentReadOnly && state.retryingMistakeId === m.id;
          const retryInput = isRetrying
            ? el('textarea', { className: 'm-textarea', placeholder: 'Write your improved MBBS retry answer (original exam paper stays locked)...' })
            : null;
          body.append(
            el('div', { className: 'm-card m-card-tight' },
              el('div', { className: 'm-row-between' },
                el('span', { className: 'm-kicker', text: m.subject + ' · ' + m.topic }),
                el('span', {
                  className: m.masteryStatus === 'MASTERED' ? 'm-state-ok' : 'm-state-warn',
                  text: m.masteryStatus.replace(/_/g, ' '),
                }),
              ),
              el('p', { style: { margin: '2px 0', fontSize: '12.5px', fontWeight: '600' }, text: m.prompt }),
              el('p', { className: 'm-text', text: 'Score: ' + m.awardedMarks + '/' + m.maxMarks + ' · Revisions: ' + m.revisionCount + ' · Retries: ' + m.retryAttempts.length }),
              m.missingPoints.length ? el('p', { className: 'm-state-danger', style: { fontSize: '11.5px', margin: '2px 0' }, text: 'Missing: ' + m.missingPoints.join('; ') }) : null,
              m.retryAttempts.length ? el('p', { className: 'm-state-ok', style: { fontSize: '11.5px', margin: '2px 0' }, text: 'Latest Retry: ' + m.retryAttempts[m.retryAttempts.length - 1].text }) : null,
              isRetrying
                ? el('div', { style: { display: 'flex', flexDirection: 'column', gap: '6px', marginTop: '6px' } },
                    retryInput,
                    el('div', { style: { display: 'flex', gap: '6px' } },
                      el('button', {
                        type: 'button',
                        className: 'm-btn m-btn-sm',
                        style: { flex: '1' },
                        text: 'Submit Practice Retry',
                        onClick: () => {
                          const txt = retryInput.value.trim();
                          if (txt.length < 10) {
                            showToast('Write at least 10 characters for your practice retry.');
                            return;
                          }
                          m.retryAttempts.push({ time: nowTimeStr(), text: txt });
                          m.revisionCount += 1;
                          m.masteryStatus = 'MASTERED';
                          state.retryingMistakeId = null;
                          showToast('Practice retry saved! Original submission remains untouched.');
                          renderMobile();
                        },
                      }),
                      el('button', {
                        type: 'button',
                        className: 'm-btn m-btn-sm m-btn-secondary',
                        text: 'Cancel',
                        onClick: () => { state.retryingMistakeId = null; renderMobile(); },
                      }),
                    ),
                  )
                : (!isParentReadOnly
                    ? el('div', { style: { display: 'flex', gap: '6px', marginTop: '6px' } },
                        el('button', {
                          type: 'button',
                          className: 'm-btn m-btn-sm',
                          style: { flex: '1' },
                          text: 'Retry Wrong Question',
                          onClick: () => { state.retryingMistakeId = m.id; renderMobile(); },
                        }),
                        el('button', {
                          type: 'button',
                          className: 'm-btn m-btn-sm m-btn-secondary',
                          text: m.masteryStatus === 'MASTERED' ? 'Re-open' : 'Mark Mastered',
                          onClick: () => {
                            m.masteryStatus = m.masteryStatus === 'MASTERED' ? 'IN_REVISION' : 'MASTERED';
                            m.revisionCount += 1;
                            showToast('Revision tracker updated (' + m.masteryStatus.replace(/_/g, ' ') + ').');
                            renderMobile();
                          },
                        }),
                      )
                    : el('p', { className: 'm-text', text: 'Read-only guardian view (retry & editing restricted to student).' })),
            ),
          );
        }
      } else if (state.postTestReviewTab === 'trends') {
        const avgPct = Math.round(published.reduce((a, s) => a + (s.finalMarks / Math.max(1, s.maxMarks)) * 100, 0) / published.length);
        const mastered = state.mistakeNotebook.filter((m) => m.masteryStatus === 'MASTERED').length;
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('h3', { className: 'm-h3', text: 'Published Performance & Topic Weaknesses' }),
            el('p', { className: 'm-text', text: 'Published Average: ' + avgPct + '% across ' + published.length + ' official test(s) · Mistakes Mastered: ' + mastered + '/' + state.mistakeNotebook.length }),
            ...state.mistakeNotebook.map((m) =>
              el('div', { style: { paddingTop: '6px', borderTop: '1px solid var(--m-border)' } },
                el('div', { className: 'm-row-between' },
                  el('strong', { style: { fontSize: '12px' }, text: m.subject + ' — ' + m.topic }),
                  el('span', { className: 'm-mono m-state-warn', text: Math.round((m.awardedMarks / Math.max(1, m.maxMarks)) * 100) + '%' }),
                ),
                el('p', { className: 'm-text', text: 'Missing concepts: ' + m.missingPoints.length + ' · Factual errors: ' + m.incorrectStatements.length }),
              ),
            ),
          ),
        );
      }
    }

    function generateSecureInviteCode() {
      const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
      const bytes = new Uint8Array(12);
      if (window.crypto && window.crypto.getRandomValues) {
        window.crypto.getRandomValues(bytes);
      } else {
        for (let i = 0; i < 12; i++) bytes[i] = Math.floor(Math.random() * 256);
      }
      let raw = '';
      for (let i = 0; i < 12; i++) raw += alphabet[bytes[i] % alphabet.length];
      return 'MEDP-' + raw.slice(0, 4) + '-' + raw.slice(4, 8) + '-' + raw.slice(8, 12);
    }

    function nowTimeStr() {
      return new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    }

    function renderAdminParentGovernance(body) {
      // 1. Generate Cryptographic Single-Use Invitation (24h Expiry)
      const genCard = el('div', { className: 'm-card m-card-tight' },
        el('h3', { className: 'm-h3', text: '1. Generate Single-Use Parent Invitation (24h)' }),
        el('p', { className: 'm-text', text: 'Select a registered student to issue a random single-use invitation code (never uses predictable student IDs).' }),
        el('div', { style: { display: 'flex', gap: '6px', flexWrap: 'wrap' } },
          ...state.students.map((stu) =>
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm ' + (state.selectedAdminStudentUid === stu.uid ? '' : 'm-btn-secondary'),
              text: stu.name + ' (' + stu.code + ')',
              onClick: () => { state.selectedAdminStudentUid = stu.uid; renderMobile(); },
            }),
          ),
        ),
        el('button', {
          type: 'button',
          className: 'm-btn',
          text: 'Generate 24h Single-Use Code',
          onClick: () => {
            const stu = state.students.find((s) => s.uid === state.selectedAdminStudentUid) || state.students[0];
            const code = generateSecureInviteCode();
            const inv = {
              id: 'inv_' + Math.random().toString(36).slice(2, 8).toUpperCase(),
              studentUid: stu.uid,
              studentCode: stu.code,
              studentName: stu.name,
              code,
              codeHint: code.slice(0, 9) + '-••••',
              status: 'ACTIVE',
              createdAt: nowTimeStr(),
              expiresAtMs: Date.now() + 24 * 60 * 60 * 1000,
            };
            state.parentInvitations.unshift(inv);
            state.lastGeneratedInviteCode = inv;
            state.auditLogs.unshift({
              time: nowTimeStr(),
              actor: 'Administrator',
              action: 'INVITATION_CREATED for ' + stu.name + ' (' + stu.code + ') · ' + inv.codeHint + ' (24h single-use)',
            });
            showToast('Single-use invitation generated: ' + code);
            renderMobile();
          },
        }),
      );

      if (state.lastGeneratedInviteCode && state.lastGeneratedInviteCode.status === 'ACTIVE') {
        const inv = state.lastGeneratedInviteCode;
        genCard.append(
          el('div', {
            style: {
              marginTop: '6px',
              padding: '10px',
              borderRadius: '10px',
              border: '1px solid var(--m-accent)',
              background: 'var(--m-bg)',
            },
          },
            el('p', { className: 'm-kicker', text: 'Share Once With Parent · Expires in 24 Hours' }),
            el('p', { className: 'm-mono', style: { margin: '4px 0', fontSize: '15px', fontWeight: '700' }, text: inv.code }),
            el('p', { className: 'm-text', text: 'Student: ' + inv.studentName + ' (' + inv.studentCode + ')' }),
            el('div', { style: { display: 'flex', gap: '6px', marginTop: '6px' } },
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm',
                text: 'Copy Code',
                onClick: () => {
                  if (navigator.clipboard && navigator.clipboard.writeText) {
                    navigator.clipboard.writeText(inv.code).catch(() => {});
                  }
                  showToast('Copied ' + inv.code);
                },
              }),
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm m-btn-secondary',
                text: 'Open Parent Login',
                onClick: () => { setRole('parent'); },
              }),
            ),
          ),
        );
      }
      body.append(genCard);

      // 2. Pending & Historical Linking Requests (Admin Approval)
      const reqCard = el('div', { className: 'm-card m-card-tight' },
        el('h3', { className: 'm-h3', text: '2. Parent Linking Requests (' + state.parentLinkRequests.filter((r) => r.status === 'PENDING').length + ' Pending)' }),
      );
      if (state.parentLinkRequests.length === 0) {
        reqCard.append(el('p', { className: 'm-text', text: 'No pending linking requests. Switch to Parent Role to login and redeem an invitation code.' }));
      } else {
        for (const req of state.parentLinkRequests) {
          const item = el('div', { style: { paddingTop: '8px', borderTop: '1px solid var(--m-border)', display: 'flex', flexDirection: 'column', gap: '4px' } },
            el('div', { className: 'm-row-between' },
              el('strong', { style: { fontSize: '13px' }, text: req.parentName + ' (' + req.relationship + ')' }),
              el('span', {
                className: req.status === 'APPROVED' ? 'm-state-ok' : req.status === 'REJECTED' ? 'm-state-danger' : 'm-state-warn',
                text: req.status,
              }),
            ),
            el('p', { className: 'm-text', text: 'Verified Contact: ' + req.verifiedContact + ' (' + req.authMethod + ')' }),
            el('p', { className: 'm-text', text: 'Student: ' + req.studentName + ' · ID: ' + req.studentCode }),
            el('p', { className: 'm-text', text: 'Invitation: ' + req.codeHint + ' (' + req.invitationId + ') · ' + req.requestedAt }),
          );
          if (req.status === 'PENDING') {
            item.append(
              el('div', { style: { display: 'flex', gap: '8px', marginTop: '4px' } },
                el('button', {
                  type: 'button',
                  className: 'm-btn m-btn-sm',
                  style: { flex: '1' },
                  text: 'Approve Link',
                  onClick: () => {
                    req.status = 'APPROVED';
                    req.reviewNotes = 'Relationship verified by Administrator';
                    const existing = state.parentLinks.find((l) => l.parentUid === req.parentUid && l.studentUid === req.studentUid);
                    if (existing) {
                      existing.status = 'ACTIVE';
                      existing.relationship = req.relationship;
                      existing.revokeReason = '';
                    } else {
                      state.parentLinks.unshift({
                        id: 'link_' + Date.now(),
                        parentUid: req.parentUid,
                        parentName: req.parentName,
                        verifiedContact: req.verifiedContact,
                        studentUid: req.studentUid,
                        studentCode: req.studentCode,
                        studentName: req.studentName,
                        relationship: req.relationship,
                        status: 'ACTIVE',
                        approvedAt: nowTimeStr(),
                        revokeReason: '',
                      });
                    }
                    state.auditLogs.unshift({
                      time: nowTimeStr(),
                      actor: 'Administrator',
                      action: 'LINK_APPROVED: ' + req.parentName + ' (' + req.relationship + ') -> ' + req.studentName,
                    });
                    showToast('Approved guardian link for ' + req.parentName);
                    renderMobile();
                  },
                }),
                el('button', {
                  type: 'button',
                  className: 'm-btn m-btn-sm m-btn-secondary',
                  style: { flex: '1' },
                  text: 'Reject',
                  onClick: () => {
                    req.status = 'REJECTED';
                    req.reviewNotes = 'Guardian identity could not be verified';
                    state.auditLogs.unshift({
                      time: nowTimeStr(),
                      actor: 'Administrator',
                      action: 'LINK_REQUEST_REJECTED: ' + req.parentName + ' -> ' + req.studentName,
                    });
                    showToast('Linking request rejected.');
                    renderMobile();
                  },
                }),
              ),
            );
          }
          reqCard.append(item);
        }
      }
      body.append(reqCard);

      // 3. Issued Invitations Status & Revocation
      if (state.parentInvitations.length > 0) {
        const invList = el('div', { className: 'm-card m-card-tight' },
          el('h3', { className: 'm-h3', text: '3. Issued Invitations (' + state.parentInvitations.length + ')' }),
        );
        for (const inv of state.parentInvitations) {
          const isExpired = inv.status === 'ACTIVE' && Date.now() > inv.expiresAtMs;
          const displayStatus = isExpired ? 'EXPIRED' : inv.status;
          invList.append(
            el('div', { style: { paddingTop: '8px', borderTop: '1px solid var(--m-border)', display: 'flex', flexDirection: 'column', gap: '4px' } },
              el('div', { className: 'm-row-between' },
                el('span', { className: 'm-mono', style: { fontSize: '12px', fontWeight: '700' }, text: inv.codeHint + ' · ' + inv.studentCode }),
                el('span', {
                  className: displayStatus === 'ACTIVE' ? 'm-state-ok' : 'm-state-warn',
                  text: displayStatus,
                }),
              ),
              el('p', { className: 'm-text', text: inv.studentName + ' · Created ' + inv.createdAt }),
              displayStatus === 'ACTIVE'
                ? el('div', { style: { display: 'flex', gap: '6px' } },
                    el('button', {
                      type: 'button',
                      className: 'm-btn m-btn-sm m-btn-secondary',
                      text: 'Revoke Code',
                      onClick: () => {
                        inv.status = 'REVOKED';
                        state.auditLogs.unshift({ time: nowTimeStr(), actor: 'Administrator', action: 'INVITATION_REVOKED: ' + inv.codeHint });
                        showToast('Invitation revoked.');
                        renderMobile();
                      },
                    }),
                    el('button', {
                      type: 'button',
                      className: 'm-btn m-btn-sm m-btn-secondary',
                      text: 'Test Expiry',
                      onClick: () => {
                        inv.expiresAtMs = Date.now() - 1000;
                        showToast('Simulated 24h expiry on ' + inv.codeHint);
                        renderMobile();
                      },
                    }),
                  )
                : null,
            ),
          );
        }
        body.append(invList);
      }

      // 4. Active & Revoked Linked Guardians
      const linkCard = el('div', { className: 'm-card m-card-tight' },
        el('h3', { className: 'm-h3', text: '4. Active Linked Guardians (' + state.parentLinks.filter((l) => l.status === 'ACTIVE').length + ')' }),
      );
      for (const link of state.parentLinks) {
        linkCard.append(
          el('div', { style: { paddingTop: '8px', borderTop: '1px solid var(--m-border)', display: 'flex', flexDirection: 'column', gap: '4px' } },
            el('div', { className: 'm-row-between' },
              el('strong', { style: { fontSize: '13px' }, text: link.parentName + ' (' + link.relationship + ')' }),
              el('span', { className: link.status === 'ACTIVE' ? 'm-state-ok' : 'm-state-danger', text: link.status }),
            ),
            el('p', { className: 'm-text', text: link.verifiedContact + ' -> ' + link.studentName + ' (' + link.studentCode + ')' }),
            link.status === 'ACTIVE'
              ? el('button', {
                  type: 'button',
                  className: 'm-btn m-btn-sm m-btn-secondary',
                  text: 'Revoke Parent Access',
                  onClick: () => {
                    link.status = 'REVOKED';
                    link.revokeReason = 'Revoked by Administrator';
                    state.auditLogs.unshift({
                      time: nowTimeStr(),
                      actor: 'Administrator',
                      action: 'LINK_REVOKED: ' + link.parentName + ' access to ' + link.studentName + ' revoked.',
                    });
                    showToast('Access immediately revoked for ' + link.parentName);
                    renderMobile();
                  },
                })
              : el('p', { className: 'm-text', text: 'Revoked: ' + (link.revokeReason || 'By Administrator') }),
          ),
        );
      }
      body.append(linkCard);

      // 5. Audit Logs
      const auditCard = el('div', { className: 'm-card m-card-tight' },
        el('h3', { className: 'm-h3', text: '5. Linking & Access Audit Log' }),
      );
      for (const entry of state.auditLogs.slice(0, 8)) {
        auditCard.append(
          el('div', { style: { paddingTop: '6px', borderTop: '1px solid var(--m-border)' } },
            el('div', { className: 'm-meta' },
              el('span', { className: 'm-mono', text: entry.time }),
              el('span', { text: '·' }),
              el('span', { text: entry.actor }),
            ),
            el('p', { style: { margin: '2px 0 0', fontSize: '12px' }, text: entry.action }),
          ),
        );
      }
      body.append(auditCard);
    }

    function renderAdminSatisfactionDashboard(body) {
      const gate = getTomorrowUnlockGate();
      const reviews = state.parentDailyReviews;
      const eligibleDays = reviews.length + (gate.readyForParentReview ? 1 : 0);
      const participationPct = eligibleDays > 0 ? Math.round((reviews.length / eligibleDays) * 100) : 0;
      const avgRating = reviews.length
        ? (reviews.reduce((s, r) => s + r.starRating, 0) / reviews.length).toFixed(1)
        : '—';
      const lowReviews = reviews.filter((r) => r.isLowRating);
      const unreviewedLow = lowReviews.filter((r) => !r.adminReviewed);

      body.append(
        el('div', { className: 'm-metrics-2' },
          el('div', { className: 'm-stat' },
            el('span', { className: 'm-stat-val', text: participationPct + '%' }),
            el('span', { className: 'm-stat-lbl', text: 'Participation (' + reviews.length + '/' + eligibleDays + ')' }),
          ),
          el('div', { className: 'm-stat' },
            el('span', { className: 'm-stat-val', text: avgRating === '—' ? '—' : avgRating + '★' }),
            el('span', { className: 'm-stat-lbl', text: 'Avg Satisfaction' }),
          ),
        ),
        el('div', { className: 'm-metrics-2' },
          el('div', { className: 'm-stat' },
            el('span', { className: 'm-stat-val', text: String(lowReviews.length) }),
            el('span', { className: 'm-stat-lbl', text: 'Low Ratings (' + unreviewedLow.length + ' open)' }),
          ),
          el('div', { className: 'm-stat' },
            el('span', { className: 'm-stat-val', text: String(gate.readyForParentReview ? 1 : 0) }),
            el('span', { className: 'm-stat-lbl', text: 'Pending Reviews' }),
          ),
        ),
      );

      // Grace Period & Low-Rating Alert Policy
      const graceIn = el('input', {
        className: 'm-input',
        type: 'number',
        min: '1',
        max: '72',
        value: String(state.reviewPolicy.gracePeriodHours),
      });
      const threshIn = el('input', {
        className: 'm-input',
        type: 'number',
        min: '1',
        max: '3',
        value: String(state.reviewPolicy.lowRatingThreshold),
      });
      body.append(
        el('div', { className: 'm-card m-card-tight' },
          el('h3', { className: 'm-h3', text: 'Grace Period & Low-Rating Policy' }),
          el('div', { style: { display: 'flex', gap: '8px' } },
            el('div', { style: { flex: '1' } }, el('label', { className: 'm-label', text: 'Grace Hours (1-72)' }), graceIn),
            el('div', { style: { flex: '1' } }, el('label', { className: 'm-label', text: 'Low Alert <= ★' }), threshIn),
          ),
          el('button', {
            type: 'button',
            className: 'm-btn m-btn-sm',
            text: 'Save Policy',
            onClick: () => {
              state.reviewPolicy.gracePeriodHours = Math.max(1, Math.min(72, Number(graceIn.value) || 12));
              state.reviewPolicy.lowRatingThreshold = Math.max(1, Math.min(3, Number(threshIn.value) || 2));
              state.auditLogs.unshift({
                time: nowTimeStr(),
                actor: 'Administrator',
                action: 'PARENT_REVIEW_POLICY_UPDATED: Grace=' + state.reviewPolicy.gracePeriodHours + 'h, LowAlert<=' + state.reviewPolicy.lowRatingThreshold + '★',
              });
              showToast('Updated grace period to ' + state.reviewPolicy.gracePeriodHours + 'h.');
              renderMobile();
            },
          }),
        ),
      );

      // Pending Review & Admin Override Control
      const overrideReasonIn = el('input', {
        className: 'm-input',
        placeholder: 'Audit reason for Admin schedule override...',
        value: 'Parent did not respond within grace period; unlocking student progression',
      });
      body.append(
        el('div', { className: 'm-card m-card-tight' },
          el('h3', { className: 'm-h3', text: 'Pending Reviews & Admin Override' }),
          gate.overrideActive
            ? el('p', { className: 'm-state-ok', text: 'Admin Override Active for Tomorrow: ' + gate.overrideReason })
            : gate.readyForParentReview
              ? el('div', { style: { display: 'flex', flexDirection: 'column', gap: '8px' } },
                  el('p', {
                    className: gate.graceExpired ? 'm-state-danger' : 'm-text',
                    text: gate.graceExpired
                      ? 'GRACE EXPIRED: Aarav Sharma (MED-301) completed Today’s topics & Daily Test, but guardian has not responded within ' + state.reviewPolicy.gracePeriodHours + 'h.'
                      : 'Aarav Sharma (MED-301) is awaiting parent daily review for Today.',
                  }),
                  overrideReasonIn,
                  el('div', { style: { display: 'flex', gap: '6px' } },
                    el('button', {
                      type: 'button',
                      className: 'm-btn m-btn-sm m-btn-secondary',
                      style: { flex: '1' },
                      text: gate.graceExpired ? 'Grace Expired (Active)' : 'Simulate Grace Expiry',
                      onClick: () => {
                        state.tomorrowUnlockOverride.simulatedGraceExpired = true;
                        state.auditLogs.unshift({
                          time: nowTimeStr(),
                          actor: 'System',
                          action: 'PARENT_REVIEW_GRACE_EXPIRED for Aarav Sharma (MED-301) — Admin notified.',
                        });
                        showToast('Simulated grace period expiry — Admin alert triggered.');
                        renderMobile();
                      },
                    }),
                    el('button', {
                      type: 'button',
                      className: 'm-btn m-btn-sm',
                      style: { flex: '1' },
                      text: 'Grant Admin Override',
                      onClick: () => {
                        const r = overrideReasonIn.value.trim();
                        if (!r) { showToast('Audit reason is required.'); return; }
                        state.tomorrowUnlockOverride.active = true;
                        state.tomorrowUnlockOverride.adminName = 'Dr. Academic Coordinator';
                        state.tomorrowUnlockOverride.reason = r;
                        state.tomorrowUnlockOverride.time = nowTimeStr();
                        state.auditLogs.unshift({
                          time: nowTimeStr(),
                          actor: 'Administrator',
                          action: 'ADMIN_SCHEDULE_OVERRIDE_GRANTED for Aarav Sharma (Tomorrow): ' + r,
                        });
                        showToast('Authorized Admin Override granted — Tomorrow unlocked!');
                        renderMobile();
                      },
                    }),
                  ),
                )
              : el('p', {
                  className: 'm-text',
                  text: gate.reviewSubmitted
                    ? 'Today’s parent review is already submitted (' + gate.todayReview.starRating + '/5 ★). Tomorrow is unlocked.'
                    : 'Student must first complete Today’s mandatory topics and submit the Daily Theory Test.',
                }),
        ),
      );

      // Low Ratings Alert Queue & All Reviews (Audited Corrections)
      const revCard = el('div', { className: 'm-card m-card-tight' },
        el('h3', { className: 'm-h3', text: 'Submitted Daily Reviews & Low-Rating Alerts (' + reviews.length + ')' }),
      );
      for (const rev of reviews) {
        const block = el('div', { style: { paddingTop: '8px', borderTop: '1px solid var(--m-border)', display: 'flex', flexDirection: 'column', gap: '4px' } },
          el('div', { className: 'm-row-between' },
            el('strong', { style: { fontSize: '13px' }, text: rev.studentName + ' · ' + rev.dayLabel }),
            el('span', { className: rev.isLowRating ? 'm-state-danger' : 'm-state-ok', text: rev.starRating + ' / 5 ★' }),
          ),
          el('p', { className: 'm-text', text: 'By ' + rev.parentName + ' (' + rev.relationship + ') · ' + rev.submittedAt }),
          rev.feedback ? el('p', { className: 'm-text', text: '"' + rev.feedback + '"' }) : null,
          rev.isAdminCorrected
            ? el('p', { className: 'm-state-warn', style: { fontSize: '11.5px' }, text: 'Audited Admin Correction (Original: ' + rev.originalStarRating + '★): ' + rev.correctionReason })
            : null,
          rev.isLowRating && rev.adminReviewed
            ? el('p', { className: 'm-state-ok', style: { fontSize: '11.5px' }, text: 'Admin Follow-Up Logged: ' + rev.adminReviewNote })
            : null,
        );
        const actions = el('div', { style: { display: 'flex', gap: '6px', marginTop: '4px' } });
        if (rev.isLowRating && !rev.adminReviewed) {
          actions.append(
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm',
              style: { flex: '1' },
              text: 'Acknowledge Low Rating',
              onClick: () => {
                rev.adminReviewed = true;
                rev.adminReviewNote = 'Scheduled faculty academic check-in with parent & student';
                state.auditLogs.unshift({
                  time: nowTimeStr(),
                  actor: 'Administrator',
                  action: 'ADMIN_LOW_RATING_REVIEWED (' + rev.starRating + '/5★): ' + rev.adminReviewNote,
                });
                showToast('Low rating acknowledged with follow-up note.');
                renderMobile();
              },
            }),
          );
        }
        actions.append(
          el('button', {
            type: 'button',
            className: 'm-btn m-btn-sm m-btn-secondary',
            style: { flex: '1' },
            text: 'Audited Correction (+1★)',
            onClick: () => {
              const prev = rev.starRating;
              const next = prev < 5 ? prev + 1 : 4;
              if (rev.originalStarRating === null) rev.originalStarRating = prev;
              rev.starRating = next;
              rev.isLowRating = next <= state.reviewPolicy.lowRatingThreshold;
              rev.isAdminCorrected = true;
              rev.correctionReason = 'Corrected upon verified parent request';
              state.auditLogs.unshift({
                time: nowTimeStr(),
                actor: 'Administrator',
                action: 'PARENT_REVIEW_ADMIN_CORRECTED (' + prev + '★ -> ' + next + '★): ' + rev.correctionReason,
              });
              showToast('Audited correction saved (' + prev + '★ -> ' + next + '★).');
              renderMobile();
            },
          }),
        );
        block.append(actions);
        revCard.append(block);
      }
      body.append(revCard);
    }

    function renderStudentTopicStudyView(body, pkg) {
      body.append(
        el('div', { className: 'm-card m-card-tight' },
          el('div', { className: 'm-row-between' },
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm m-btn-secondary',
              text: '← Back to Schedule',
              onClick: () => { state.studentActiveStudyPkgId = null; renderMobile(); },
            }),
            el('span', { className: 'm-state-ok', style: { fontSize: '11.5px' }, text: 'APPROVED v' + pkg.versionNumber }),
          ),
          el('p', { className: 'm-kicker', text: pkg.mbbsYear + ' · ' + pkg.subject + ' · ' + pkg.chapter }),
          el('h2', { className: 'm-h2', text: pkg.topic }),
          el('div', { style: { display: 'flex', flexWrap: 'wrap', gap: '6px', marginTop: '6px' } },
            ['notes', 'marks', 'original', 'flashcards', 'recall'].map((tabKey) => {
              const labels = { notes: 'Notes', marks: '2/5/10/15M', original: 'Pages (' + pkg.pages.length + ')', flashcards: 'Cards (' + pkg.flashcards.length + ')', recall: 'Recall' };
              return el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm ' + (state.studentStudyTab === tabKey ? '' : 'm-btn-secondary'),
                text: labels[tabKey],
                onClick: () => { state.studentStudyTab = tabKey; renderMobile(); },
              });
            }),
          ),
        ),
      );

      if (state.studentStudyTab === 'notes') {
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('p', { className: 'm-text', text: pkg.examNotes.summary }),
            el('div', { className: 'm-row-between', style: { marginTop: '6px' } },
              el('span', { className: 'm-mono', style: { fontSize: '11.5px' }, text: 'Revisions: ' + pkg.revisionCount }),
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm',
                text: 'Mark Revision Done',
                onClick: () => {
                  pkg.revisionCount += 1;
                  showToast('Topic revision #' + pkg.revisionCount + ' recorded.');
                  renderMobile();
                },
              }),
            ),
          ),
        );
        for (const sec of pkg.examNotes.sections) {
          body.append(
            el('div', { className: 'm-card m-card-tight' },
              el('div', { className: 'm-row-between' },
                el('h3', { className: 'm-h3', text: sec.title }),
                el('span', { className: 'm-mono', style: { fontSize: '11px' }, text: 'Pages: ' + sec.sourcePages.join(',') }),
              ),
              el('p', { className: 'm-state-ok', style: { fontSize: '11px', fontWeight: '700' }, text: 'FROM UPLOADED NOTES' }),
              ...sec.uploadedPoints.map((pt) => el('p', { className: 'm-text', text: '• ' + pt })),
              el('p', { className: 'm-state-warn', style: { fontSize: '11px', fontWeight: '700', marginTop: '4px' }, text: 'SUPPLEMENTARY AI EXPLANATION' }),
              ...sec.aiSupplementary.map((pt) => el('p', { className: 'm-text', text: '◦ ' + pt })),
            ),
          );
        }
      } else if (state.studentStudyTab === 'marks') {
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('div', { style: { display: 'flex', gap: '6px' } },
              pkg.examNotes.markWise.map((mw) =>
                el('button', {
                  type: 'button',
                  className: 'm-btn m-btn-sm ' + (state.studentSelectedMarks === mw.marks ? '' : 'm-btn-secondary'),
                  style: { flex: '1' },
                  text: mw.marks + 'M',
                  onClick: () => { state.studentSelectedMarks = mw.marks; renderMobile(); },
                }),
              ),
            ),
          ),
        );
        const activeAns = pkg.examNotes.markWise.find((m) => m.marks === state.studentSelectedMarks) || pkg.examNotes.markWise[0];
        if (activeAns) {
          body.append(
            el('div', { className: 'm-card m-card-tight' },
              el('p', { className: 'm-kicker', text: activeAns.marks + '-Mark University Exam Pattern' }),
              el('h3', { className: 'm-h3', text: activeAns.prompt }),
              el('p', { className: 'm-text', text: activeAns.intro }),
              el('p', { className: 'm-state-ok', style: { fontSize: '11px', fontWeight: '700', marginTop: '4px' }, text: 'UPLOADED SOURCE POINTS' }),
              ...activeAns.sourcePoints.map((pt) => el('p', { className: 'm-text', text: '• ' + pt })),
              el('p', { className: 'm-state-warn', style: { fontSize: '11px', fontWeight: '700', marginTop: '4px' }, text: 'EXAM WRITING TIPS (AI)' }),
              ...activeAns.suppPoints.map((pt) => el('p', { className: 'm-text', text: '◦ ' + pt })),
            ),
          );
        }
      } else if (state.studentStudyTab === 'original') {
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('h3', { className: 'm-h3', text: 'Original Uploaded Pages (Order Preserved)' }),
            ...pkg.pages.map((p) => el('p', { className: 'm-text', text: 'Page ' + p.pageOrder + ': ' + p.fileName + ' (' + p.sizeKb + ' KB)' })),
          ),
          el('div', { className: 'm-card m-card-tight' },
            el('h3', { className: 'm-h3', text: 'Admin-Verified OCR Reference' }),
            el('p', { className: 'm-text', style: { whiteSpace: 'pre-line' }, text: pkg.ocr.text }),
          ),
        );
      } else if (state.studentStudyTab === 'flashcards') {
        const deck = pkg.flashcards
          .filter((c) => state.studentFlashcardFilter === 'ALL' || (state.studentFlashcardFilter === 'DIFFICULT' && c.difficult))
          .slice()
          .sort((a, b) => (b.difficult ? 1 : 0) - (a.difficult ? 1 : 0) || a.intervalDays - b.intervalDays);

        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('div', { style: { display: 'flex', gap: '6px' } },
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm ' + (state.studentFlashcardFilter === 'ALL' ? '' : 'm-btn-secondary'),
                style: { flex: '1' },
                text: 'All (' + pkg.flashcards.length + ')',
                onClick: () => { state.studentFlashcardFilter = 'ALL'; state.studentFlashcardIndex = 0; state.studentFlashcardRevealed = false; renderMobile(); },
              }),
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm ' + (state.studentFlashcardFilter === 'DIFFICULT' ? '' : 'm-btn-secondary'),
                style: { flex: '1' },
                text: 'Difficult (' + pkg.flashcards.filter((c) => c.difficult).length + ')',
                onClick: () => { state.studentFlashcardFilter = 'DIFFICULT'; state.studentFlashcardIndex = 0; state.studentFlashcardRevealed = false; renderMobile(); },
              }),
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm m-btn-secondary',
                text: 'Shuffle',
                onClick: () => {
                  pkg.flashcards.sort(() => Math.random() - 0.5);
                  state.studentFlashcardIndex = 0;
                  state.studentFlashcardRevealed = false;
                  showToast('Deck shuffled.');
                  renderMobile();
                },
              }),
            ),
          ),
        );

        if (!deck.length) {
          body.append(el('div', { className: 'm-card m-card-tight' }, el('p', { className: 'm-text', text: 'No cards in this filter.' })));
        } else {
          const idx = Math.min(state.studentFlashcardIndex, deck.length - 1);
          const card = deck[idx];
          body.append(
            el('div', { className: 'm-card m-card-tight', style: { borderColor: card.difficult ? 'var(--danger)' : 'var(--m-accent)' } },
              el('div', { className: 'm-row-between' },
                el('span', { className: 'm-kicker', text: 'Card ' + (idx + 1) + '/' + deck.length + ' · ' + card.category }),
                card.difficult ? el('span', { className: 'm-state-danger', style: { fontSize: '11px' }, text: 'DIFFICULT (Lapses: ' + card.lapses + ')' }) : el('span', { className: 'm-mono', style: { fontSize: '11px' }, text: 'Interval: ' + card.intervalDays + 'd' }),
              ),
              el('p', { className: 'm-text', style: { fontSize: '11px' }, text: card.supp ? 'AI Supplementary Card' : 'From Uploaded Notes · Page ' + card.pageRef }),
              el('h3', { className: 'm-h3', style: { marginTop: '6px' }, text: card.front }),
              state.studentFlashcardRevealed
                ? el('div', { style: { marginTop: '8px', paddingTop: '8px', borderTop: '1px solid var(--m-border)', display: 'flex', flexDirection: 'column', gap: '8px' } },
                    el('p', { className: 'm-text', text: card.back }),
                    el('div', { style: { display: 'flex', gap: '6px' } },
                      el('button', {
                        type: 'button',
                        className: 'm-btn m-btn-sm m-btn-secondary',
                        style: { flex: '1', borderColor: 'var(--danger)', color: 'var(--danger)' },
                        text: "Don't Know (Repeat Soon)",
                        onClick: () => {
                          card.difficult = true;
                          card.lapses += 1;
                          card.reps = 0;
                          card.intervalDays = 0;
                          state.studentFlashcardRevealed = false;
                          state.studentFlashcardIndex = (idx + 1) % deck.length;
                          showToast('Marked Difficult — prioritized in spaced repetition!');
                          renderMobile();
                        },
                      }),
                      el('button', {
                        type: 'button',
                        className: 'm-btn m-btn-sm',
                        style: { flex: '1' },
                        text: 'Know (+Interval)',
                        onClick: () => {
                          card.reps += 1;
                          card.intervalDays = card.reps === 1 ? 1 : card.reps === 2 ? 3 : card.intervalDays * 2;
                          if (card.reps >= 2) card.difficult = false;
                          state.studentFlashcardRevealed = false;
                          state.studentFlashcardIndex = (idx + 1) % deck.length;
                          showToast('Mastery updated! Next review in ' + card.intervalDays + ' day(s).');
                          renderMobile();
                        },
                      }),
                    ),
                  )
                : el('button', {
                    type: 'button',
                    className: 'm-btn m-btn-sm',
                    style: { marginTop: '8px' },
                    text: 'Reveal Answer',
                    onClick: () => { state.studentFlashcardRevealed = true; renderMobile(); },
                  }),
            ),
          );
        }
      } else {
        for (const rq of pkg.examNotes.recallQuestions) {
          body.append(
            el('div', { className: 'm-card m-card-tight' },
              el('h3', { className: 'm-h3', text: rq.q }),
              el('p', { className: 'm-text', text: 'Expected Key Point: ' + rq.a }),
            ),
          );
        }
      }
    }

    function renderAdminNotesStudio(body) {
      // Free-tier cost & limits card + Quick Multi-Page Upload
      const topicSelect = el('select', { className: 'm-input' },
        state.topics.map((t) => el('option', { value: t.id, text: t.subject + ' — ' + t.title })),
      );
      const sourceSelect = el('select', { className: 'm-input' },
        ['Handwritten Notes', 'Printed Notes', 'Multi-Page Images', 'PDF Document'].map((s) => el('option', { value: s, text: s })),
      );
      body.append(
        el('div', { className: 'm-card m-card-tight' },
          el('p', { className: 'm-kicker', text: 'Free-Tier AI • Zero Paid Billing Activated' }),
          el('p', { className: 'm-text', text: 'Model: gemini-4-hydrogen (Free Tier) · Max 12 pages · 15 MB/file · Drafts stay unpublished until Admin approves.' }),
          topicSelect,
          sourceSelect,
          el('button', {
            type: 'button',
            className: 'm-btn m-btn-sm',
            text: 'Upload Multi-Page Note Package (2 Pages)',
            onClick: () => {
              const t = state.topics.find((x) => x.id === topicSelect.value) || state.topics[0];
              const id = 'pkg_' + Date.now();
              const newPkg = {
                packageId: id,
                mbbsYear: '3rd MBBS',
                subject: t.subject,
                unit: 'Unit II',
                chapter: t.chapter,
                topic: t.title,
                subtopic: t.subtopics,
                linkedScheduleTopicId: t.id,
                sourceType: sourceSelect.value,
                workflowStatus: 'UPLOADED',
                versionNumber: 1,
                configuredMarks: [2, 5, 10, 15],
                pages: [
                  { pageOrder: 1, fileName: t.subject + '_Notes_P1.jpg', sizeKb: 380 },
                  { pageOrder: 2, fileName: t.subject + '_Notes_P2.jpg', sizeKb: 410 },
                ],
                ocr: null,
                examNotes: null,
                flashcards: [],
                versions: [
                  { v: 1, action: 'UPLOADED', by: 'Admin', summary: 'Uploaded 2 ordered pages (' + sourceSelect.value + ').', time: nowTimeStr() },
                ],
                revisionCount: 0,
              };
              state.notesStudioPackages.unshift(newPkg);
              state.adminSelectedNotesPkgId = id;
              showToast('Uploaded 2 pages for "' + t.title + '". Run OCR next!');
              renderMobile();
            },
          }),
        ),
      );

      for (const pkg of state.notesStudioPackages) {
        const isPub = pkg.workflowStatus === 'APPROVED_PUBLISHED';
        const card = el('div', { className: 'm-card m-card-tight', style: { borderColor: isPub ? 'var(--ok)' : 'var(--warn)' } },
          el('div', { className: 'm-row-between' },
            el('span', { className: 'm-kicker', text: pkg.subject + ' · v' + pkg.versionNumber + ' · ' + pkg.pages.length + ' Pages' }),
            el('span', { className: isPub ? 'm-state-ok' : 'm-state-warn', style: { fontSize: '11px' }, text: pkg.workflowStatus }),
          ),
          el('h3', { className: 'm-h3', text: pkg.topic }),
          el('p', { className: 'm-text', text: pkg.chapter + ' · ' + pkg.sourceType + ' · ' + pkg.flashcards.length + ' flashcards' }),
        );

        const row = el('div', { style: { display: 'flex', flexWrap: 'wrap', gap: '6px', marginTop: '6px' } });
        if (!pkg.ocr) {
          row.append(
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm',
              text: '1. Run AI OCR',
              onClick: () => {
                pkg.ocr = {
                  verified: false,
                  text: '[Page 1] ' + pkg.topic + ' — Core definitions, etiology & clinical features extracted verbatim.\\n[Page 2] Diagram & management protocol. [UNREADABLE: smudged dose on line 4 — flagged for Admin manual verification].',
                  unclearSections: [{ page: 2, hint: 'Line 4 margin', reason: 'Unclear handwriting — never guessed' }],
                  diagrams: [{ page: 2, title: pkg.topic + ' Diagram', labels: ['Key Landmark A', 'Key Landmark B'] }],
                };
                pkg.workflowStatus = 'OCR_EXTRACTED';
                pkg.versionNumber += 1;
                pkg.versions.unshift({ v: pkg.versionNumber, action: 'OCR_EXTRACTED', by: 'Admin', summary: 'OCR extracted (1 unclear handwriting region flagged).', time: nowTimeStr() });
                showToast('OCR extracted with 1 unclear section flagged. Verify OCR next.');
                renderMobile();
              },
            }),
          );
        } else if (!pkg.ocr.verified) {
          card.append(
            el('p', { className: 'm-state-danger', style: { fontSize: '11.5px', marginTop: '4px' }, text: 'Unclear OCR Flagged (p.2): Unclear handwriting — never guessed. Verify below.' }),
          );
          row.append(
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm',
              text: '2. Verify OCR',
              onClick: () => {
                pkg.ocr.verified = true;
                pkg.versionNumber += 1;
                pkg.versions.unshift({ v: pkg.versionNumber, action: 'OCR_VERIFIED', by: 'Admin', summary: 'Admin verified OCR & resolved unclear flag.', time: nowTimeStr() });
                showToast('OCR verified! Ready to generate exam notes & flashcards.');
                renderMobile();
              },
            }),
          );
        } else if (!pkg.examNotes) {
          row.append(
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm',
              text: '3. Generate Notes & Flashcards',
              onClick: () => {
                pkg.examNotes = {
                  summary: 'Structured MBBS notes for ' + pkg.topic + ' (2/5/10/15-mark patterns) distinguishing uploaded notes from AI supplementary explanations.',
                  sections: [
                    { title: '1. Definition & Etiopathogenesis', sourcePages: [1], uploadedPoints: ['Directly traced to uploaded Page 1 notes for ' + pkg.topic], aiSupplementary: ['Supplementary MBBS conceptual correlation added for clarity.'] },
                    { title: '2. Clinical Features & Management', sourcePages: [2], uploadedPoints: ['Verified treatment and investigation steps from Page 2.'], aiSupplementary: ['Exam-oriented complication summary (no fabricated statistics).'] },
                  ],
                  markWise: [2, 5, 10, 15].map((m) => ({
                    marks: m,
                    prompt: m + '-Mark University Question on ' + pkg.topic,
                    intro: 'Exam-structured opening statement tailored for ' + m + ' marks.',
                    sourcePoints: ['Core point anchored to verified uploaded Page 1', 'Diagnostic/management highlight from Page 2'],
                    suppPoints: ['Underline high-yield keywords and sketch the labelled diagram.'],
                  })),
                  recallQuestions: [
                    { id: 'rq_' + Date.now(), q: 'List key diagnostic features of ' + pkg.topic + '.', a: 'Verified from uploaded Page 1–2.' },
                  ],
                };
                pkg.flashcards = [
                  { id: 'fc_' + Date.now() + '_1', category: 'Definition & Classification', front: 'Define ' + pkg.topic + ' (Core Uploaded Concept).', back: 'Verified core definition from uploaded Page 1.', pageRef: 1, supp: false, difficult: false, reps: 0, intervalDays: 0, lapses: 0 },
                  { id: 'fc_' + Date.now() + '_2', category: 'Clinical Case', front: 'Clinical presentation vignette for ' + pkg.topic + '?', back: 'Classic clinical features & first-line investigation from Page 2.', pageRef: 2, supp: false, difficult: false, reps: 0, intervalDays: 0, lapses: 0 },
                  { id: 'fc_' + Date.now() + '_3', category: 'High-Yield Exam', front: 'Key management step for ' + pkg.topic + '?', back: 'First-line management protocol from verified notes.', pageRef: 2, supp: true, difficult: false, reps: 0, intervalDays: 0, lapses: 0 },
                ];
                pkg.workflowStatus = 'AI_DRAFT_READY';
                pkg.versionNumber += 1;
                pkg.versions.unshift({ v: pkg.versionNumber, action: 'AI_GENERATED_DRAFT', by: 'Admin', summary: 'Generated 2/5/10/15M notes & 3 flashcards (UNPUBLISHED draft).', time: nowTimeStr() });
                showToast('AI draft generated (unpublished). Review & Approve to publish.');
                renderMobile();
              },
            }),
          );
        } else if (!isPub) {
          row.append(
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm',
              text: '4. Approve & Publish',
              onClick: () => {
                pkg.workflowStatus = 'APPROVED_PUBLISHED';
                pkg.versionNumber += 1;
                pkg.versions.unshift({ v: pkg.versionNumber, action: 'APPROVED_AND_PUBLISHED', by: 'Admin', summary: 'Approved & published to Student Schedule.', time: nowTimeStr() });
                showToast('Published! Now visible under Student Daily Schedule.');
                renderMobile();
              },
            }),
          );
        } else {
          row.append(
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm m-btn-secondary',
              text: 'Withdraw from Students',
              onClick: () => {
                pkg.workflowStatus = 'WITHDRAWN';
                pkg.versionNumber += 1;
                pkg.versions.unshift({ v: pkg.versionNumber, action: 'WITHDRAWN', by: 'Admin', summary: 'Withdrawn from student visibility for revision.', time: nowTimeStr() });
                showToast('Withdrawn — immediately hidden from Student Schedule.');
                renderMobile();
              },
            }),
          );
        }

        card.append(row);
        if (pkg.versions.length) {
          card.append(
            el('p', {
              className: 'm-text',
              style: { fontSize: '11px', marginTop: '4px' },
              text: 'Latest Version: v' + pkg.versions[0].v + ' ' + pkg.versions[0].action + ' — ' + pkg.versions[0].summary,
            }),
          );
        }
        body.append(card);
      }
    }

    function submitParentInviteRedemption(rawCode, relationship) {
      const normalized = (rawCode || '').trim().toUpperCase();
      if (!normalized) {
        showToast('Enter an Admin invitation code.');
        return;
      }
      // Reject predictable student codes explicitly
      if (state.students.some((s) => s.code.toUpperCase() === normalized || s.uid.toUpperCase() === normalized)) {
        showToast('Blocked: Student IDs cannot be used as invitation codes.');
        return;
      }
      const inv = state.parentInvitations.find((i) => i.code.toUpperCase() === normalized);
      if (!inv) {
        showToast('Invalid invitation code. Ask Admin to generate a valid code.');
        return;
      }
      if (inv.status === 'REVOKED') {
        showToast('This invitation code was revoked by the Administrator.');
        return;
      }
      if (inv.status === 'REDEEMED') {
        showToast('Duplicate redemption blocked: single-use code already redeemed.');
        return;
      }
      if (Date.now() > inv.expiresAtMs) {
        inv.status = 'EXPIRED';
        showToast('Invitation expired (past 24-hour validity window).');
        renderMobile();
        return;
      }
      // Atomic single-use redemption -> creates PENDING request requiring Admin approval
      inv.status = 'REDEEMED';
      state.parentLinkRequests.unshift({
        id: 'req_' + Date.now(),
        invitationId: inv.id,
        codeHint: inv.codeHint,
        parentUid: state.parentAuth.parentUid,
        parentName: state.parentAuth.parentName,
        verifiedContact: state.parentAuth.contact,
        authMethod: state.parentAuth.method.toUpperCase(),
        studentUid: inv.studentUid,
        studentCode: inv.studentCode,
        studentName: inv.studentName,
        relationship,
        status: 'PENDING',
        requestedAt: nowTimeStr(),
        reviewNotes: '',
      });
      state.auditLogs.unshift({
        time: nowTimeStr(),
        actor: 'Parent (' + state.parentAuth.parentName + ')',
        action: 'LINK_REQUEST_SUBMITTED for ' + inv.studentName + ' (' + relationship + ') via ' + inv.codeHint,
      });
      state.parentAuth.showAddLinkForm = false;
      showToast('Request submitted! Awaiting Admin approval.');
      renderMobile();
    }

    function renderParentLoginScreen(body) {
      const pa = state.parentAuth;
      const nameIn = el('input', {
        className: 'm-input',
        type: 'text',
        placeholder: 'e.g. Rajesh Sharma',
        value: pa.parentName,
      });
      const emailIn = el('input', {
        className: 'm-input',
        type: 'email',
        placeholder: 'parent@example.com',
        value: pa.method === 'email' ? pa.contact : '',
      });
      const passIn = el('input', {
        className: 'm-input',
        type: 'password',
        placeholder: 'Password (min 6 chars)',
      });
      const phoneIn = el('input', {
        className: 'm-input',
        type: 'tel',
        placeholder: '+91 9876543210',
        value: pa.method === 'phone' ? pa.contact : '+91',
      });
      const otpIn = el('input', {
        className: 'm-input m-mono',
        type: 'text',
        placeholder: 'Enter 6-digit OTP (e.g. 123456)',
      });

      const card = el('div', { className: 'm-card' },
        el('p', { className: 'm-kicker', text: 'MED SIGN · PARENT / GUARDIAN ACCESS' }),
        el('h2', { className: 'm-h2', text: 'Parent Login & Registration' }),
        el('p', { className: 'm-text', text: 'Sign in with verified Email, Phone OTP, or Google. Then enter your Administrator single-use invitation code to request student linking.' }),
        el('div', { style: { display: 'flex', gap: '6px', marginTop: '4px' } },
          ...[['email', 'Email'], ['phone', 'Phone OTP'], ['google', 'Google']].map(([m, lbl]) =>
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm ' + (pa.method === m ? '' : 'm-btn-secondary'),
              style: { flex: '1' },
              text: lbl,
              onClick: () => { pa.method = m; pa.otpSent = false; renderMobile(); },
            }),
          ),
        ),
      );

      if (pa.method === 'email') {
        card.append(
          el('div', {}, el('label', { className: 'm-label', text: 'Parent / Guardian Full Name' }), nameIn),
          el('div', {}, el('label', { className: 'm-label', text: 'Verified Email Address' }), emailIn),
          el('div', {}, el('label', { className: 'm-label', text: 'Password' }), passIn),
          el('button', {
            type: 'button',
            className: 'm-btn',
            text: 'Verify Email & Continue to Code Entry',
            onClick: () => {
              const nm = nameIn.value.trim();
              const em = emailIn.value.trim();
              if (nm.length < 2 || !em.includes('@')) {
                showToast('Enter your full name and a valid email address.');
                return;
              }
              pa.loggedIn = true;
              pa.parentUid = 'parent_' + em.replace(/[^a-z0-9]/gi, '_').toLowerCase();
              pa.parentName = nm;
              pa.contact = em;
              pa.contactVerified = true;
              showToast('Verified Email sign-in complete.');
              renderMobile();
            },
          }),
        );
      } else if (pa.method === 'phone') {
        card.append(
          el('div', {}, el('label', { className: 'm-label', text: 'Parent / Guardian Full Name' }), nameIn),
          el('div', {}, el('label', { className: 'm-label', text: 'Mobile Number (with country code)' }), phoneIn),
        );
        if (!pa.otpSent) {
          card.append(
            el('button', {
              type: 'button',
              className: 'm-btn',
              text: 'Send Verification OTP',
              onClick: () => {
                const nm = nameIn.value.trim();
                const ph = phoneIn.value.trim();
                if (nm.length < 2 || ph.length < 10) {
                  showToast('Enter your name and valid phone number.');
                  return;
                }
                pa.parentName = nm;
                pa.contact = ph;
                pa.otpSent = true;
                showToast('SMS OTP sent to ' + ph + ' (enter any 6 digits to verify).');
                renderMobile();
              },
            }),
          );
        } else {
          card.append(
            el('div', {}, el('label', { className: 'm-label', text: '6-Digit SMS OTP' }), otpIn),
            el('button', {
              type: 'button',
              className: 'm-btn',
              text: 'Verify OTP & Sign In',
              onClick: () => {
                if (otpIn.value.trim().length < 6) {
                  showToast('Enter the 6-digit OTP code.');
                  return;
                }
                pa.loggedIn = true;
                pa.parentUid = 'parent_' + pa.contact.replace(/[^0-9]/g, '');
                pa.contactVerified = true;
                showToast('Phone OTP verified!');
                renderMobile();
              },
            }),
          );
        }
      } else {
        card.append(
          el('div', {}, el('label', { className: 'm-label', text: 'Parent / Guardian Full Name' }), nameIn),
          el('button', {
            type: 'button',
            className: 'm-btn',
            text: 'Continue as Parent with Google',
            onClick: () => {
              const nm = nameIn.value.trim() || 'Rajesh Sharma';
              pa.loggedIn = true;
              pa.parentUid = 'parent_google_' + nm.toLowerCase().replace(/[^a-z0-9]/g, '_');
              pa.parentName = nm;
              pa.contact = nm.toLowerCase().replace(/[^a-z0-9]/g, '.') + '@gmail.com';
              pa.contactVerified = true;
              showToast('Signed in with Google (Verified Email).');
              renderMobile();
            },
          }),
        );
      }

      body.append(
        card,
        el('div', { className: 'm-card m-card-tight' },
          el('h3', { className: 'm-h3', text: 'Quick Manual Test Shortcuts' }),
          el('p', { className: 'm-text', text: 'Test either the full Admin Invite -> Parent Redeem -> Admin Approve flow, or jump directly into a pre-approved Parent account.' }),
          el('div', { style: { display: 'flex', flexDirection: 'column', gap: '8px' } },
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-secondary m-btn-sm',
              text: '1. Go to Admin -> Generate Invite Code First',
              onClick: () => {
                state.adminSection = 'parents';
                state.role = 'admin';
                state.tab = 'analytics';
                renderMobile();
              },
            }),
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-secondary m-btn-sm',
              text: '2. Quick Demo Login (Meera Sharma — Approved Mother)',
              onClick: () => {
                pa.loggedIn = true;
                pa.method = 'google';
                pa.parentUid = 'parent_demo_meera';
                pa.parentName = 'Meera Sharma';
                pa.contact = 'meera.sharma@family.com';
                pa.contactVerified = true;
                pa.showAddLinkForm = false;
                showToast('Signed in as pre-approved guardian Meera Sharma.');
                renderMobile();
              },
            }),
          ),
        ),
      );
    }

    function renderRedeemCodeCard(body, headingText) {
      let chosenRel = 'Mother';
      const codeIn = el('input', {
        className: 'm-input m-mono',
        type: 'text',
        placeholder: 'MEDP-XXXX-XXXX-XXXX',
        value: (state.lastGeneratedInviteCode && state.lastGeneratedInviteCode.status === 'ACTIVE')
          ? state.lastGeneratedInviteCode.code
          : '',
      });
      const relRow = el('div', { style: { display: 'flex', gap: '6px', flexWrap: 'wrap' } });
      const relButtons = ['Mother', 'Father', 'Guardian', 'Other'].map((rel) => {
        const b = el('button', {
          type: 'button',
          className: 'm-btn m-btn-sm ' + (chosenRel === rel ? '' : 'm-btn-secondary'),
          text: rel,
          onClick: () => {
            chosenRel = rel;
            relButtons.forEach((btn, idx) => {
              const r = ['Mother', 'Father', 'Guardian', 'Other'][idx];
              btn.className = 'm-btn m-btn-sm ' + (chosenRel === r ? '' : 'm-btn-secondary');
            });
          },
        });
        return b;
      });
      relRow.append(...relButtons);

      body.append(
        el('div', { className: 'm-card m-card-tight' },
          el('h3', { className: 'm-h3', text: headingText }),
          el('p', { className: 'm-text', text: 'Signed in as ' + state.parentAuth.parentName + ' (' + state.parentAuth.contact + ' · Verified).' }),
          el('div', {}, el('label', { className: 'm-label', text: 'Admin Single-Use Invitation Code' }), codeIn),
          el('label', { className: 'm-label', text: 'Relationship to Student' }),
          relRow,
          el('div', { style: { display: 'flex', gap: '8px', marginTop: '6px' } },
            el('button', {
              type: 'button',
              className: 'm-btn',
              style: { flex: '1' },
              text: 'Submit Linking Request',
              onClick: () => submitParentInviteRedemption(codeIn.value, chosenRel),
            }),
          ),
          el('button', {
            type: 'button',
            className: 'm-btn m-btn-secondary m-btn-sm',
            text: 'Need a Code? Open Admin -> Parent Linking',
            onClick: () => {
              state.adminSection = 'parents';
              state.role = 'admin';
              state.tab = 'analytics';
              renderMobile();
            },
          }),
        ),
      );
    }

    function renderParentPortal(body) {
      if (!state.parentAuth.loggedIn) {
        renderParentLoginScreen(body);
        return;
      }

      const myActiveLinks = state.parentLinks.filter(
        (l) => l.parentUid === state.parentAuth.parentUid && l.status === 'ACTIVE',
      );
      const myRequests = state.parentLinkRequests.filter(
        (r) => r.parentUid === state.parentAuth.parentUid,
      );

      // Account bar with Sign Out
      body.append(
        el('div', { className: 'm-card m-card-tight' },
          el('div', { className: 'm-row-between' },
            el('div', {},
              el('p', { className: 'm-kicker', text: 'READ-ONLY GUARDIAN SESSION' }),
              el('strong', { style: { fontSize: '13.5px' }, text: state.parentAuth.parentName + ' · ' + state.parentAuth.contact }),
            ),
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm m-btn-secondary',
              text: 'Sign Out',
              onClick: () => {
                state.parentAuth.loggedIn = false;
                state.parentAuth.otpSent = false;
                state.parentAuth.showAddLinkForm = false;
                showToast('Signed out of Parent account.');
                renderMobile();
              },
            }),
          ),
        ),
      );

      // If no active approved links yet -> show Redeem Invitation Code + Pending Requests status
      if (myActiveLinks.length === 0) {
        const hadRevoked = state.parentLinks.some(
          (l) => l.parentUid === state.parentAuth.parentUid && l.status === 'REVOKED',
        );
        if (hadRevoked) {
          body.append(
            el('div', { className: 'm-card m-card-tight' },
              el('h3', { className: 'm-h3 m-state-danger', text: 'Guardian Access Revoked' }),
              el('p', { className: 'm-text', text: 'Your previous student link was revoked by the Administrator. No student records are accessible.' }),
            ),
          );
        }

        renderRedeemCodeCard(body, 'Link Your Account via Admin Invitation Code');

        if (myRequests.length > 0) {
          const rCard = el('div', { className: 'm-card m-card-tight' },
            el('h3', { className: 'm-h3', text: 'Your Linking Requests' }),
          );
          for (const req of myRequests) {
            rCard.append(
              el('div', { style: { paddingTop: '6px', borderTop: '1px solid var(--m-border)' } },
                el('div', { className: 'm-row-between' },
                  el('strong', { style: { fontSize: '12.5px' }, text: req.studentName + ' (' + req.studentCode + ')' }),
                  el('span', {
                    className: req.status === 'APPROVED' ? 'm-state-ok' : req.status === 'REJECTED' ? 'm-state-danger' : 'm-state-warn',
                    text: req.status,
                  }),
                ),
                el('p', { className: 'm-text', text: req.relationship + ' · Code ' + req.codeHint + ' · ' + req.requestedAt }),
                req.reviewNotes ? el('p', { className: 'm-text', text: 'Admin Note: ' + req.reviewNotes }) : null,
              ),
            );
          }
          if (myRequests.some((r) => r.status === 'PENDING')) {
            rCard.append(
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm',
                style: { marginTop: '6px' },
                text: 'Switch to Admin Role to Approve Request',
                onClick: () => {
                  state.adminSection = 'parents';
                  state.role = 'admin';
                  state.tab = 'analytics';
                  renderMobile();
                },
              }),
            );
          }
          body.append(rCard);
        }
        return;
      }

      // Active approved link(s) found! Support multi-student switcher
      let activeLink = myActiveLinks.find((l) => l.studentUid === state.selectedLinkedStudentUid) || myActiveLinks[0];
      state.selectedLinkedStudentUid = activeLink.studentUid;

      if (state.parentAuth.showAddLinkForm) {
        renderRedeemCodeCard(body, 'Link Another Student (Multi-Student Support)');
      }

      body.append(
        el('div', { className: 'm-card m-card-tight' },
          el('div', { className: 'm-row-between' },
            el('div', {},
              el('p', { className: 'm-kicker', text: 'LINKED STUDENT · STRICT READ-ONLY' }),
              el('h3', { className: 'm-h3', text: activeLink.studentName + ' (' + activeLink.studentCode + ')' }),
              el('p', { className: 'm-text', text: 'Relationship: ' + activeLink.relationship + ' · Approved ' + activeLink.approvedAt }),
            ),
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm m-btn-secondary',
              text: state.parentAuth.showAddLinkForm ? 'Close' : '+ Link Child',
              onClick: () => { state.parentAuth.showAddLinkForm = !state.parentAuth.showAddLinkForm; renderMobile(); },
            }),
          ),
          myActiveLinks.length > 1
            ? el('div', { style: { display: 'flex', gap: '6px', flexWrap: 'wrap', marginTop: '6px' } },
                ...myActiveLinks.map((lnk) =>
                  el('button', {
                    type: 'button',
                    className: 'm-btn m-btn-sm ' + (lnk.studentUid === activeLink.studentUid ? '' : 'm-btn-secondary'),
                    text: lnk.studentName + ' (' + lnk.relationship + ')',
                    onClick: () => { state.selectedLinkedStudentUid = lnk.studentUid; renderMobile(); },
                  }),
                ),
              )
            : null,
        ),
      );

      // Compute real stats safely using existing getTodayStats() & state.topics
      const stats = getTodayStats();
      const todayTopics = state.topics.filter((t) => t.day === 'today');
      const overdueTopics = state.topics.filter((t) => t.day === 'yesterday' && t.status !== 'COMPLETED');
      // STRICT SECURITY: Parents ONLY see PUBLISHED, admin-approved results (never unpublished AI evaluations or drafts)
      const published = state.submissions.filter((s) => s.status === 'PUBLISHED');
      const hiddenUnpublishedCount = state.submissions.filter((s) => s.status !== 'PUBLISHED').length;
      const approvedAvg = published.length
        ? Math.round(published.reduce((a, s) => a + (s.finalMarks / s.maxMarks) * 100, 0) / published.length)
        : null;

      const tomorrowGate = getTomorrowUnlockGate();
      const subTabs = [
        ['overview', 'Dashboard'],
        ['posttest', 'Answer Papers'],
        ['dailyreview', tomorrowGate.readyForParentReview ? 'Daily Review (1)' : 'Daily Review'],
        ['analytics', 'Analytics'],
        ['weekly', 'Reports'],
        ['alerts', 'Alerts'],
        ['chat', 'Admin Chat'],
      ];
      body.append(
        el('div', { style: { display: 'flex', gap: '6px', overflowX: 'auto', paddingBottom: '2px' } },
          ...subTabs.map(([id, label]) =>
            el('button', {
              type: 'button',
              className: 'm-btn m-btn-sm ' + (state.parentSubTab === id ? '' : 'm-btn-secondary'),
              style: { whiteSpace: 'nowrap' },
              text: label,
              onClick: () => { state.parentSubTab = id; renderMobile(); },
            }),
          ),
        ),
      );

      if (state.parentSubTab === 'posttest') {
        renderPostTestReviewPanel(body, true);
        return;
      }

      if (state.parentSubTab === 'overview') {
        if (tomorrowGate.readyForParentReview) {
          body.append(
            el('div', { className: 'm-card m-card-tight', style: { borderColor: 'var(--m-accent)' } },
              el('h3', { className: 'm-h3', text: '★ Daily Satisfaction Review Pending' }),
              el('p', { className: 'm-text', text: activeLink.studentName + ' completed Today’s mandatory topics and submitted the Daily Theory Test. Review today’s actual progress and submit a 1–5★ rating to unlock Tomorrow’s schedule.' }),
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm',
                text: 'Open Daily Review & Rate Now',
                onClick: () => { state.parentSubTab = 'dailyreview'; renderMobile(); },
              }),
            ),
          );
        }
        body.append(
          el('div', { className: 'm-metrics-2' },
            el('div', { className: 'm-stat' },
              el('span', { className: 'm-stat-val', text: stats.completed + '/' + stats.total }),
              el('span', { className: 'm-stat-lbl', text: 'Today Topics (' + stats.pct + '%)' }),
            ),
            el('div', { className: 'm-stat' },
              el('span', { className: 'm-stat-val', text: approvedAvg !== null ? approvedAvg + '%' : '—' }),
              el('span', { className: 'm-stat-lbl', text: 'Published Avg (' + published.length + ')' }),
            ),
          ),
          el('div', { className: 'm-card m-card-tight' },
            el('h3', { className: 'm-h3', text: 'Today’s Academic Schedule (Read-Only)' }),
            ...todayTopics.map((t) =>
              el('div', { className: 'm-row-between', style: { padding: '5px 0', borderBottom: '1px solid var(--m-border)' } },
                el('span', { style: { fontSize: '12.5px' }, text: t.subject + ': ' + t.title }),
                el('span', {
                  className: t.status === 'COMPLETED' ? 'm-state-ok' : 'm-state-warn',
                  text: t.status === 'COMPLETED' ? 'Completed' : t.status === 'IN_PROGRESS' ? 'In Progress' : 'Pending',
                }),
              ),
            ),
          ),
          el('div', { className: 'm-card m-card-tight' },
            el('h3', { className: 'm-h3', text: 'Published Daily Test & Formal Exam Results' }),
            ...published.map((sub) =>
              el('div', { style: { padding: '6px 0', borderBottom: '1px solid var(--m-border)' } },
                el('div', { className: 'm-row-between' },
                  el('div', {},
                    el('div', { style: { fontSize: '12.5px', fontWeight: '600' }, text: sub.title }),
                    el('div', { className: 'm-text', text: (sub.kind === 'DAILY_TEST' ? 'Daily Test' : 'Formal Exam') + ' · Official Published: ' + sub.finalMarks + '/' + sub.maxMarks }),
                  ),
                  el('span', { className: 'm-state-ok', text: 'Published' }),
                ),
                el('button', {
                  type: 'button',
                  className: 'm-btn m-btn-sm m-btn-secondary',
                  style: { marginTop: '4px' },
                  text: 'View Answer Paper & Mistake Analysis',
                  onClick: () => {
                    state.postTestReviewSubId = sub.id;
                    state.postTestReviewTab = 'paper';
                    state.parentSubTab = 'posttest';
                    renderMobile();
                  },
                }),
              ),
            ),
            el('p', {
              className: 'm-text',
              style: { marginTop: '6px' },
              text: 'Security enforced: Unpublished AI evaluations and draft marks (' + hiddenUnpublishedCount + ' pending) are strictly hidden until Admin approval & publication.',
            }),
          ),
        );
      } else if (state.parentSubTab === 'dailyreview') {
        const pubTodayDaily = state.submissions.find((s) => s.kind === 'DAILY_TEST' && s.status === 'PUBLISHED');
        // 1. Actual Today Academic Summary Card
        const summaryCard = el('div', { className: 'm-card m-card-tight' },
          el('p', { className: 'm-kicker', text: 'ACTUAL DAILY ACADEMIC SUMMARY · ' + TODAY_LABEL }),
          el('h3', { className: 'm-h3', text: activeLink.studentName + ' (' + activeLink.studentCode + ')' }),
          el('p', { className: 'm-text', text: 'Mandatory Topics Completed: ' + stats.completed + ' / ' + stats.total + ' (' + stats.pct + '%)' }),
          el('p', { className: 'm-text', text: 'Daily Theory Test: ' + (state.dailyTest.submitted ? 'Submitted at ' + state.dailyTest.submittedAt : 'Not Submitted Yet') }),
          el('p', {
            className: 'm-text',
            text: 'Published Marks: ' + (pubTodayDaily ? pubTodayDaily.finalMarks + ' / ' + pubTodayDaily.maxMarks + ' (Official)' : 'Awaiting Admin publication (unpublished AI drafts hidden)'),
          }),
        );

        if (tomorrowGate.todayReview) {
          const rev = tomorrowGate.todayReview;
          summaryCard.append(
            el('div', { style: { paddingTop: '8px', borderTop: '1px solid var(--m-border)' } },
              el('p', { className: 'm-state-ok', text: 'Today’s Review Submitted (' + rev.starRating + '/5 ★) — Duplicate submissions blocked across all guardians.' }),
              el('p', { className: 'm-text', text: 'Tomorrow’s schedule is UNLOCKED. Only an authorized Admin can apply an audited correction.' }),
            ),
          );
        } else if (tomorrowGate.overrideActive) {
          summaryCard.append(
            el('div', { style: { paddingTop: '8px', borderTop: '1px solid var(--m-border)' } },
              el('p', { className: 'm-state-warn', text: 'Admin Override Active: ' + tomorrowGate.overrideReason }),
            ),
          );
        } else if (!tomorrowGate.topicsDone || !tomorrowGate.testSubmitted) {
          summaryCard.append(
            el('div', { style: { paddingTop: '8px', borderTop: '1px solid var(--m-border)' } },
              el('p', { className: 'm-state-warn', text: 'Awaiting Student Completion: Rating opens once all mandatory topics are completed AND the Daily Theory Test is submitted.' }),
            ),
          );
        } else {
          const starRow = el('div', { style: { display: 'flex', gap: '6px', marginTop: '4px' } });
          for (let s = 1; s <= 5; s++) {
            starRow.append(
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm ' + (state.draftReviewRating >= s ? '' : 'm-btn-secondary'),
                style: { flex: '1', padding: '6px 0' },
                text: s + '★',
                onClick: () => { state.draftReviewRating = s; renderMobile(); },
              }),
            );
          }
          const fbIn = el('textarea', {
            className: 'm-textarea',
            placeholder: 'Optional written feedback on today’s academic progress...',
            value: state.draftReviewFeedback,
            onInput: (ev) => { state.draftReviewFeedback = ev.target.value; },
          });
          fbIn.value = state.draftReviewFeedback;
          summaryCard.append(
            el('div', { style: { paddingTop: '8px', borderTop: '1px solid var(--m-border)', display: 'flex', flexDirection: 'column', gap: '8px' } },
              el('label', { className: 'm-label', text: 'Rate Today’s Academic Satisfaction (1–5 Stars) *' }),
              starRow,
              state.draftReviewRating > 0 && state.draftReviewRating <= state.reviewPolicy.lowRatingThreshold
                ? el('p', { className: 'm-state-danger', style: { fontSize: '12px' }, text: 'Low ratings trigger an Admin alert & review without affecting marks or blocking Tomorrow’s unlock.' })
                : el('p', { className: 'm-text', style: { fontSize: '12px' }, text: 'Your rating never modifies marks or blocks progression; submitting immediately unlocks Tomorrow’s schedule.' }),
              fbIn,
              el('button', {
                type: 'button',
                className: 'm-btn',
                disabled: state.draftReviewRating < 1 || state.draftReviewRating > 5,
                text: 'Submit Review & Unlock Tomorrow',
                onClick: () => {
                  const stars = state.draftReviewRating;
                  if (stars < 1 || stars > 5) return;
                  if (state.parentDailyReviews.some((r) => r.dayKey === 'today')) {
                    showToast('Duplicate review blocked for this student and academic day.');
                    return;
                  }
                  const isLow = stars <= state.reviewPolicy.lowRatingThreshold;
                  state.parentDailyReviews.unshift({
                    id: activeLink.studentUid + '_today',
                    dayKey: 'today',
                    dayLabel: 'Today',
                    studentUid: activeLink.studentUid,
                    studentCode: activeLink.studentCode,
                    studentName: activeLink.studentName,
                    parentUid: state.parentAuth.parentUid,
                    parentName: state.parentAuth.parentName,
                    relationship: activeLink.relationship,
                    starRating: stars,
                    feedback: state.draftReviewFeedback.trim(),
                    submittedAt: 'Today · ' + nowTimeStr(),
                    isLowRating: isLow,
                    adminReviewed: false,
                    adminReviewNote: '',
                    isAdminCorrected: false,
                    originalStarRating: null,
                    correctionReason: '',
                  });
                  state.auditLogs.unshift({
                    time: nowTimeStr(),
                    actor: 'Parent',
                    action: 'PARENT_DAILY_REVIEW_SUBMITTED (' + stars + '/5★) by ' + state.parentAuth.parentName + ' — Tomorrow unlocked.',
                  });
                  if (isLow) {
                    state.auditLogs.unshift({
                      time: nowTimeStr(),
                      actor: 'System',
                      action: 'PARENT_LOW_RATING_ALERT (' + stars + '/5★) flagged for Administrator review.',
                    });
                  }
                  state.draftReviewRating = 0;
                  state.draftReviewFeedback = '';
                  showToast(isLow ? 'Review submitted (' + stars + '/5★). Tomorrow unlocked & Admin alerted!' : 'Review submitted (' + stars + '/5★). Tomorrow’s schedule is now unlocked!');
                  renderMobile();
                },
              }),
            ),
          );
        }
        body.append(summaryCard);

        // 2. Daily Review History
        const histCard = el('div', { className: 'm-card m-card-tight' },
          el('h3', { className: 'm-h3', text: 'Daily Review History (' + state.parentDailyReviews.length + ')' }),
        );
        for (const rev of state.parentDailyReviews) {
          histCard.append(
            el('div', { style: { paddingTop: '8px', borderTop: '1px solid var(--m-border)', display: 'flex', flexDirection: 'column', gap: '3px' } },
              el('div', { className: 'm-row-between' },
                el('strong', { style: { fontSize: '12.5px' }, text: rev.dayLabel + ' · ' + rev.parentName + ' (' + rev.relationship + ')' }),
                el('span', { className: rev.isLowRating ? 'm-state-danger' : 'm-state-ok', text: rev.starRating + ' / 5 ★' }),
              ),
              el('p', { className: 'm-text', text: rev.submittedAt }),
              rev.feedback ? el('p', { className: 'm-text', text: '"' + rev.feedback + '"' }) : null,
              rev.isAdminCorrected
                ? el('p', { className: 'm-state-warn', style: { fontSize: '11.5px' }, text: 'Admin Corrected (Original ' + rev.originalStarRating + '★): ' + rev.correctionReason })
                : null,
            ),
          );
        }
        body.append(histCard);
      } else if (state.parentSubTab === 'analytics') {
        body.append(
          el('div', { className: 'm-metrics-2' },
            el('div', { className: 'm-stat' },
              el('span', { className: 'm-stat-val', text: approvedAvg !== null ? approvedAvg + '%' : '—' }),
              el('span', { className: 'm-stat-lbl', text: 'Official Published Avg' }),
            ),
            el('div', { className: 'm-stat' },
              el('span', { className: 'm-stat-val', text: String(overdueTopics.length) }),
              el('span', { className: 'm-stat-lbl', text: 'Overdue Topics' }),
            ),
          ),
          el('div', { className: 'm-card m-card-tight' },
            el('h3', { className: 'm-h3', text: 'Subject-Wise Progress & Readiness' }),
            ...[
              ['ENT', 84],
              ['Ophthalmology', stats.pct],
              ['Community Medicine (PSM)', 68],
              ['Forensic Medicine (FMT)', 54],
            ].map(([subj, pct]) =>
              el('div', { style: { display: 'flex', flexDirection: 'column', gap: '4px', marginBottom: '6px' } },
                el('div', { className: 'm-row-between' },
                  el('span', { style: { fontSize: '12.5px', fontWeight: '600' }, text: subj }),
                  el('span', { className: 'm-mono', style: { fontSize: '12px' }, text: pct + '%' }),
                ),
                el('div', { className: 'm-progress-track' },
                  el('div', { className: 'm-progress-fill', style: { width: pct + '%' } }),
                ),
              ),
            ),
          ),
        );
      } else if (state.parentSubTab === 'weekly') {
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('h3', { className: 'm-h3', text: 'Weekly & Monthly Academic Reports' }),
            el('p', { className: 'm-text', text: 'Student: ' + activeLink.studentName + ' (' + activeLink.studentCode + ')' }),
            el('p', { className: 'm-text', text: 'Today Completion: ' + stats.completed + '/' + stats.total + ' · Overdue Topics: ' + overdueTopics.length + ' · Official Published Avg: ' + (approvedAvg !== null ? approvedAvg + '%' : 'Pending') }),
            el('p', { className: 'm-text', text: 'Recommended Revision: Prioritize overdue FMT topics and review ENT rubric notes.' }),
            el('button', {
              type: 'button',
              className: 'm-btn',
              text: 'Export Weekly Report',
              onClick: () => {
                const txt = 'MED SIGN Weekly Academic Report\\nStudent: ' + activeLink.studentName + ' (' + activeLink.studentCode + ')\\nToday Completion: ' + stats.completed + '/' + stats.total + '\\nOverdue Topics: ' + overdueTopics.length + '\\nOfficial Published Avg: ' + (approvedAvg !== null ? approvedAvg + '%' : 'Pending');
                const blob = new Blob([txt], { type: 'text/plain;charset=utf-8' });
                const url = URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = url;
                a.download = 'MED_SIGN_Weekly_Report_' + activeLink.studentCode + '.txt';
                a.click();
                URL.revokeObjectURL(url);
                showToast('MED SIGN weekly report exported (Android app exports formatted A4 PDF).');
              },
            }),
          ),
        );
      } else if (state.parentSubTab === 'alerts') {
        const prefItems = [
          ['dailyScheduleCompleted', 'Daily Schedule Completion'],
          ['dailyTestSubmitted', 'Daily Test Submission'],
          ['formalExamCompleted', 'Formal Exam Completion'],
          ['resultsPublished', 'Published Exam Results'],
          ['missedTests', 'Missed Tests & Exams'],
          ['overdueTopics', 'Overdue Academic Topics'],
          ['weeklyReportAvailable', 'Weekly Report Ready'],
        ];
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('h3', { className: 'm-h3', text: 'Academic Notification Preferences' }),
            ...prefItems.map(([key, label]) =>
              el('label', { className: 'm-row-between', style: { padding: '5px 0', cursor: 'pointer' } },
                el('span', { style: { fontSize: '12.5px' }, text: label }),
                el('input', {
                  type: 'checkbox',
                  className: 'm-checkbox',
                  checked: Boolean(state.parentNotificationPrefs[key]),
                  onChange: (ev) => {
                    state.parentNotificationPrefs[key] = ev.target.checked;
                    showToast(label + (ev.target.checked ? ' alerts enabled.' : ' alerts muted.'));
                  },
                }),
              ),
            ),
          ),
        );
      } else {
        const input = el('input', {
          type: 'text',
          className: 'm-input',
          placeholder: 'Write academic concern for Administrator...',
        });
        body.append(
          el('div', { className: 'm-card m-card-tight' },
            el('h3', { className: 'm-h3', text: 'Parent–Administrator Secure Messages' }),
            ...state.parentMessages.map((m) =>
              el('div', {
                style: {
                  padding: '8px 10px',
                  borderRadius: '10px',
                  background: m.sender === 'ADMIN' ? 'var(--m-bg)' : 'var(--m-surface)',
                  border: '1px solid var(--m-border)',
                  marginBottom: '6px',
                },
              },
                el('div', { className: 'm-meta' },
                  el('strong', { text: m.senderName }),
                  el('span', { text: '· ' + m.time }),
                ),
                el('div', { style: { fontSize: '12.5px', marginTop: '3px' }, text: m.body }),
              ),
            ),
            el('div', { style: { display: 'flex', gap: '8px', marginTop: '8px' } },
              input,
              el('button', {
                type: 'button',
                className: 'm-btn m-btn-sm',
                text: 'Send',
                onClick: () => {
                  const val = input.value.trim();
                  if (!val) return;
                  state.parentMessages.push({
                    id: 'pm_' + Date.now(),
                    sender: 'PARENT',
                    senderName: state.parentAuth.parentName + ' (' + activeLink.relationship + ')',
                    time: 'Just now',
                    subject: 'Academic Concern',
                    body: val,
                  });
                  renderMobile();
                  showToast('Message sent to Administrator.');
                },
              }),
            ),
          ),
        );
      }
    }

    function renderMobile() {
      const shell = document.getElementById('phone-shell');
      shell.setAttribute('data-theme', state.theme);

      const titles = {
        home: state.role === 'parent' ? 'Parent / Guardian Portal' : 'MED SIGN Home',
        schedule: 'Daily Schedule',
        dailytest: 'Daily Theory Test',
        formalexam: 'Formal Exam Centre',
        analytics: state.role === 'admin' ? 'MED SIGN Admin Console' : 'Academic Analytics',
      };
      document.getElementById('m-screen-title').textContent =
        state.role === 'parent'
          ? (state.parentAuth.loggedIn ? 'Parent / Guardian Portal' : 'Parent / Guardian Login')
          : (titles[state.tab] || 'MED SIGN');
      document.getElementById('m-role-indicator').textContent =
        state.role === 'admin' ? 'ADMIN · MED SIGN' : state.role === 'parent' ? 'PARENT · READ-ONLY' : 'STUDENT · MED SIGN';
      document.getElementById('m-quick-role-btn').textContent =
        state.role === 'student' ? 'Switch to Parent' : state.role === 'parent' ? 'Switch to Admin' : 'Switch to Student';
      document.getElementById('m-tab5-label').textContent =
        state.role === 'admin' ? 'Admin' : 'Analytics';

      // Hide student bottom navigation bar when in isolated Parent Role
      const bottomNav = document.querySelector('.m-bottomnav');
      if (bottomNav) {
        bottomNav.style.display = state.role === 'parent' ? 'none' : '';
      }

      document.querySelectorAll('.m-nav-btn').forEach((btn) => {
        btn.classList.toggle('active', btn.dataset.tab === state.tab);
      });
      document.querySelectorAll('.top-nav button').forEach((btn) => {
        btn.classList.toggle('active', btn.dataset.jump === state.tab);
      });
      document.querySelectorAll('[data-role]').forEach((btn) => {
        btn.classList.toggle('active', btn.dataset.role === state.role);
      });
      document.getElementById('toggle-theme-btn').textContent =
        state.theme === 'dark' ? 'Light Theme' : 'Dark Theme';

      const body = document.getElementById('m-body');
      body.textContent = '';

      if (state.role === 'parent') {
        renderParentPortal(body);
        return;
      }

      if (state.tab === 'home') renderHome(body);
      else if (state.tab === 'schedule') renderSchedule(body);
      else if (state.tab === 'dailytest') renderDailyTest(body);
      else if (state.tab === 'formalexam') renderFormalExams(body);
      else renderAnalyticsOrAdmin(body);
    }

    function renderQaChecklist() {
      const list = document.getElementById('qa-list');
      list.textContent = '';
      for (const item of QA_SCENARIOS) {
        const li = el('li', { className: 'qa-item' },
          el('div', { className: 'qa-item-top' },
            el('input', {
              type: 'checkbox',
              className: 'm-checkbox',
              checked: Boolean(state.qaChecks[item.id]),
              'aria-label': item.title,
              onChange: (ev) => { state.qaChecks[item.id] = ev.target.checked; },
            }),
            el('div', {},
              el('div', { className: 'qa-item-title', text: item.title }),
              el('div', { className: 'qa-item-desc', text: item.desc }),
            ),
          ),
          el('button', {
            type: 'button',
            className: 'qa-jump',
            text: 'Open Screen in Mobile View',
            onClick: () => {
              setRole(item.jump.role);
              setTab(item.jump.tab);
            },
          }),
        );
        list.append(li);
      }
    }

    function setTab(tab) {
      state.tab = tab;
      renderMobile();
    }

    function setRole(role) {
      state.role = role;
      renderMobile();
    }

    async function loadQbank(subject) {
      if (state.qbankCache[subject]) {
        renderMobile();
        return;
      }
      try {
        const res = await fetch('/api/qbank?subject=' + encodeURIComponent(subject));
        state.qbankCache[subject] = await res.json();
        renderMobile();
      } catch {
        showToast('Could not load Q-Bank asset.');
      }
    }

    async function loadNotes() {
      if (state.notesCache) {
        renderMobile();
        return;
      }
      try {
        const res = await fetch('/api/notes');
        state.notesCache = await res.json();
        renderMobile();
      } catch {
        showToast('Could not load compendium notes.');
      }
    }

    async function hydrateOverview() {
      try {
        const res = await fetch('/api/overview');
        const data = await res.json();
        document.getElementById('fb-project').textContent = (data.firebase && data.firebase.projectId) || 'Not configured';
        document.getElementById('fb-db').textContent = (data.firebase && data.firebase.databaseId) || 'Default';
        const dlBtn = document.getElementById('download-apk');
        if (data.apk && data.apk.available) {
          dlBtn.setAttribute('aria-disabled', 'false');
          dlBtn.textContent = 'Download APK (' + data.apk.sizeMb + ' MB)';
          document.getElementById('apk-size').textContent = data.apk.sizeMb + ' MB';
          document.getElementById('apk-updated').textContent = new Date(data.apk.updatedAt).toLocaleString();
        } else {
          document.getElementById('apk-size').textContent = 'Not built';
          document.getElementById('apk-updated').textContent = 'Pending build';
        }
      } catch {
        document.getElementById('fb-project').textContent = 'Unavailable';
      }
    }

    // Wire static controls
    document.querySelectorAll('.m-nav-btn').forEach((btn) => {
      btn.addEventListener('click', () => setTab(btn.dataset.tab));
    });
    document.querySelectorAll('.top-nav button').forEach((btn) => {
      btn.addEventListener('click', () => setTab(btn.dataset.jump));
    });
    document.querySelectorAll('[data-width]').forEach((btn) => {
      btn.addEventListener('click', () => {
        document.querySelectorAll('[data-width]').forEach((b) => b.classList.remove('active'));
        btn.classList.add('active');
        document.getElementById('phone-shell').style.width = btn.dataset.width + 'px';
      });
    });
    document.querySelectorAll('[data-role]').forEach((btn) => {
      btn.addEventListener('click', () => setRole(btn.dataset.role));
    });
    document.getElementById('m-quick-role-btn').addEventListener('click', () => {
      const next = state.role === 'student' ? 'parent' : state.role === 'parent' ? 'admin' : 'student';
      setRole(next);
    });
    document.getElementById('toggle-theme-btn').addEventListener('click', () => {
      state.theme = state.theme === 'light' ? 'dark' : 'light';
      renderMobile();
    });
    document.getElementById('fullscreen-btn').addEventListener('click', () => {
      document.body.classList.add('fullscreen-mobile');
    });
    document.getElementById('exit-fullscreen-btn').addEventListener('click', () => {
      document.body.classList.remove('fullscreen-mobile');
    });
    document.getElementById('reset-state-btn').addEventListener('click', () => {
      if (state.dailyTest.timerId) clearInterval(state.dailyTest.timerId);
      const qCache = state.qbankCache;
      const nCache = state.notesCache;
      state = createInitialState();
      state.qbankCache = qCache;
      state.notesCache = nCache;
      renderQaChecklist();
      renderMobile();
      showToast('Test state reset.');
    });

    const copyRulesBtn = document.getElementById('copy-rules-btn');
    if (copyRulesBtn) {
      copyRulesBtn.addEventListener('click', async () => {
        const originalLabel = copyRulesBtn.textContent;
        copyRulesBtn.textContent = 'Loading rules…';
        try {
          const res = await fetch('/firestore.rules', { cache: 'no-store' });
          const text = await res.text();
          let copied = false;
          if (navigator.clipboard && navigator.clipboard.writeText) {
            try {
              await navigator.clipboard.writeText(text);
              copied = true;
            } catch {}
          }
          if (!copied) {
            const ta = document.createElement('textarea');
            ta.value = text;
            ta.setAttribute('readonly', '');
            ta.style.position = 'fixed';
            ta.style.left = '-9999px';
            document.body.appendChild(ta);
            ta.select();
            ta.setSelectionRange(0, text.length);
            copied = document.execCommand('copy');
            document.body.removeChild(ta);
          }
          const lines = text.split('\\n').length;
          copyRulesBtn.textContent = copied ? 'Copied all ' + lines + ' lines!' : 'Open Full Copy Page';
          showToast(copied ? 'Copied full firestore.rules (' + lines + ' lines).' : 'Tap Open Full Copy Page to copy.');
          setTimeout(() => { copyRulesBtn.textContent = originalLabel; }, 3500);
        } catch {
          copyRulesBtn.textContent = originalLabel;
          showToast('Could not load firestore.rules.');
        }
      });
    }

    function updateClock() {
      const elClock = document.getElementById('m-clock');
      if (elClock) {
        elClock.textContent = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
      }
    }
    updateClock();
    setInterval(updateClock, 30000);

    renderQaChecklist();
    renderMobile();
    hydrateOverview();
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
    const firebase = readFirebaseMetadata();
    res.writeHead(200, {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
    });
    res.end(
      JSON.stringify({
        app: {
          name: 'MED SIGN',
          packageName: 'com.aistudio.medas.qrmkpt',
        },
        firebase,
        apk: {
          available: apk.available,
          sizeBytes: apk.sizeBytes,
          sizeMb: apk.sizeMb,
          updatedAt: apk.updatedAt,
        },
      }),
    );
    return;
  }

  if (url.pathname === '/api/qbank') {
    const subject = (url.searchParams.get('subject') || 'ent').toLowerCase();
    const data = loadQbankSamples(subject);
    res.writeHead(200, {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
    });
    res.end(JSON.stringify(data));
    return;
  }

  if (url.pathname === '/api/notes') {
    const data = loadNoteSamples();
    res.writeHead(200, {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
    });
    res.end(JSON.stringify(data));
    return;
  }

  if (
    url.pathname === '/download/med-sign-debug.apk' ||
    url.pathname === '/download/med-as-debug.apk' ||
    url.pathname === '/download/app-debug.apk'
  ) {
    const apk = findApk();
    if (!apk.available || !apk.filePath) {
      res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
      res.end('Debug APK not found. Run Gradle assembleDebug first.');
      return;
    }
    res.writeHead(200, {
      'Content-Type': 'application/vnd.android.package-archive',
      'Content-Length': String(apk.sizeBytes),
      'Content-Disposition': 'attachment; filename="med-sign-debug.apk"',
      'Cache-Control': 'no-store',
    });
    fs.createReadStream(apk.filePath).pipe(res);
    return;
  }

  if (url.pathname === '/firestore.rules' || url.pathname === '/download/firestore.rules') {
    if (!fs.existsSync(FIRESTORE_RULES_PATH)) {
      res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
      res.end('firestore.rules not found.');
      return;
    }
    const content = fs.readFileSync(FIRESTORE_RULES_PATH, 'utf8');
    const headers = {
      'Content-Type': 'text/plain; charset=utf-8',
      'Content-Length': String(Buffer.byteLength(content, 'utf8')),
      'Cache-Control': 'no-store',
    };
    if (url.pathname === '/download/firestore.rules' || url.searchParams.get('download') === '1') {
      headers['Content-Disposition'] = 'attachment; filename="firestore.rules"';
    }
    res.writeHead(200, headers);
    res.end(content);
    return;
  }

  if (url.pathname === '/copy-rules') {
    if (!fs.existsSync(FIRESTORE_RULES_PATH)) {
      res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
      res.end('firestore.rules not found.');
      return;
    }
    const content = fs.readFileSync(FIRESTORE_RULES_PATH, 'utf8');
    const lineCount = content.split('\n').length;
    const byteCount = Buffer.byteLength(content, 'utf8');
    const kb = (byteCount / 1024).toFixed(1);
    const escaped = content
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;');
    const copyPage = `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Copy Full firestore.rules — MED SIGN</title>
  <style>
    * { box-sizing: border-box; }
    body {
      margin: 0;
      padding: 16px;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: #0b1220;
      color: #f8fafc;
    }
    .wrap { max-width: 780px; margin: 0 auto; }
    .card {
      background: #131e33;
      border: 1px solid #263654;
      border-radius: 16px;
      padding: 18px;
      margin-bottom: 14px;
    }
    h1 { margin: 0 0 6px; font-size: 20px; }
    .meta { color: #94a3b8; font-size: 13px; margin: 0 0 14px; }
    .btn-row { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 12px; }
    .btn-primary {
      flex: 1 1 220px;
      background: #14b8a6;
      color: #042f2e;
      border: none;
      border-radius: 12px;
      padding: 15px 18px;
      font-size: 16px;
      font-weight: 700;
      cursor: pointer;
    }
    .btn-primary:active { transform: scale(0.98); }
    .btn-sec {
      flex: 1 1 140px;
      background: #1e293b;
      color: #e2e8f0;
      border: 1px solid #334155;
      border-radius: 12px;
      padding: 13px 14px;
      font-size: 14px;
      font-weight: 600;
      cursor: pointer;
      text-decoration: none;
      text-align: center;
    }
    .status {
      min-height: 22px;
      font-size: 14px;
      font-weight: 600;
      color: #5eead4;
      margin: 4px 0 0;
    }
    ol {
      margin: 8px 0 0;
      padding-left: 20px;
      color: #cbd5e1;
      font-size: 14px;
      line-height: 1.55;
    }
    textarea {
      width: 100%;
      height: 54vh;
      background: #090f1c;
      color: #e2e8f0;
      border: 1px solid #263654;
      border-radius: 12px;
      padding: 12px;
      font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
      font-size: 12px;
      line-height: 1.45;
      white-space: pre;
    }
  </style>
</head>
<body>
  <div class="wrap">
    <div class="card">
      <h1>MED SIGN — Full firestore.rules</h1>
      <p class="meta">${lineCount} lines · ${kb} KB (${byteCount.toLocaleString()} bytes) · Ready to paste into Firebase Console</p>
      <div class="btn-row">
        <button id="copyBtn" class="btn-primary" type="button">Copy Full firestore.rules (${lineCount} lines)</button>
        <button id="selectBtn" class="btn-sec" type="button">Select All Text</button>
        <a class="btn-sec" href="/download/firestore.rules">Download File</a>
      </div>
      <div id="status" class="status" role="status" aria-live="polite"></div>
      <ol>
        <li>Tap <strong>Copy Full firestore.rules</strong> above.</li>
        <li>Switch to Firebase Console &rarr; Cloud Firestore &rarr; <strong>Security</strong> tab.</li>
        <li>Tap inside the code editor, select all &amp; delete the old rules, <strong>Paste</strong>, then tap <strong>Publish</strong>.</li>
      </ol>
    </div>
    <textarea id="rulesBox" readonly spellcheck="false">${escaped}</textarea>
  </div>
  <script>
    const box = document.getElementById('rulesBox');
    const status = document.getElementById('status');
    const copyBtn = document.getElementById('copyBtn');
    const selectBtn = document.getElementById('selectBtn');

    async function copyAll() {
      const text = box.value;
      let ok = false;
      if (navigator.clipboard && navigator.clipboard.writeText) {
        try {
          await navigator.clipboard.writeText(text);
          ok = true;
        } catch {}
      }
      if (!ok) {
        box.focus();
        box.select();
        box.setSelectionRange(0, text.length);
        try {
          ok = document.execCommand('copy');
        } catch {}
      }
      if (ok) {
        copyBtn.textContent = 'Copied! (${lineCount} lines in clipboard)';
        status.textContent = 'All ${lineCount} lines (${byteCount.toLocaleString()} bytes) copied! Now paste into Firebase Console -> Security -> Publish.';
      } else {
        box.focus();
        box.select();
        box.setSelectionRange(0, text.length);
        status.textContent = 'Text selected — tap Copy on your phone popup bar.';
      }
    }

    copyBtn.addEventListener('click', copyAll);
    selectBtn.addEventListener('click', () => {
      box.focus();
      box.select();
      box.setSelectionRange(0, box.value.length);
      status.textContent = 'All ${lineCount} lines selected — tap Copy on your phone menu.';
    });
  </script>
</body>
</html>`;
    res.writeHead(200, {
      'Content-Type': 'text/html; charset=utf-8',
      'Cache-Control': 'no-store',
    });
    res.end(copyPage);
    return;
  }

  res.writeHead(200, {
    'Content-Type': 'text/html; charset=utf-8',
    'Cache-Control': 'no-cache',
  });
  res.end(HTML_PAGE);
});

server.listen(PORT, HOST, () => {
  console.log(`MED SIGN mobile test preview server listening on http://${HOST}:${PORT}`);
});

function shutdown() {
  server.close(() => process.exit(0));
}

process.on('SIGINT', shutdown);
process.on('SIGTERM', shutdown);

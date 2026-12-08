// Takes the screenshots used in the prototype video, from the running app.
// Needs the three services up. Resets the Huddle demo data.
// Usage: node video/capture.mjs <output-folder>
import { spawn } from 'node:child_process';
import { mkdirSync, readdirSync, writeFileSync, mkdtempSync } from 'node:fs';
import { homedir, tmpdir } from 'node:os';
import path from 'node:path';

const APP = 'http://localhost:5173';
const OUT = process.argv[2] || 'brag-output/captures';
mkdirSync(OUT, { recursive: true });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

const root = path.join(homedir(), '.cache/hyperframes/chrome/chrome-headless-shell');
const version = readdirSync(root).sort().pop();
const exe = path.join(root, version, 'chrome-headless-shell-win64', 'chrome-headless-shell.exe');
const PORT = 9333;
const chrome = spawn(exe, [
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=${mkdtempSync(path.join(tmpdir(), 'cap-'))}`,
  '--hide-scrollbars',
  'about:blank',
]);

let ws;
let nextId = 0;
const waiting = new Map();
const send = (method, params = {}) =>
  new Promise((resolve, reject) => {
    const id = ++nextId;
    waiting.set(id, { resolve, reject });
    ws.send(JSON.stringify({ id, method, params }));
  });

async function connect() {
  for (let i = 0; i < 50; i++) {
    try {
      const pages = await (await fetch(`http://127.0.0.1:${PORT}/json`)).json();
      const page = pages.find((p) => p.type === 'page');
      ws = new WebSocket(page.webSocketDebuggerUrl);
      await new Promise((r, j) => {
        ws.onopen = r;
        ws.onerror = j;
      });
      ws.onmessage = (e) => {
        const msg = JSON.parse(e.data);
        const w = waiting.get(msg.id);
        if (!w) return;
        waiting.delete(msg.id);
        msg.error ? w.reject(new Error(msg.error.message)) : w.resolve(msg.result);
      };
      return;
    } catch {
      await sleep(200);
    }
  }
  throw new Error('browser did not start');
}

async function js(expression) {
  const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
  if (r.exceptionDetails) throw new Error(r.exceptionDetails.exception?.description || 'script error');
  return r.result.value;
}

const STYLE = `
  section.sticky, section[class*="lg:sticky"] { height: 600px !important; position: static !important; }
  html.cap button.border-dashed { display: none !important; }
  html.cap section[class*="h-[680px]"] form + *, html.cap section[class*="h-[680px]"] .border-t > .flex-wrap { display: none !important; }
`;

async function open(url, wait = 2500) {
  await send('Page.navigate', { url: APP + url });
  for (let i = 0; i < 60 && (await js(`/Loading/.test(document.body?.innerText || 'Loading')`)); i++) await sleep(500);
  await sleep(wait);
  await js(`(() => { const s = document.createElement('style'); s.textContent = ${JSON.stringify(STYLE)}; document.head.append(s); })()`);
  await sleep(300);
}

/** Clicks the first enabled button or link whose text contains `text`. */
async function click(text, wait = 1600) {
  const ok = await js(`(() => {
    const el = [...document.querySelectorAll('button, a')].find((b) => !b.disabled && b.innerText.includes(${JSON.stringify(text)}));
    if (!el) return false;
    el.click();
    return true;
  })()`);
  if (!ok) throw new Error(`no button "${text}"`);
  await sleep(wait);
}

const CHAT = `document.querySelector('section[class*="h-[680px]"]')`;
const FEE = `document.querySelector('.border-orange-200.p-4')`;
const card = (title) =>
  `[...document.querySelectorAll('h2')].find((h) => h.innerText.includes(${JSON.stringify(title)}))?.closest('section, div.rounded-2xl')`;

const sizes = {};
async function shot(name, element) {
  await js(`document.documentElement.classList.add('cap')`);
  await js(`(() => { const f = ${CHAT}?.querySelector('[aria-live]'); if (f) f.scrollTop = f.scrollHeight; window.scrollTo(0, 0); })()`);
  await sleep(250);
  const rect = element
    ? await js(`(() => { const e = ${element}; if (!e) return null; const r = e.getBoundingClientRect();
        return { x: r.x + scrollX, y: r.y + scrollY, width: r.width, height: r.height }; })()`)
    : await js(`({ x: 0, y: 0, width: innerWidth, height: innerHeight })`);
  if (!rect) throw new Error(`nothing to capture for ${name}`);
  const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { ...rect, scale: 1 } });
  writeFileSync(path.join(OUT, `${name}.png`), Buffer.from(data, 'base64'));
  sizes[name] = [Math.round(rect.width), Math.round(rect.height)];
  await js(`document.documentElement.classList.remove('cap')`);
}

try {
  await connect();
  await send('Page.enable');
  await send('Runtime.enable');
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 2, mobile: false });

  await open('/chat');
  await click('Reset', 2500);

  await click('Demo line');
  await click('Demo line', 2500);
  await shot('01-chat-window-opens', CHAT);

  await click('Demo line');
  await click('Paneer', 2000);
  await shot('02-chat-first-join', CHAT);
  await shot('02-fee-alone', FEE);

  await click('Demo line');
  await click('Demo line', 2000);
  await shot('03-chat-second-join', CHAT);
  await shot('03-fee-two', FEE);

  await click('Demo line', 2000);
  await shot('04-chat-pizza-waits', CHAT);
  await shot('04-fee-pizza-waits', FEE);

  await click('Demo line', 2000);
  await shot('05-chat-unlocked', CHAT);
  await shot('05-fee-unlocked', FEE);

  await click('Demo line', 2000);
  await shot('06-chat-third-refused', CHAT);

  await click('Demo line', 2000);
  await click('Demo line', 2000);
  await shot('07-chat-how-much', CHAT);

  await click('Add 4 simulated neighbours', 2500);
  await js(`[...${CHAT}.querySelectorAll('button')].find((b) => b.innerText === 'Mobina').click()`);
  await sleep(800);
  await shot('08-fee-nine', FEE);
  await shot('08-window', card('Gate 2'));

  await click('cutoff', 6000);
  await shot('09-rider-plan', card('Rider plan'));

  await click('Host confirms (dry run)', 3000);
  await shot('10-split-pay', card('Split pay'));
  await click('I paid', 1500);
  await click('Host: confirm receipt', 1500);
  await shot('11-split-pay-confirmed', card('Split pay'));

  await click('volunteers to collect', 2000);
  await click('Rider picks up', 2000);
  await click('15 min late', 2500);
  await click('mark collected', 2500);
  await shot('12-collect-late', card('Collect at the gate'));
  await shot('13-rider-plan-late', card('Rider plan'));

  await click('Show a too-small window', 3000);
  await shot('14-too-small', card('normal delivery'));

  await send('Emulation.setDeviceMetricsOverride', { width: 1600, height: 900, deviceScaleFactor: 2, mobile: false });
  await send('Emulation.setDeviceMetricsOverride', { width: 1600, height: 1500, deviceScaleFactor: 2, mobile: false });
  await open('/mcp', 3500);
  await shot('20-mcp', `[...document.querySelectorAll('div.grid')].filter((g) => /Real Supported/i.test(g.textContent) && /Explicitly Simulated/i.test(g.textContent)).pop()`);
  await send('Emulation.setDeviceMetricsOverride', { width: 1600, height: 900, deviceScaleFactor: 2, mobile: false });

  await open('/ops', 3000);
  await click('4-Student Scenario', 9000);
  await shot('21-ops');
  await click('Inspect', 6000);
  await shot('22-batch');

  writeFileSync(path.join(OUT, 'sizes.json'), JSON.stringify(sizes, null, 2));
  console.log(sizes);
} catch (e) {
  console.error('FAILED:', e.message);
  await shot('failure').catch(() => {});
  process.exitCode = 1;
} finally {
  ws?.close();
  chrome.kill();
}

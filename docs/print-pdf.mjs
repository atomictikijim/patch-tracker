// Print an HTML file to PDF with a "Page N of M" footer.
//
// Chrome's command line cannot set a print footer template, so this drives the same browser over
// its debugging port and calls Page.printToPDF with a footer. That is the only way to get page
// numbers without adding a PDF library. Node 21 and newer have WebSocket built in, so there is
// nothing to install.
//
// Usage: node docs/print-pdf.mjs <input.html> <output.pdf> <chrome.exe>

import { spawn } from 'node:child_process';
import { writeFile } from 'node:fs/promises';
import { pathToFileURL } from 'node:url';

const [, , htmlPath, pdfPath, browser] = process.argv;
if (!htmlPath || !pdfPath || !browser) {
  console.error('usage: node print-pdf.mjs <input.html> <output.pdf> <chrome.exe>');
  process.exit(2);
}

const FOOTER = `
<div style="width:100%;font:8pt 'Segoe UI',system-ui,sans-serif;color:#5a6478;
            text-align:center;padding:0 15mm;">
  Page <span class="pageNumber"></span> of <span class="totalPages"></span>
</div>`;

const sleep = (ms) => new Promise((done) => setTimeout(done, ms));

/** Start Chrome on a free debugging port and return its port. */
async function startBrowser() {
  const child = spawn(
    browser,
    [
      '--headless=new',
      '--disable-gpu',
      '--no-first-run',
      '--no-default-browser-check',
      '--remote-debugging-port=0',
      '--user-data-dir=' + process.env.TEMP + '\\patch-tracker-pdf-' + Date.now(),
      'about:blank',
    ],
    { stdio: ['ignore', 'ignore', 'pipe'] },
  );

  let port = 0;
  child.stderr.setEncoding('utf8');
  child.stderr.on('data', (chunk) => {
    const match = chunk.match(/DevTools listening on ws:\/\/[^:]+:(\d+)\//);
    if (match) port = Number(match[1]);
  });

  for (let waited = 0; waited < 20000 && !port; waited += 200) await sleep(200);
  if (!port) throw new Error('Chrome did not open its debugging port.');
  return { child, port };
}

/** A promise that resolves on the first message whose id matches. */
function send(ws, id, method, params) {
  return new Promise((resolve, reject) => {
    const onMessage = (event) => {
      const message = JSON.parse(event.data);
      if (message.id !== id) return;
      ws.removeEventListener('message', onMessage);
      if (message.error) reject(new Error(method + ': ' + message.error.message));
      else resolve(message.result);
    };
    ws.addEventListener('message', onMessage);
    ws.send(JSON.stringify({ id, method, params }));
  });
}

async function main() {
  const { child, port } = await startBrowser();
  try {
    // A fresh tab for the page, then its own websocket.
    const tab = await fetch(`http://127.0.0.1:${port}/json/new?about:blank`, { method: 'PUT' })
      .then((response) => response.json());

    const ws = new WebSocket(tab.webSocketDebuggerUrl);
    await new Promise((resolve, reject) => {
      ws.addEventListener('open', resolve, { once: true });
      ws.addEventListener('error', reject, { once: true });
    });

    let loaded;
    const loadEvent = new Promise((resolve) => { loaded = resolve; });
    ws.addEventListener('message', (event) => {
      if (JSON.parse(event.data).method === 'Page.loadEventFired') loaded();
    });

    await send(ws, 1, 'Page.enable', {});
    await send(ws, 2, 'Page.navigate', { url: pathToFileURL(htmlPath).href });
    await Promise.race([loadEvent, sleep(30000)]);

    const result = await send(ws, 3, 'Page.printToPDF', {
      printBackground: true,
      displayHeaderFooter: true,
      headerTemplate: '<div style="font-size:0"></div>',
      footerTemplate: FOOTER,
      generateDocumentOutline: true,  // headings become bookmarks, with the page they start on
      preferCSSPageSize: true,   // keeps the stylesheet's A4 size and margins
      paperWidth: 8.27,
      paperHeight: 11.69,
      marginTop: 0.63,           // 16 mm, matching the stylesheet, if it is not used
      marginBottom: 0.63,
      marginLeft: 0.59,          // 15 mm
      marginRight: 0.59,
    });

    await writeFile(pdfPath, Buffer.from(result.data, 'base64'));
    ws.close();
  } finally {
    child.kill();
  }
}

main().catch((error) => {
  console.error(error.message);
  process.exit(1);
});

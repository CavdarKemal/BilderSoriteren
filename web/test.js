const { chromium } = require('playwright');
const http = require('http'), fs = require('fs'), path = require('path'), assert = require('assert');
const WEB = __dirname;
(async () => {
  const server = http.createServer((q, r) => { const f = path.join(WEB, path.basename(q.url.split('?')[0]) || 'index.html');
    fs.readFile(f, (e, d) => { r.writeHead(e ? 404 : 200, { 'content-type': f.endsWith('.html') ? 'text/html; charset=utf-8' : 'image/jpeg' }); r.end(d); }); }).listen(8765);
  const browser = await chromium.launch(); const context = await browser.newContext(); const page = await context.newPage();
  const errors = []; page.on('pageerror', e => errors.push(e.message)); page.on('console', m => m.type() === 'error' && errors.push(m.text()));
  page.on('dialog', d => d.accept(d.type() === 'prompt' ? 'Web 1.0' : undefined));
  await page.goto('http://localhost:8765/index.html');
  // Testordner im privaten Browserspeicher (OPFS): echte Handles, nur selbst erzeugte Inhalte
  const setup = () => page.evaluate(async () => {
    const top = await navigator.storage.getDirectory();
    for await (const n of top.keys()) await top.removeEntry(n, { recursive: true });
    const put = async (p, text) => { const parts = p.split('/'); let d = top; for (const x of parts.slice(0, -1)) d = await d.getDirectoryHandle(x, { create: true });
      const w = await (await d.getFileHandle(parts.at(-1), { create: true })).createWritable(); await w.write(text); await w.close(); };
    await put('q1/anna_1.png', 'eins'); await put('q1/anna_2.png', 'zwei'); await put('q1/film.mp4', 'video'); await put('q1/.nomedia', '');
    await put('q2/anna_1.png', 'eins'); await put('q2/anna_2.png', 'ANDERS'); await put('q2/x/tief.png', 'tief'); await put('q2/notiz', 'n');
    await top.getDirectoryHandle('ziel', { create: true });
    window.pickQueue = [];
    window.showDirectoryPicker = async () => top.getDirectoryHandle(window.pickQueue.shift());
    FileSystemHandle.prototype.requestPermission ||= async () => 'granted';
  });
  const tree = () => page.evaluate(async () => { const out = []; const walk = async (d, p) => { for await (const [n, h] of d.entries()) h.kind === 'file' ? out.push(p + n + '=' + await (await h.getFile()).text()) : await walk(h, p + n + '/'); };
    await walk(await navigator.storage.getDirectory(), ''); return out.sort(); });
  const idle = () => page.waitForFunction(() => document.querySelector('#busy').hidden);
  const ok = () => page.click('#ask button[value=ok]');
  const mockAgain = () => page.evaluate(async () => { const top = await navigator.storage.getDirectory(); window.pickQueue = []; window.showDirectoryPicker = async () => top.getDirectoryHandle(window.pickQueue.shift()); FileSystemHandle.prototype.requestPermission = async () => 'granted'; });

  await setup(); const before = await tree();
  // Zusammenführen
  await page.click('#cardMerge');
  for (const [i, n] of ['q1', 'q2', 'ziel'].entries()) { await page.evaluate(n => pickQueue.push(n), n); await page.click(`#merge [data-pick="${i}"]`); }
  await page.click('#mergeGo'); await page.waitForSelector('#ask[open]');
  const preview = await page.textContent('#ask p'); assert.match(preview, /verschoben: 6/); assert.match(preview, /Inhalt\): 1\n/); assert.match(preview, /gelöscht: 1/);
  assert.deepStrictEqual(await tree(), before, 'Vorschau ändert nichts');
  await ok(); await page.waitForFunction(() => /gewählte Ordner/.test(document.querySelector('#msg').textContent)); await idle();
  assert.deepStrictEqual(await tree(), ['q1/.nomedia=', 'ziel/Merged/anna_1.png=eins', 'ziel/Merged/anna_2 (2).png=ANDERS', 'ziel/Merged/anna_2.png=zwei', 'ziel/Merged/film.mp4=video', 'ziel/Merged/notiz=n', 'ziel/Merged/x/tief.png=tief']);
  console.log('Zusammenführen ok');
  // Rückgängig nach Neuladen der Seite
  await page.reload(); await mockAgain();
  await page.waitForFunction(() => !document.querySelector('#undo').disabled);
  await page.click('#undo'); await page.waitForSelector('#ask[open]'); await ok();
  await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.deepStrictEqual(await tree(), before); console.log('Rückgängig nach Neuladen ok:', await page.textContent('#msg span'));

  // Vergleichen, überzählige verschieben, zurück
  await page.evaluate(() => pickQueue.push('q1')); await page.click('#cardCompare'); await idle();
  await page.evaluate(() => pickQueue.push('q2')); await page.click('text=Mit zweitem Ordner vergleichen'); await page.waitForSelector('text=1 überzählige verschieben');
  await page.click('text=1 überzählige verschieben'); await page.waitForSelector('#ask[open]'); await ok();
  await page.waitForFunction(() => /verschoben\./.test(document.querySelector('#msg').textContent)); await idle();
  assert.ok((await tree()).includes('q2/_Duplikate/anna_1.png=eins')); await page.screenshot({ path: path.join(require('os').tmpdir(), 'dups.png') });
  await page.click('#undo'); await ok(); await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.deepStrictEqual(await tree(), before); console.log('Vergleich ok');

  // Gruppen verschieben und zurück
  await page.evaluate(() => pickQueue.push('q1')); await page.click('#open2'); await idle();
  await page.click('#navGroups'); await page.click('#moveAll'); await ok(); await page.waitForFunction(() => /verschoben\./.test(document.querySelector('#msg').textContent)); await idle();
  assert.ok((await tree()).includes('q1/Anna/anna_1.png=eins'), JSON.stringify(await tree())); await page.screenshot({ path: path.join(require('os').tmpdir(), 'groups.png') });
  await page.click('#undo'); await ok(); await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.deepStrictEqual(await tree(), before); console.log('Gruppen ok');

  // Kopierweg ohne move(): gleiches Ergebnis
  await page.evaluate(() => { FileSystemFileHandle.prototype.move = undefined; });
  await page.click('#moveAll'); await ok(); await page.waitForFunction(() => /verschoben\./.test(document.querySelector('#msg').textContent)); await idle();
  assert.ok((await tree()).includes('q1/Anna/anna_2.png=zwei'));
  await page.click('#undo'); await ok(); await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.deepStrictEqual(await tree(), before); console.log('Kopierweg ok');

  // Wünsche
  await page.click('#navWishes'); await page.fill('#wishText', 'Bitte <b>Videos</b> & Töne'); await page.click('#wishSave');
  assert.match(await page.textContent('#wishFilter'), /Offen \(1\)/); assert.match(await page.textContent('#wishList'), /<b>Videos<\/b> & Töne/);
  await page.screenshot({ path: path.join(require('os').tmpdir(), 'wishes.png') }); await page.click('#wishes [data-close]');
  await page.click('#navStart'); await page.screenshot({ path: path.join(require('os').tmpdir(), 'start.png') });
  assert.deepStrictEqual(errors, []); console.log('Alles ok');
  await browser.close(); server.close();
})().catch(e => { console.error(e); process.exit(1); });

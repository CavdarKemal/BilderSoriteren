const { chromium } = require('playwright');
const http = require('http'), fs = require('fs'), path = require('path'), assert = require('assert');
const WEB = __dirname;
(async () => {
  const server = http.createServer((q, r) => { const f = path.join(WEB, path.basename(q.url.split('?')[0]) || 'index.html');
    fs.readFile(f, (e, d) => { r.writeHead(e ? 404 : 200, { 'content-type': f.endsWith('.html') ? 'text/html; charset=utf-8' : 'image/jpeg' }); r.end(d); }); }).listen(0);
  const browser = await chromium.launch(); const context = await browser.newContext(); const page = await context.newPage();
  const errors = []; page.on('pageerror', e => errors.push(e.message)); page.on('console', m => m.type() === 'error' && errors.push(m.text()));
  page.on('dialog', d => d.accept(d.type() === 'prompt' ? 'Web 1.0' : undefined));
  await page.goto(`http://localhost:${server.address().port}/index.html`);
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
  const inMenu = async id => { await page.click('#menueKnopf'); await page.click(id); };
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
  await inMenu('#undo'); await page.waitForSelector('#ask[open]'); await ok();
  await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.deepStrictEqual(await tree(), before); console.log('Rückgängig nach Neuladen ok:', await page.textContent('#msg span'));

  // Vergleichen, überzählige verschieben, zurück
  await page.evaluate(() => pickQueue.push('q1')); await page.click('#cardCompare'); await idle();
  await page.evaluate(() => pickQueue.push('q2')); await page.click('text=Mit zweitem Ordner vergleichen'); await page.waitForSelector('text=1 überzählige verschieben');
  await page.click('text=1 überzählige verschieben'); await page.waitForSelector('#ask[open]'); await ok();
  await page.waitForFunction(() => /verschoben\./.test(document.querySelector('#msg').textContent)); await idle();
  assert.ok((await tree()).includes('q2/_Duplikate/anna_1.png=eins')); await page.screenshot({ path: path.join(require('os').tmpdir(), 'dups.png') });
  await inMenu('#undo'); await ok(); await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.deepStrictEqual(await tree(), before); console.log('Vergleich ok');

  // Gruppen verschieben und zurück
  await page.evaluate(() => pickQueue.push('q1')); await page.click('#open2'); await idle();
  await inMenu('#navGroups'); await page.click('#moveAll'); await ok(); await page.waitForFunction(() => /verschoben\./.test(document.querySelector('#msg').textContent)); await idle();
  assert.ok((await tree()).includes('q1/Anna/anna_1.png=eins'), JSON.stringify(await tree())); await page.screenshot({ path: path.join(require('os').tmpdir(), 'groups.png') });
  await inMenu('#undo'); await ok(); await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.deepStrictEqual(await tree(), before); console.log('Gruppen ok');

  // Kopierweg ohne move(): gleiches Ergebnis
  await page.evaluate(() => { FileSystemFileHandle.prototype.move = undefined; });
  await page.click('#moveAll'); await ok(); await page.waitForFunction(() => /verschoben\./.test(document.querySelector('#msg').textContent)); await idle();
  assert.ok((await tree()).includes('q1/Anna/anna_2.png=zwei'));
  await inMenu('#undo'); await ok(); await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.deepStrictEqual(await tree(), before); console.log('Kopierweg ok');

  // Ähnliche Bilder: verkleinerte Fassung wird gefunden, nichts ist vorab markiert
  await page.evaluate(async () => {
    const top = await navigator.storage.getDirectory(), d = await top.getDirectoryHandle('foto', { create: true });
    for (const [name, size, hue] of [['gross.png', 600, 0], ['klein.png', 200, 0], ['anders.png', 600, 1]]) {
      const c = new OffscreenCanvas(size, size), g = c.getContext('2d');
      g.fillStyle = hue ? '#123a8a' : '#d8c090'; g.fillRect(0, 0, size, size);
      for (let i = 0; i < 9; i++) { g.fillStyle = `hsl(${(i * 47 + hue * 180) % 360} 70% ${30 + i * 6}%)`;
        g.beginPath(); g.arc(size * ((i * (hue ? .23 : .37)) % 1), size * ((i * (hue ? .61 : .53)) % 1), size * .14, 0, 7); g.fill(); }
      const w = await (await d.getFileHandle(name, { create: true })).createWritable(); await w.write(await c.convertToBlob()); await w.close();
    }
    pickQueue.push('foto');
  });
  await page.click('#open2'); await idle(); await inMenu('#navDups');
  await page.fill('#likeness', '90'); await page.dispatchEvent('#likeness', 'change');
  await page.click('text=In diesem Ordner suchen'); await page.waitForSelector('text=2 ähnliche Bilder'); await idle();
  assert.strictEqual(await page.locator('text=überzählige verschieben').count(), 0, 'nichts vorab markiert');
  await page.locator('.keep').nth(1).click(); await page.waitForSelector('text=1 überzählige verschieben');
  await page.locator('.keep').nth(0).click(); assert.match(await page.textContent('#msg'), /Ein Bild muss bleiben/);
  console.log('Ähnlich ok');

  // Bildwerkzeuge: drehen und verkleinern speichert eine Kopie, Löschen geht in den Papierkorb, alles zurückholbar
  await inMenu('#navGroups'); await page.click('#groups button'); await page.click('.pic[title="gross.png"]');
  await page.click('#turnR'); await page.selectOption('#size', '50'); await page.click('#saveCopy'); await page.waitForSelector('text=Gespeichert als gross (bearbeitet).png');
  const names = () => page.evaluate(async () => { const top = await navigator.storage.getDirectory(), out = [];
    const walk = async (d, p) => { for await (const [n, h] of d.entries()) h.kind === 'file' ? out.push(p + n) : await walk(h, p + n + '/'); };
    await walk(await top.getDirectoryHandle('foto'), ''); return out.sort(); });
  assert.ok((await names()).includes('gross (bearbeitet).png') && (await names()).includes('gross.png'));
  await page.click('#cut'); await page.screenshot({ path: path.join(require('os').tmpdir(), 'viewer.png') }); await page.click('#discard');
  await page.click('#delOne'); await page.waitForFunction(() => /Rückgängig/.test(document.querySelector('#bigmsg').textContent)); await idle();
  assert.ok((await names()).some(n => n.startsWith('_Papierkorb/')), String(await names()));
  await page.click('#bigx'); await inMenu('#undo'); await ok(); await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.ok(!(await names()).some(n => n.startsWith('_Papierkorb/')));
  await page.evaluate(() => pickQueue.push('ziel')); await page.click('.pic[title="klein.png"]'); await page.click('#moveOne');
  await page.waitForFunction(() => /Rückgängig/.test(document.querySelector('#bigmsg').textContent)); await idle();
  assert.ok(!(await names()).includes('klein.png'));
  await page.click('#bigx'); await inMenu('#undo'); await ok(); await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.ok((await names()).includes('klein.png'));
  console.log('Bildwerkzeuge ok');

  // Über: Anleitung und Weitere Apps nebeneinander
  await inMenu('#navAbout'); const [h, w] = [await page.locator('#toHelp').boundingBox(), await page.locator('#toApps').boundingBox()];
  assert.strictEqual(Math.round(h.y), Math.round(w.y)); await page.click('#toApps'); await page.click('#toHelp');
  assert.ok(await page.isVisible('#help') && !await page.isVisible('#about')); await page.click('#help [data-close]');

  // Versteckte Ordner: nur mit Schalter eingelesen
  await page.evaluate(async () => { const top = await navigator.storage.getDirectory(), d = await top.getDirectoryHandle('punkt', { create: true });
    for (const [dir, name] of [[d, 'offen.png'], [await d.getDirectoryHandle('.geheim', { create: true }), 'drin.png']]) {
      const w = await (await dir.getFileHandle(name, { create: true })).createWritable(); await w.write(name); await w.close(); }
    pickQueue.push('punkt'); });
  const found = want => page.waitForFunction(w => !busy && entries.map(e => e.name).sort().join() === w, want, { timeout: 10000 });
  await page.check('#sub'); await idle(); await page.click('#open2'); await found('offen.png');
  await page.check('#dots'); await found('drin.png,offen.png');
  await page.uncheck('#dots'); await found('offen.png'); console.log('Versteckte Ordner ok');

  // Suchen, Filtern, Sortieren: nur das Gefundene wird gezeigt und verschoben
  await page.evaluate(async () => { const top = await navigator.storage.getDirectory(), d = await top.getDirectoryHandle('such', { create: true });
    for (const [name, text] of [['anna_1.png', 'a'], ['anna_2.png', 'bbbbbb'], ['berta_1.jpg', 'cc'], ['berta_2.jpg', 'dd']]) { const w = await (await d.getFileHandle(name, { create: true })).createWritable(); await w.write(text); await w.close(); }
    pickQueue.push('such'); });
  await page.click('#open2'); await page.waitForFunction(() => !busy && entries.length === 4);
  const tiles = () => page.$$eval('#main .tile .pic', l => l.map(x => x.title).join());
  await page.click('#groups button >> nth=0');
  await page.fill('#search', 'BERTA'); assert.strictEqual(await tiles(), 'berta_1.jpg,berta_2.jpg');
  assert.strictEqual(await page.textContent('#moveAll'), '2 gefundene in Gruppenordner verschieben');
  assert.match(await page.textContent('#foundText'), /2 von 4/);
  await page.click('#showAll'); assert.strictEqual(await page.inputValue('#search'), '');
  await page.selectOption('#type', '2'); assert.strictEqual(await tiles(), 'anna_1.png,anna_2.png'); await page.selectOption('#type', '0');
  await page.selectOption('#order', '2'); await page.click('#dir'); assert.strictEqual(await page.textContent('#dir'), '↓ größte'); await page.waitForFunction(() => document.querySelector('#main .tile .pic').title === 'anna_2.png');
  await page.click('#dir'); await page.selectOption('#order', '0'); assert.strictEqual(await page.textContent('#dir'), '↑ A–Z');
  await page.fill('#search', 'anna_2'); await page.click('#moveAll'); await page.waitForSelector('#ask[open]');
  assert.match(await page.textContent('#ask p'), /Nur die gefundenen/); await ok(); await page.waitForFunction(() => /verschoben\./.test(document.querySelector('#msg').textContent)); await idle();
  const left = await page.evaluate(async () => { const d = await (await navigator.storage.getDirectory()).getDirectoryHandle('such'), out = []; for await (const [n] of d.entries()) out.push(n); return out.sort().join(); });
  assert.strictEqual(left, 'Anna,anna_1.png,berta_1.jpg,berta_2.jpg');
  // Zeitraum zum ersten Mal gewählt: das Datum wird erst gelesen, die Auswahl bleibt
  await page.click('#showAll'); await page.evaluate(() => { entries.forEach(e => delete e.mod); entries.find(e => !e.trashed).sel = true; render(); });
  await page.selectOption('#period', '1'); await page.waitForFunction(() => entries.every(e => e.mod !== undefined));
  assert.strictEqual(await page.evaluate(() => live().filter(e => e.sel).length), 1); await page.selectOption('#period', '0'); await page.click('#unsel');
  await inMenu('#undo'); await ok(); await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle(); console.log('Suchen ok');

  // Gefundenes kopieren und löschen; die letzten Suchen werden gemerkt
  const files = dir => page.evaluate(async dir => { const d = await (await navigator.storage.getDirectory()).getDirectoryHandle(dir), out = []; for await (const [n, h] of d.entries()) if (h.kind === 'file') out.push(n); return out.sort().join(); }, dir);
  await page.fill('#search', 'berta'); await page.press('#search', 'Enter');
  assert.strictEqual(await tiles(), 'berta_1.jpg,berta_2.jpg');
  await page.getByRole('button', { name: 'Alle auswählen' }).click();
  await page.evaluate(async () => { await (await navigator.storage.getDirectory()).getDirectoryHandle('kopie', { create: true }); pickQueue.push('kopie'); });
  await page.click('#copySel'); await ok(); await page.waitForFunction(() => /2 Bilder kopiert/.test(document.querySelector('#msg').textContent)); await idle();
  assert.strictEqual(await files('kopie'), 'berta_1.jpg,berta_2.jpg'); assert.strictEqual(await files('such'), 'anna_1.png,anna_2.png,berta_1.jpg,berta_2.jpg');
  await page.getByRole('button', { name: 'Alle auswählen' }).click();
  await page.click('#deleteSel'); await ok(); await page.waitForFunction(() => /verschoben\./.test(document.querySelector('#msg').textContent)); await idle();
  assert.strictEqual(await files('such'), 'anna_1.png,anna_2.png');
  await inMenu('#undo'); await ok(); await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.strictEqual(await files('such'), 'anna_1.png,anna_2.png,berta_1.jpg,berta_2.jpg');
  await page.click('#showAll'); await page.selectOption('#recent', { label: '„berta“' });
  assert.strictEqual(await page.inputValue('#search'), 'berta'); assert.strictEqual(await tiles(), 'berta_1.jpg,berta_2.jpg');
  await page.click('#showAll'); console.log('Kopieren, Löschen, Verlauf ok');

  // Nach Aussehen zuordnen: nur Vorschlag; Neu einlesen behält die Zuordnung
  await page.evaluate(async () => { const top = await navigator.storage.getDirectory(), d = await top.getDirectoryHandle('aussehen', { create: true });
    for (const [name, color] of [['Anna_Schmidt_1.png', '#f00'], ['Anna_Schmidt_2.png', '#f00'], ['IMG_1.png', '#f90000'], ['IMG_2.png', '#0f0'], ['IMG_3.png', '#00f900'], ['IMG_4.png', '#00f']]) {
      const c = new OffscreenCanvas(40, 40), g = c.getContext('2d'); g.fillStyle = color; g.fillRect(0, 0, 40, 40);
      const w = await (await d.getFileHandle(name, { create: true })).createWritable(); await w.write(await c.convertToBlob()); await w.close(); }
    pickQueue.push('aussehen'); });
  await page.click('#open2'); await page.waitForFunction(() => !busy && entries.length === 6);
  await page.getByRole('button', { name: 'Nach Aussehen zuordnen' }).click(); await page.click('#alikesearch'); await page.waitForSelector('#alikeok:visible');
  assert.strictEqual(await page.$$eval('#alikelist label', l => l.map(x => x.textContent.trim()).join('|')), 'Zu „Anna Schmidt“: 1 Bild|Neue Gruppe „Ähnlich 1“: 2 Bilder');
  assert.strictEqual(await page.evaluate(() => live().filter(e => !e.group).length), 4);
  await page.click('#alikeok'); assert.strictEqual(await page.evaluate(() => live().filter(e => !e.group).length), 1);
  await page.click('#refresh'); await page.waitForFunction(() => !busy && entries.length === 6);
  assert.strictEqual(await page.evaluate(() => live().filter(e => e.group === 'Ähnlich 1').length), 2); console.log('Aussehen und Neu einlesen ok');

  // Einsortieren: Unterordner eine Ebene höher, gleiche Namen umbenennen, Rückgängig
  await page.evaluate(async () => { const top = await navigator.storage.getDirectory(), muse = await top.getDirectoryHandle('muse', { create: true });
    const put = async (p, text) => { const parts = p.split('/'); let d = muse; for (const x of parts.slice(0, -1)) d = await d.getDirectoryHandle(x, { create: true });
      const w = await (await d.getFileHandle(parts.at(-1), { create: true })).createWritable(); await w.write(text); await w.close(); };
    await put('brautfotos/anna/a.png', 'eins'); await put('brautfotos/berta/b.png', 'zwei'); await put('brautfotos/bleibt.png', 'x'); await put('Anna/a.png', 'eins');
    pickQueue.push('muse'); });
  const muse = async () => (await tree()).filter(x => x.startsWith('muse/'));
  const dirs = () => page.evaluate(async () => { const out = []; const walk = async (d, p) => { for await (const [n, h] of d.entries()) if (h.kind === 'directory') { out.push(p + n); await walk(h, p + n + '/'); } };
    await walk(await (await navigator.storage.getDirectory()).getDirectoryHandle('muse'), ''); return out.sort().join(); });
  const dirsBefore = await dirs();
  const museBefore = await muse();
  await page.click('#navStart'); await page.click('#cardSort'); await page.waitForSelector('#sortin[open]');
  assert.strictEqual(await page.$$eval('#sortlist label', l => l.map(x => x.textContent.trim()).join('|')), 'anna → Anna (vorhanden): 1 Bild|berta → berta (neu): 1 Bild');
  await page.click('#sortgo'); await page.waitForFunction(() => /einsortiert/.test(document.querySelector('#msg').textContent)); await idle();
  assert.deepStrictEqual(await muse(), ['muse/Anna/a (2).png=eins', 'muse/Anna/a.png=eins', 'muse/berta/b.png=zwei', 'muse/brautfotos/bleibt.png=x']);
  assert.strictEqual(await dirs(), 'Anna,berta,brautfotos');
  await inMenu('#undo'); await ok(); await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.deepStrictEqual(await muse(), museBefore); assert.strictEqual(await dirs(), dirsBefore); console.log('Einsortieren ok');

  // Neue Bilder einordnen: Name oder Aussehen, doppelte Quelle löschen, Rückgängig
  await page.evaluate(async () => { const top = await navigator.storage.getDirectory(), m = await top.getDirectoryHandle('neu', { create: true });
    const put = async (p, color) => { const parts = p.split('/'); let d = m; for (const x of parts.slice(0, -1)) d = await d.getDirectoryHandle(x, { create: true });
      const c = new OffscreenCanvas(40, 40), g = c.getContext('2d'); g.fillStyle = color; g.fillRect(0, 0, 40, 40);
      const w = await (await d.getFileHandle(parts.at(-1), { create: true })).createWritable(); await w.write(await c.convertToBlob()); await w.close(); };
    await put('anna/x-anna-1.png', '#f00'); await put('berta/berta_1.png', '#00f'); await put('eingang/berta_1.png', '#00f'); await put('eingang/IMG_5.png', '#f90000'); await put('y-anna-2.png', '#0f0'); await put('rest.png', '#fff');
    pickQueue.push('neu'); });
  const neu = async () => page.evaluate(async () => { const out = []; const walk = async (d, p) => { for await (const [n, h] of d.entries()) h.kind === 'file' ? out.push(p + n) : await walk(h, p + n + '/'); }; await walk(await (await navigator.storage.getDirectory()).getDirectoryHandle('neu'), ''); return out.sort().join(); });
  const neuBefore = await neu();
  await page.click('#navStart'); await page.click('#cardArrange'); await page.waitForSelector('#arrange[open]');
  assert.deepStrictEqual(await page.$$eval('#arrfolders input', l => l.map(x => x.checked)), [true, true, false]);
  await page.click('#arrsearch'); await page.waitForSelector('#arrgo:visible');
  assert.strictEqual(await page.$$eval('#arrlist figcaption', l => l.map(x => x.textContent).sort().join()), 'Aussehen,Name,doppelt');
  await page.click('#arrgo'); await page.waitForFunction(() => /einsortiert/.test(document.querySelector('#msg').textContent)); await idle();
  assert.strictEqual(await neu(), 'anna/IMG_5.png,anna/x-anna-1.png,anna/y-anna-2.png,berta/berta_1.png,rest.png');
  await inMenu('#undo'); await ok(); await page.waitForFunction(() => /zurückgeholt/.test(document.querySelector('#msg').textContent)); await idle();
  assert.strictEqual(await neu(), neuBefore); console.log('Einordnen ok');

  // Aussehen bleibt nach Neuladen
  await page.click('#navSettings'); await page.click('#looks >> text=Blau'); await page.click('#sizes >> text=Sehr groß'); await page.screenshot({ path: path.join(require('os').tmpdir(), 'blau.png') });
  await page.click('#settings [data-close]'); await page.reload(); await mockAgain();
  assert.strictEqual(await page.getAttribute('html', 'data-look'), '2');
  assert.strictEqual(await page.evaluate(() => document.documentElement.style.zoom), '1.3');
  await page.click('#navSettings'); await page.screenshot({ path: path.join(require('os').tmpdir(), 'gross.png') }); await page.click('#settings [data-close]');

  // Wünsche: ein Klick sendet (Server hier nachgestellt), ohne Netz bleibt er vorgemerkt
  const sent = [];
  await context.route('https://bildersortierer-wunsch.kemal-a67.workers.dev/**', r => r.abort());
  await page.evaluate(() => localStorage.setItem('bs-kennwort', 'test'));
  await inMenu('#navWishes'); await page.fill('#wishText', 'Bitte <b>Videos</b> & Töne'); await page.click('#wishSave');
  await page.waitForSelector('text=Der Wunsch bleibt vorgemerkt'); 
  assert.match(await page.textContent('#wishFilter'), /Offen \(1\)/); assert.match(await page.textContent('#wishList'), /<b>Videos<\/b> & Töne/);
  await context.unroute('https://bildersortierer-wunsch.kemal-a67.workers.dev/**');
  await context.route('https://bildersortierer-wunsch.kemal-a67.workers.dev/**', r => { if (r.request().method() === 'POST') sent.push(r.request().postDataJSON());
    r.fulfill({ status: 200, headers: { 'access-control-allow-origin': '*', 'access-control-allow-headers': '*' }, contentType: 'application/json', body: '{"ok":true,"number":5}' }); });
  await page.click('text=✉️ Senden >> nth=-1'); await page.waitForSelector('text=gesendet');
  assert.strictEqual(sent.length, 1); assert.strictEqual(sent[0].platform, 'Web');
  errors.splice(0, errors.length, ...errors.filter(e => !/ERR_FAILED/.test(e)));
  await page.screenshot({ path: path.join(require('os').tmpdir(), 'wishes.png') }); await page.click('#wishes [data-close]');
  await page.click('#navStart'); await page.screenshot({ path: path.join(require('os').tmpdir(), 'start.png') });
  // Spiele-Look: Welt und Schrift sind da, Gruppen bleiben bedienbar, zurück zu Klassisch räumt auf
  await page.click('#navSettings'); await page.click('#looks >> text=Kapadokien'); await page.click('#settings [data-close]');
  assert.ok(await page.isVisible('#welt') && await page.evaluate(() => document.querySelector('#welt').children.length > 3));
  assert.ok(await page.evaluate(() => document.fonts.ready.then(() => document.fonts.check('16px "Baloo 2"'))));
  await page.evaluate(() => pickQueue.push('foto')); await inMenu('#navGroups').catch(() => {}); await page.evaluate(() => { root = null; }); await page.click('#navStart'); await page.click('#open1'); await idle();
  await page.waitForSelector('.pic'); await page.screenshot({ path: path.join(require('os').tmpdir(), 'spiel.png') });
  await page.click('#navSettings'); await page.click('#looks >> text=Klassisch'); await page.click('#settings [data-close]');
  assert.ok(!await page.isVisible('#welt') && !await page.getAttribute('html', 'data-spiel'));
  assert.deepStrictEqual(errors, []); console.log('Alles ok');
  await browser.close(); server.close();
})().catch(e => { console.error(e); process.exit(1); });

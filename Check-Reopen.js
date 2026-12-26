'use strict';
// Offline browser simulation. No TV, QR image, real device ID or external packages.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const html = fs.readFileSync(path.join(__dirname, 'assets/remote.html'), 'utf8');
const page = new vm.Script(html.split('<script>')[1].split('</script>')[0]);
const qr = '00000000-0000-4000-8000-000000000001';
const device = '00000000-0000-4000-8000-000000000002';
const flush = () => new Promise(resolve => setImmediate(resolve));
function browser() {
  const data = new Map();
  return {
    data,
    getItem: k => data.get(k) || null,
    setItem: (k, v) => data.set(k, v),
    removeItem: k => data.delete(k)
  };
}
async function open(localStorage, hash = '') {
  const location = {hash};
  const ui = {}, listeners = {}, calls = [];
  const get = id => ui[id] || (ui[id] = {id, style: {}});
  const buttons = Array.from(html.matchAll(/<button[^>]* id=(\w+)/g), m => get(m[1]));
  const document = {hidden: false, getElementById: get, querySelectorAll: () => buttons};
  const tab = {
    ui, location, listeners, calls, document, reject: false, timeout: false,
    routes: () => calls.map(c => c.route)
  };
  const context = vm.createContext({
    localStorage, location, document,
    history: {replaceState: (_, __, href) => { location.hash = ''; tab.href = href; }},
    window: {addEventListener: (name, f) => { listeners[name] = f; }},
    setInterval: f => { tab.tick = f; },
    setTimeout: (f, ms) => setTimeout(f, tab.timeout ? 5 : ms), clearTimeout,
    fetch: async (route, options) => {
      calls.push({route, ...options});
      if (tab.timeout) return new Promise(() => {});
      const allowed = !tab.reject && options.headers['X-Pair'] === (route === '/pair' ? qr : device);
      const body = ({'/pair': device, '/ping': '已连接', '/state': 'video'})[route] || 'ok';
      return {ok: allowed, status: allowed ? 200 : 403, text: async () => body};
    }
  });
  page.runInContext(context);
  await flush();
  return tab;
}
async function check() {
  const storage = browser();
  const first = await open(storage, '#' + qr);
  assert.deepEqual(first.routes(), ['/pair', '/ping', '/state']);
  assert.equal(first.location.hash, '');
  assert.equal(first.href, '/');
  assert.deepEqual([...storage.data.values()], [device]);
  const reopened = await open(storage);
  assert.deepEqual(reopened.routes(), ['/ping', '/state']);
  assert.equal(reopened.ui.mode.textContent, '腾讯视频');
  reopened.document.hidden = true;
  reopened.document.onvisibilitychange();
  assert.equal(reopened.calls.length, 2);
  reopened.document.hidden = false;
  reopened.document.onvisibilitychange();
  await flush();
  assert.deepEqual(reopened.routes(), ['/ping', '/state', '/ping', '/state']);
  for (const call of [...first.calls, ...reopened.calls]) {
    assert.equal(call.method, 'POST');
    if (call.route === '/ping') assert.ok(Math.abs(Date.now() - Number(call.headers['X-Client-Time'])) < 5000);
  }
  const rescan = await open(storage, '#' + qr);
  assert.deepEqual(rescan.routes(), ['/ping', '/state']);
  await rescan.ui.right.onclick();
  await Promise.all([...Array.from({length:30},()=>rescan.ui.right.onclick()),rescan.ui.left.onclick()]);
  assert.deepEqual(rescan.routes().slice(2),['/right','/left']);
  await Promise.all([rescan.ui.right.onclick(),rescan.ui.back.onclick()]);
  assert.deepEqual(rescan.routes().slice(4),['/back']);
  assert.equal(rescan.location.hash, '');
  reopened.timeout = true;
  await Promise.all([reopened.ui.ok.onclick(), reopened.ui.ok.onclick()]);
  assert.match(reopened.ui.s.textContent, /重连/);
  reopened.timeout = false;
  reopened.listeners.online();
  await flush();
  assert.deepEqual(reopened.routes().slice(4), ['/ok', '/ping', '/state']);
  await reopened.ui.back.onclick();
  assert.equal(reopened.routes().at(-1), '/back');
  reopened.reject = true;
  reopened.tick();
  await flush();
  assert.match(reopened.ui.s.textContent, /重新扫描/);
  assert.equal(storage.data.size, 0);
  assert.deepEqual((await open(storage)).routes(), []);
  storage.setItem('liteTV.device.v1', '00000000-0000-4000-8000-000000000003');
  assert.deepEqual((await open(storage, '#' + qr)).routes(), ['/ping', '/pair', '/ping', '/state']);
  const blocked = await open(null, '#' + qr);
  assert.deepEqual(blocked.routes(), ['/pair', '/ping', '/state']);
  assert.match(blocked.ui.save.textContent, /无法保存/);
  assert.deepEqual((await open(browser(), '#invalid')).routes(), []);
  console.log('PASS pairing, reopen, time sync, rescan, timeout, no replay, recovery, 403, blocked storage');
}
check().catch(error => { console.error(error); process.exitCode = 1; });

const o = require('./overload.js'), v = require('./vectors.json'), assert = require('assert');
for (const c of v.overload) {
  assert.deepStrictEqual(c.samples.map(o.create(c.rateMs, o.OVER)), c.over, c.name);
  assert.deepStrictEqual(c.samples.map(o.create(c.rateMs, o.BUSY)), c.busy, c.name);
}
for (const c of v.percent) assert.strictEqual(o.percent(c.cur, c.max), c.want);
for (const c of v.milliAmps) assert.strictEqual(o.milliAmps(c.raw), c.want);
const get = (n) => v.overload.find((c) => c.name.startsWith(n)), never = (a) => !a.includes(true);
assert(never(get('để yên lần 1').over) && never(get('để yên lần 1').busy) && never(get('vừa thoát').over) && never(get('vừa thoát').busy));
assert(never(get('để yên lần 2').over) && get('để yên lần 2').busy.indexOf(true) === 6);
assert(get('chạy hết').over.indexOf(true) === 6);
assert(never(get('4 giây').over) && get('đúng 80').over[4] && get('từ 75').over.at(-1) && !get('tắt khi').over.at(-1) && get('tắt khi').over[8]);
assert(!get('mất số').over[7] && get('mất số').over[8]);
assert(get('nhịp 3').over[1] && !get('nhịp 3').over[3] && !get('nhịp 10').over[2] && get('nhịp 10').over[3]);
for (const c of v.gpu) assert.deepStrictEqual(c.samples.map(o.create(c.rateMs, o.GPU)), c.busy, c.name);
for (const c of v.gpuText) assert.strictEqual(o.gpuPercent(c.text), c.want);
const g = v.gpu.map((c) => c.busy);
assert(!g[0].includes(true) && g[1].indexOf(true) === 6 && !g[2].includes(true));
console.log('ok');

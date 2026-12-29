const { sessions, POINTS } = require('./sessions.js'), v = require('./sessions.vectors.json'), assert = require('assert');
const got = v.cases.map((c) => sessions(c.samples, c.events));
v.cases.forEach((c, i) => assert.deepStrictEqual(got[i].map(({ points, ...x }) => x), c.want, c.name));
assert(got[0].length === 1 && got[0][0].gpu.avg === 70 && !got[0][0].partial && got[0][0].points.gpu.length === POINTS);
assert(got[1].length === 2 && got[1][0].app === 'game' && got[1][0].gpu.avg === 70 && got[1][1].app === 'chat' && got[1][1].gpu.avg === 5);
assert(got[2].length === 0 && got[3][0].gpu === null && got[3][0].cpu.avg === 60 && got[4][0].partial);
console.log('ok');

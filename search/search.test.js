const assert = require('assert');
const { index, search, nextLetters } = require('./search.js');
const apps = require('./sample-apps.json').map(index);
const v = require('./vectors.json');
for (const c of v.search) assert.deepStrictEqual(search(apps, c.query, c.mode), c.results, c.mode + ': ' + c.query);
for (const c of v.nextLetters) assert.strictEqual(nextLetters(apps, c.query), c.letters, 'letters: ' + c.query);
console.log('Đạt ' + (v.search.length + v.nextLetters.length) + ' trường hợp');

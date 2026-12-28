const assert = require('assert');
const { arrange } = require('./arrange.js');
for (const v of require('./vectors.json')) assert.deepStrictEqual(arrange(v.before, v.moved), v.after, v.name);
console.log('Đạt ' + require('./vectors.json').length + ' trường hợp');

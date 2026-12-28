// Bản tham chiếu cho phần tìm app. Trích từ bản thiết kế, chạy bằng Node, không cần thư viện.
'use strict';

const plain = (s) => s.replace(/đ/g, 'd').replace(/Đ/g, 'D').normalize('NFD').replace(/[\u0300-\u036f]/g, '');
const normalizeQuery = (q) => plain(q.normalize('NFC')).toLowerCase().replace(/\s+/g, '');

// Chuẩn hóa sẵn một lần cho mỗi app: low = tên bỏ dấu, heads = vị trí các đầu từ
function index(app) {
  const p = plain(app.name.normalize('NFC')), heads = [];
  for (let i = 0; i < p.length; i++) {
    if (i === 0 || p[i - 1] === ' ' || (/[A-Z]/.test(p[i]) && /[a-z]/.test(p[i - 1]))) heads.push(i);
  }
  return { ...app, low: p.toLowerCase(), heads };
}

// Bấm chữ: mỗi chữ phải liền sau chữ trước, hoặc mở đầu một từ phía sau.
// Trả về các vị trí có thể của chữ cuối cùng; rỗng nghĩa là không khớp.
function ends(a, q) {
  let set = a.heads.filter((i) => a.low[i] === q[0]);
  for (let k = 1; k < q.length; k++) {
    const nx = new Set();
    set.forEach((p) => { if (a.low[p+1] === q[k]) nx.add(p+1); a.heads.forEach((h) => { if (h > p && a.low[h] === q[k]) nx.add(h); }); });
    set = [...nx];
  }
  return set;
}

// Gõ: khớp mờ theo thứ tự. s = điểm, at = vị trí các ký tự khớp (để tô đậm)
function fuzzy(a, q) {
  const memo = {};
  const go = (k, from, prev) => {
    if (k === q.length) return { s: 0, at: [] };
    const id = k + '_' + from + '_' + (prev === from - 1 ? 1 : 0);
    if (memo[id] !== undefined) return memo[id];
    let best = null;
    for (let i = from; i < a.low.length; i++) {
      if (a.low[i] !== q[k]) continue;
      const r = go(k + 1, i + 1, i);
      if (!r) continue;
      const s = r.s + 1 + (a.heads.includes(i) ? 4 : 0) + (k > 0 && prev === i - 1 ? 3 : 0) - i * .05;
      if (!best || s > best.s) best = { s, at: [i, ...r.at] };
    }
    return (memo[id] = best);
  };
  return go(0, 0, -9);
}

// mode: 'type' khi gõ, 'tap' khi bấm chữ. Kết quả tốt nhất đứng đầu.
function search(apps, query, mode) {
  const q = normalizeQuery(query);
  if (!q) return [];
  return apps.map((a) => ({ a, r: fuzzy(a, q) }))
    .filter((x) => x.r && (mode === 'type' || ends(x.a, q).length))
    .sort((x, y) => (y.r.s + y.a.usage * 0.15) - (x.r.s + x.a.usage * 0.15))
    .map((x) => ({ name: x.a.name, matched: x.r.at }));
}

// Các chữ còn bấm được sau từ khóa hiện tại
function nextLetters(apps, query) {
  const q = normalizeQuery(query), out = new Set();
  for (const a of apps) {
    if (!q) { a.heads.forEach((h) => out.add(a.low[h])); continue; }
    for (const p of ends(a, q)) {
      if (a.low[p + 1] && a.low[p + 1] !== ' ') out.add(a.low[p + 1]);
      a.heads.forEach((h) => { if (h > p) out.add(a.low[h]); });
    }
  }
  return [...out].sort().map((c) => c.toUpperCase()).join('');
}

module.exports = { index, search, nextLetters, normalizeQuery };

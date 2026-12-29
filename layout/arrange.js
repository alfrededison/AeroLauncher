// Bản tham chiếu cho việc đặt ô trên desktop. Chạy bằng Node, không cần thư viện.
// Ô: { id, p: desktop, c: cột, r: nửa hàng, w: số cột, h: số nửa hàng }
'use strict';
const COLS = 4, ROWS = 14;

const overlap = (a, b) => a.c < b.c + b.w && b.c < a.c + a.w && a.r < b.r + b.h && b.r < a.r + a.h;
// Tìm chỗ trống gần nhất cho một ô có cỡ w x h
function freeSpot(taken, it) {
  let best = null;
  for (let r = 0; r + it.h <= ROWS; r++) for (let c = 0; c + it.w <= COLS; c++) {
    const at = { ...it, c, r };
    if (taken.some((t) => overlap(t, at))) continue;
    const d = Math.abs(r - it.r) + Math.abs(c - it.c) * 2;
    if (!best || d < best.d) best = { d, c, r };
  }
  return best;
}
// Đặt một ô hoặc nhiều ô cùng desktop vào vị trí mới, những ô bị đè tự dạt sang chỗ trống gần nhất; null nếu không đủ chỗ
function arrange(all, me) {
  const us = [].concat(me), put = Object.fromEntries(us.map((i) => [i.id, i])), hit = (i) => us.some((u) => overlap(i, u));
  const near = all.filter((i) => !put[i.id] && i.p === us[0].p), done = [...us, ...near.filter((i) => !hit(i))];
  for (const m of near.filter(hit).sort((a, b) => b.w * b.h - a.w * a.h)) {
    const s = freeSpot(done, m); if (!s) return null;
    put[m.id] = { ...m, c: s.c, r: s.r }; done.push(put[m.id]);
  }
  return all.map((i) => put[i.id] || i);
}

module.exports = { freeSpot, arrange };

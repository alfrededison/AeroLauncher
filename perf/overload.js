// Bản tham chiếu cho phần báo CPU quá tải và đang bận. Chạy hai bộ đếm riêng: create(nhịp, OVER) và create(nhịp, BUSY). Chuyển sang Kotlin, dùng vectors.json làm unit test.
// v: % xung nhịp trung bình các nhân (0-100), null nếu không đọc được hoặc đang bị bỏ qua.
const BUSY = [60, 55], OVER = [80, 75]; // [bật, tắt]. BUSY bật thì báo vàng, OVER bật thì đổi chữ thành "quá tải"
const GPU = [40, 30]; // GPU bận lúc đang ở desktop
const HOLD_MS = 5000, SKIP_MS = 2000;

/** Số mẫu liền nhau cần có, theo nhịp đo. */
const need = (rateMs) => Math.max(2, Math.ceil(HOLD_MS / rateMs));

function create(rateMs, [on, off]) {
  const n = need(rateMs);
  let hot = 0, cool = 0, active = false;
  return function push(v) {
    if (v === null) { hot = 0; cool = 0; return active; }
    hot = v >= on ? hot + 1 : 0;
    cool = v < off ? cool + 1 : 0;
    if (!active && hot >= n) active = true;
    if (active && cool >= n) active = false;
    return active;
  };
}

/** % của một mẫu: trung bình cur/max từng nhân, bỏ nhân không đọc được. null nếu không nhân nào đọc được. */
function percent(cur, max) {
  const r = cur.map((c, i) => (c > 0 && max[i] > 0 ? Math.min(1, c / max[i]) : null)).filter((x) => x !== null);
  return r.length ? Math.round((r.reduce((a, b) => a + b, 0) * 100) / r.length) : null;
}

/** Đổi dòng điện thô ra mA. Có máy Samsung trả mA thay vì µA. Dấu không đáng tin nên bỏ. */
const milliAmps = (raw) => (Math.abs(raw) < 10000 ? Math.abs(raw) : Math.abs(raw) / 1000);

/** Đọc /sys/kernel/gpu/gpu_busy: "35%", "35 %" hoặc "35". null nếu không hiểu. */
function gpuPercent(text) {
  const m = /\d+/.exec(text || '');
  return m && Number(m[0]) <= 100 ? Number(m[0]) : null;
}

module.exports = { OVER, BUSY, GPU, gpuPercent, HOLD_MS, SKIP_MS, need, create, percent, milliAmps };

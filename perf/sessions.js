// Bản tham chiếu: gán các mẫu đo cho từng lần dùng app.
// samples: [{ t, cpu, gpu }], null là không đọc được. events: [{ t, app }] theo thời gian, app null là launcher đang hiện.
const MIN_MS = 10000, POINTS = 60, SAMPLE_MS = 3000;

function stats(list) {
  const v = list.filter((x) => x !== null);
  return v.length ? { avg: Math.round(v.reduce((a, b) => a + b, 0) / v.length), max: Math.max(...v) } : null;
}

function sessions(samples, events) {
  const out = [];
  events.forEach((e, i) => {
    const end = events[i + 1];
    if (!e.app || !end || end.t - e.t < MIN_MS) return;
    const mine = samples.filter((s) => s.t >= e.t && s.t < end.t);
    if (!mine.length) return;
    const bucket = (key) => Array.from({ length: POINTS }, (_, k) => {
      const w = (end.t - e.t) / POINTS, part = mine.filter((s) => Math.min(POINTS - 1, Math.floor((s.t - e.t) / w)) === k);
      const r = stats(part.map((s) => s[key]));
      return r && r.avg;
    });
    out.push({
      app: e.app, from: e.t, to: end.t, cpu: stats(mine.map((s) => s.cpu)), gpu: stats(mine.map((s) => s.gpu)),
      partial: mine.length * SAMPLE_MS < (end.t - e.t) / 2, // máy đã chặn hoặc tắt launcher giữa chừng
      points: { cpu: bucket('cpu'), gpu: bucket('gpu') },
    });
  });
  return out;
}
module.exports = { MIN_MS, POINTS, SAMPLE_MS, sessions };

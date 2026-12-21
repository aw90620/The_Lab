/* Garmin exports → activities. FIT (binary), TCX, GPX, Activities CSV. Mirrors engine Garmin.kt. */
const Garmin = (() => {
  const FIT_EPOCH = 631065600;
  const isFit = b => b.length > 12 && String.fromCharCode(b[8], b[9], b[10], b[11]) === '.FIT';
  function fit(b) {
    if (!isFit(b)) return [];
    const dv = new DataView(b.buffer, b.byteOffset, b.byteLength);
    const hs = b[0], ds = dv.getUint32(4, true); let p = hs; const end = Math.min(b.length, hs + ds); const defs = {}; const out = [];
    while (p < end) {
      const h = b[p++]; const comp = (h & 0x80) !== 0; const local = comp ? (h >> 5) & 3 : h & 0xF;
      if (!comp && (h & 0x40)) { const little = b[p + 1] === 0; const global = little ? dv.getUint16(p + 2, true) : dv.getUint16(p + 2, false); const n = b[p + 4]; p += 5; const fields = []; for (let i = 0; i < n; i++) { fields.push({ num: b[p], size: b[p + 1] }); p += 3; } let dev = 0; if (h & 0x20) { const dn = b[p++]; for (let i = 0; i < dn; i++) { dev += b[p + 1]; p += 3; } } defs[local] = { little, global, fields, dev }; }
      else { const d = defs[local]; if (!d) return out; let ts = null, dist = null, secs = null, hr = null, sport = 0;
        for (const f of d.fields) { if (d.global === 18) { if (f.num === 253) ts = dv.getUint32(p, d.little); else if (f.num === 7) secs = Math.round(dv.getUint32(p, d.little) / 1000); else if (f.num === 9) dist = dv.getUint32(p, d.little) / 100000; else if (f.num === 16) { const v = b[p]; hr = v >= 1 && v <= 254 ? v : null; } else if (f.num === 5) sport = b[p]; } p += f.size; }
        p += d.dev; if (d.global === 18 && dist != null && secs != null) out.push(act((ts || 0) + FIT_EPOCH - secs, sport === 1 ? 'running' : 'sport ' + sport, dist, secs, hr)); }
    }
    return out;
  }
  const act = (startUtc, sport, distanceKm, seconds, avgHr, title = '') => ({ startUtc, sport, distanceKm, seconds, avgHr, title, isRun: /run/i.test(sport), paceSecPerKm: distanceKm > 0.3 ? Math.round(seconds / distanceKm) : null });
  const iso = s => { const t = Date.parse(String(s).trim()); return isNaN(t) ? 0 : Math.floor(t / 1000); };
  const local = s => { const m = /^(\d{4})-(\d\d)-(\d\d)[ T](\d\d):(\d\d)(?::(\d\d))?/.exec(String(s).trim()); return m ? Math.floor(Date.UTC(+m[1], m[2] - 1, +m[3], +m[4], +m[5], +(m[6] || 0)) / 1000) : iso(s); };
  function tcx(s) { const out = []; const re = /<Activity Sport="([^"]*)">([\s\S]*?)<\/Activity>/g; let m; while ((m = re.exec(s))) { const body = m[2]; const id = /<Id>([^<]+)<\/Id>/.exec(body); let secs = 0, dist = 0; const hrs = []; body.replace(/<TotalTimeSeconds>([\d.]+)/g, (_, v) => { secs += +v; }); body.replace(/<DistanceMeters>([\d.]+)<\/DistanceMeters>\s*(?=<MaximumSpeed>|<Calories>)/g, (_, v) => { dist += +v; }); body.replace(/<AverageHeartRateBpm>\s*<Value>(\d+)/g, (_, v) => { hrs.push(+v); }); out.push(act(id ? iso(id[1]) : 0, m[1], dist / 1000, Math.round(secs), hrs.length ? Math.round(hrs.reduce((a, b) => a + b) / hrs.length) : null)); } return out; }
  const hav = (a1, o1, a2, o2) => { const r = 6371, dA = (a2 - a1) * Math.PI / 180, dO = (o2 - o1) * Math.PI / 180; const h = Math.sin(dA / 2) ** 2 + Math.cos(a1 * Math.PI / 180) * Math.cos(a2 * Math.PI / 180) * Math.sin(dO / 2) ** 2; return 2 * r * Math.asin(Math.sqrt(h)); };
  function gpx(s) { const pts = []; const re = /<trkpt lat="([-\d.]+)" lon="([-\d.]+)">([\s\S]*?)<\/trkpt>/g; let m; while ((m = re.exec(s))) { const t = /<time>([^<]+)<\/time>/.exec(m[3]); const hr = /<(?:\w+:)?hr>(\d+)/.exec(m[3]); pts.push({ lat: +m[1], lon: +m[2], t: t ? iso(t[1]) : 0, hr: hr ? +hr[1] : null }); } if (pts.length < 2) return []; let dist = 0; for (let i = 1; i < pts.length; i++) dist += hav(pts[i - 1].lat, pts[i - 1].lon, pts[i].lat, pts[i].lon); const hrs = pts.filter(p => p.hr != null).map(p => p.hr); const type = /<type>([^<]+)<\/type>/.exec(s); return [act(pts[0].t, type ? type[1] : 'running', dist, pts[pts.length - 1].t - pts[0].t, hrs.length ? Math.round(hrs.reduce((a, b) => a + b) / hrs.length) : null)]; }
  const splitCsv = l => { const out = []; let cur = '', q = false; for (const ch of l) { if (ch === '"') q = !q; else if (ch === ',' && !q) { out.push(cur); cur = ''; } else cur += ch; } out.push(cur); return out; };
  const parseTime = s => { const p = String(s || '').trim().split(':'); if (!p.length || p.some(x => x === '' || isNaN(+x))) return null; return p.reduce((t, x) => t * 60 + (+x), 0); };
  function csv(s) { const lines = s.split(/\r?\n/).filter(l => l.trim()); if (lines.length < 2) return []; const head = splitCsv(lines[0]).map(x => x.trim().toLowerCase()); const col = (...n) => { for (const x of n) { const i = head.indexOf(x); if (i >= 0) return i; } return -1; }; const cT = col('activity type'), cD = col('date'), cTi = col('title'), cDi = col('distance'), cTm = col('time', 'elapsed time', 'moving time'), cH = col('avg hr'); if (cT < 0 || cD < 0) return []; return lines.slice(1).map(l => { const c = splitCsv(l); if (c.length <= Math.max(cT, cD)) return null; const dist = parseFloat(String(c[cDi] || '').replace(/,/g, '')) || 0; const secs = parseTime(c[cTm]) || 0; const hr = parseInt(c[cH]) || null; return act(local(c[cD]), c[cT], dist, secs, hr, c[cTi] || ''); }).filter(Boolean); }
  function parse(name, bytes) { const lower = name.toLowerCase(); if (lower.endsWith('.fit') || isFit(bytes)) return fit(bytes); const s = new TextDecoder().decode(bytes); if (lower.endsWith('.tcx') || s.includes('<TrainingCenterDatabase')) return tcx(s); if (lower.endsWith('.gpx') || s.includes('<gpx')) return gpx(s); if (lower.endsWith('.csv') || s.includes('Activity Type')) return csv(s); return []; }
  const fmt = sec => { sec = Math.max(0, Math.round(sec)); const h = Math.floor(sec / 3600), m = Math.floor(sec % 3600 / 60), x = sec % 60; const pad = n => String(n).padStart(2, '0'); return h ? `${h}:${pad(m)}:${pad(x)}` : `${m}:${pad(x)}`; };
  const runA = (a, timed) => timed ? (a.seconds / 60 % 1 < 0.05 ? String(Math.round(a.seconds / 60)) : (a.seconds / 60).toFixed(1)) : fmt(a.seconds);
  const esc = s => String(s).replace(/\\/g, '\\\\').replace(/\n/g, '\\n').replace(/,/g, '\\,').replace(/;/g, '\\;');
  const ics = events => 'BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//The Wolf//EN\r\n' + events.map(e => `BEGIN:VEVENT\r\nUID:${e.uid}@thewolf\r\nDTSTART:${e.startLocal}\r\nDURATION:PT${e.minutes}M\r\nSUMMARY:${esc(e.title)}\r\nDESCRIPTION:${esc(e.description)}\r\nEND:VEVENT\r\n`).join('') + 'END:VCALENDAR\r\n';
  return { parse, fit, tcx, gpx, csv, runA, ics, isFit };
})();
if (typeof module !== 'undefined') module.exports = Garmin;

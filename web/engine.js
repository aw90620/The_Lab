// The Lab — calculation engine (JavaScript port of engine/ in the Android app). Pure functions, no DOM.
'use strict';
const Engine = (() => {
  const roundHalfUp = x => Math.floor(x + 0.5);
  const TIERS = ['VERY_HIGH', 'HIGH', 'MODERATE', 'REST'];
  const DAYS = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'];
  const CUT = { proteinGkg: 2.2, floorGkg: 1.8, tiers: { VERY_HIGH: [5.5, 0.8], HIGH: [4.0, 0.8], MODERATE: [3.25, 0.85], REST: [2.5, 0.9] } };
  const MAINTAIN = { proteinGkg: 2.0, floorGkg: 1.6, tiers: { VERY_HIGH: [6.5, 0.9], HIGH: [5.5, 0.9], MODERATE: [4.5, 0.95], REST: [3.5, 1.0] } };
  const kcal = m => 4 * (m.p + m.c) + 9 * m.f;
  const daily = (bw, tier, cfg, adjust = {}) => { const t = cfg.tiers[tier]; return { p: roundHalfUp(bw * cfg.proteinGkg), c: roundHalfUp(bw * t[0]) + (adjust[tier] || 0), f: roundHalfUp(bw * t[1]) }; };
  const proteinFloor = (bw, cfg) => roundHalfUp(bw * cfg.floorGkg);
  const week = (bw, cfg, map, adjust) => DAYS.map(d => daily(bw, map[d], cfg, adjust));
  const weeklyAverage = days => { const n = days.length; const k = days.reduce((a, m) => a + kcal(m), 0) / n; const f = days.reduce((a, m) => a + m.f, 0) / n; return { kcal: roundHalfUp(k), p: roundHalfUp(days.reduce((a, m) => a + m.p, 0) / n), c: roundHalfUp(days.reduce((a, m) => a + m.c, 0) / n), f: roundHalfUp(f), fatShare: 9 * f / k }; };
  const fatShareWarning = s => s < 0.20 || s > 0.35;
  const caffeineMg = bw => roundHalfUp(bw * 3);
  const showVitaminD = month => month >= 10 || month <= 3;
  const MEALS = [
    ['breakfast', 'Breakfast', '07:00', .18, .20, .20, .25], ['lunch', 'Lunch', '12:30', .20, .22, .25, .25], ['pre', 'Pre-training', '15:30', .10, .20, .10, .05],
    ['post', 'Straight after: shake + banana', '19:15', .14, .13, 0, 0], ['dinner', 'Dinner', '20:00', .20, .20, .40, .30], ['bed', 'Pre-bed', '22:00', .18, .05, .05, .15]];
  const mealPlan = (day, rest) => {
    const raw = MEALS.map(m => ({ id: m[0], name: m[1], time: m[2], p: roundHalfUp(day.p * m[3]), c: roundHalfUp(day.c * (rest ? m[5] : m[4])), f: roundHalfUp(day.f * m[6]) }));
    const sum = raw.reduce((a, m) => ({ p: a.p + m.p, c: a.c + m.c, f: a.f + m.f }), { p: 0, c: 0, f: 0 });
    return raw.map(m => m.id === 'dinner' ? { ...m, p: m.p + day.p - sum.p, c: m.c + day.c - sum.c, f: m.f + day.f - sum.f } : m);
  };
  const preCarbsGkg = (meals, bw) => Math.round(meals.find(m => m.id === 'pre').c / bw * 10) / 10;
  // Lifting
  const roundToStep = (x, step) => Math.floor(x / step + 0.5) * step;
  const epley = (load, reps) => load * (1 + reps / 30);
  const estimated1RM = (sets, bwForPullUp) => { let best = null; for (const s of sets) { if (!s.done || s.reps < 1 || s.kg == null || isNaN(s.kg)) continue; const e = epley(s.kg + (bwForPullUp || 0), s.reps); if (best == null || e > best) best = e; } return best; };
  const suggestedStart = (load, reps, step) => roundToStep(epley(load, reps) * 0.75, step);
  const missedLastWeek = (last, targetReps) => last.find(s => s.done && s.reps < targetReps) || null;
  // Plan target: loadSteps with built-in deload; Setup deload applies only to plans without one.
  const target = (plan, cfg, w, settingsDeload) => {
    const steps = plan.loadSteps || [0, 1, 2, 3, 4, 5];
    const step = (w - 1) < steps.length ? steps[w - 1] : w - 1;
    if (step == null) { const prev = Math.max(0, ...steps.slice(0, w - 1).filter(x => x != null)); return roundToStep((cfg.start + prev * cfg.increment) * 0.9, 1.25); }
    const t = cfg.start + step * cfg.increment;
    return (plan.deloadWeek == null && settingsDeload === w) ? roundToStep(t * 0.9, cfg.step) : t;
  };
  const firstInt = s => { const m = String(s).match(/\d+/); return m ? parseInt(m[0]) : null; };
  const resolve = (plan, e, w, configs, settingsDeload) => {
    const sch = e.schedule ? e.schedule[w - 1] : null;
    if (!e.lift) { const sets = sch ? sch.sets : e.sets, reps = sch ? sch.reps : e.reps; return { name: e.name, sets, reps: String(reps), targetReps: null, targetKg: null, pctLabel: null, rest: e.rest ?? 90, effort: e.effort || '', skipped: sets === 0, test: false }; }
    const def = plan.lifts.find(l => l.id === e.lift); const cfg = configs[e.lift] || { start: def.start, increment: def.increment, step: def.step };
    const sets = sch ? sch.sets : (e.setsReps ? e.setsReps[0] : def.setsReps[w - 1][0]);
    const repsStr = sch ? sch.reps : String(e.setsReps ? e.setsReps[1] : def.setsReps[w - 1][1]);
    const test = !!def.test && plan.testWeek === w;
    const kg = e.pct != null ? roundToStep(target(plan, cfg, w, settingsDeload) * e.pct, 2.5) : target(plan, cfg, w, settingsDeload);
    return { name: e.name || def.name, sets, reps: repsStr, targetReps: firstInt(repsStr), targetKg: kg, pctLabel: e.pct != null ? '60–65% BENCH' : test ? 'TEST SINGLE · W5 LOAD' : null, rest: e.rest ?? 90, effort: e.effort || '', skipped: sets === 0, test };
  };
  // Running
  /* Hyrox race budget from a goal finish time: runs ~50%, stations ~42%, roxzone ~8%. */
  const HYROX_STATIONS = ['SkiErg 1000 m', 'Sled push 50 m', 'Sled pull 50 m', 'Burpee broad jump 80 m', 'Row 1000 m', 'Farmers carry 200 m', 'Sandbag lunge 100 m', 'Wall balls 100'];
  const HYROX_OPEN = ['—', '152 kg', '103 kg', '—', '—', '2 × 24 kg', '20 kg', '6 kg · 3 m'];
  const hyroxTargets = goalMin => { const g = goalMin * 60, run = g * 0.5 / 8, st = g * 0.42 / 8; return { goalMin, runPaceSec: Math.floor(run), stationSec: Math.floor(st), roxzoneSec: Math.floor(g * 0.08), ergSplit500: Math.floor(st / 2) }; };
  const hyroxPredict = (goalMin, runs, stations, roxzone, n = 8) => { const t = hyroxTargets(goalMin); return runs.slice(0, n).reduce((a, r) => a + (r ?? t.runPaceSec), 0) + stations.slice(0, n).reduce((a, s) => a + (s ?? t.stationSec), 0) + (roxzone ?? t.roxzoneSec); };
  const hyroxPredictSim = (goalMin, sim, n) => n >= 8 ? hyroxPredict(goalMin, sim.runs, sim.st, sim.rox) : hyroxPredict(goalMin, sim.runs, sim.st, sim.rox != null ? sim.rox / 2 : null, n) * 2;
  const hyroxSimCount = txt => String(txt || '').startsWith('HALF SIM') ? 4 : String(txt || '').startsWith('FULL SIM') ? 8 : null;
  const hyroxBrick = txt => { const m = /(\d+) rounds × \(station \+ (\d+) m\)/.exec(String(txt || '')); return m ? [+m[1], +m[2]] : null; };
  const hyroxGains = (goalMin, sim, n = 8) => { const t = hyroxTargets(goalMin); const out = []; sim.runs.slice(0, n).forEach((v, i) => { if (v != null) out.push([`Run ${i + 1}`, v - t.runPaceSec]); }); sim.st.slice(0, n).forEach((v, i) => { if (v != null) out.push([HYROX_STATIONS[i], v - t.stationSec]); }); if (sim.rox != null) out.push(['Roxzone', sim.rox - t.roxzoneSec]); return out.sort((a, b) => b[1] - a[1]); };
  const hyroxRunsFromLaps = (laps, n = 8) => { const km = laps.filter(l => l.distanceKm >= 0.85 && l.distanceKm <= 1.15).map(l => l.seconds).slice(0, n); return [...Array(8)].map((_, i) => i < km.length ? km[i] : null); };
  const emptySim = () => ({ runs: [null, null, null, null, null, null, null, null], st: [null, null, null, null, null, null, null, null], rox: null, brick: [] });

/* ---------- Import from other apps (Hevy / Strong CSV) ---------- */
  const csvRows = text => { const out = []; let row = [], cell = '', q = false; for (let i = 0; i < text.length; i++) { const c = text[i]; if (q && c === '"' && text[i + 1] === '"') { cell += '"'; i++; } else if (c === '"') q = !q; else if (!q && c === ',') { row.push(cell); cell = ''; } else if (!q && (c === '\n' || c === '\r')) { if (c === '\r' && text[i + 1] === '\n') i++; row.push(cell); cell = ''; if (row.some(x => x.trim())) out.push(row); row = []; } else cell += c; } if (cell || row.length) { row.push(cell); if (row.some(x => x.trim())) out.push(row); } return out; };
  const hevyDate = s => { let m = /^(\d{4})-(\d{2})-(\d{2})/.exec(s); if (m) return m[0]; m = /^(\d{1,2}) (\w{3}) (\d{4})/.exec(s); if (!m) return null; const mon = ['jan', 'feb', 'mar', 'apr', 'may', 'jun', 'jul', 'aug', 'sep', 'oct', 'nov', 'dec'].indexOf(m[2].toLowerCase()) + 1; return mon ? `${m[3]}-${String(mon).padStart(2, '0')}-${m[1].padStart(2, '0')}` : null; };
  const importParse = text => { const rows = csvRows(text); if (rows.length < 2) return null; const head = rows[0].map(h => h.trim().toLowerCase().replace(/"/g, '')); const col = (...names) => { for (const n of names) { const i = head.indexOf(n); if (i >= 0) return i; } return null; }; const out = [];
    if (col('exercise_title') != null && col('start_time') != null) { const cD = col('start_time'), cE = col('exercise_title'), cI = col('set_index'), cT = col('set_type'), cK = col('weight_kg'), cR = col('reps'), cS = col('duration_seconds'); rows.slice(1).forEach(r => { const g = c => c == null ? '' : (r[c] || '').trim(); const date = hevyDate(g(cD)); if (!date) return; out.push({ date, exercise: g(cE), setIndex: +g(cI) || 0, kg: g(cK) === '' ? null : +g(cK), reps: g(cR) === '' ? null : Math.round(+g(cR)), seconds: g(cS) === '' ? null : Math.round(+g(cS)), warmup: g(cT).toLowerCase() === 'warmup' }); }); return { source: 'Hevy', rows: out, workouts: new Set(out.map(r => r.date)).size }; }
    if (col('exercise name') != null && col('date') != null) { const cD = col('date'), cE = col('exercise name'), cI = col('set order'), cW = col('weight'), cU = col('weight unit'), cR = col('reps'), cS = col('seconds'); rows.slice(1).forEach(r => { const g = c => c == null ? '' : (r[c] || '').trim(); const date = g(cD).slice(0, 10).replace(/\//g, '-'); if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) return; const idx = g(cI); if (/^(rest timer|note)$/i.test(idx)) return; let w = g(cW) === '' ? null : +g(cW); if (w != null && /lbs/i.test(g(cU))) w = Math.round(w / 2.2046 * 4) / 4; out.push({ date, exercise: g(cE), setIndex: (parseInt(idx) || 1) - 1, kg: w, reps: g(cR) === '' ? null : Math.round(+g(cR)), seconds: g(cS) === '' ? null : Math.round(+g(cS)), warmup: /^w/i.test(idx) }); }); return { source: 'Strong', rows: out, workouts: new Set(out.map(r => r.date)).size }; }
    return null; };
  const importMapLift = (name, lifts) => { const n = name.toLowerCase().replace(/\(.*?\)/g, '').replace(/[^a-z ]/g, ' ').trim(); const has = (...w) => w.every(x => n.includes(x)); const none = (...w) => !w.some(x => n.includes(x)); let id = null;
    if (has('squat') && none('front', 'goblet', 'split', 'bulgarian', 'hack', 'box', 'sumo', 'pistol', 'overhead', 'zercher', 'jump', 'wall')) id = 'sq'; else if (has('front', 'squat')) id = 'fsq'; else if (has('bench') && none('incline', 'decline', 'close', 'dumbbell', 'pause', 'paused', 'fly', 'row')) id = 'bp'; else if (has('deadlift') && none('romanian', 'stiff', 'rdl', 'sumo', 'trap', 'hex', 'single', 'deficit')) id = 'dl'; else if (has('trap', 'deadlift') || has('hex', 'deadlift')) id = 'tbdl'; else if ((has('overhead', 'press') || has('shoulder', 'press') || has('military') || has('strict', 'press')) && none('dumbbell', 'push', 'arnold', 'seated', 'machine')) id = 'ohp'; else if (has('push', 'press')) id = 'pp'; else if (has('power', 'clean') || has('hang', 'clean')) id = 'pc'; else if (has('clean') && has('press')) id = 'cp'; else if ((has('pull', 'up') || has('chin', 'up')) && none('assisted', 'lat')) id = 'pu';
    return id && lifts.some(l => l.id === id) ? id : null; };
  const importSlug = name => 'imp:' + name.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');
  const parseTime = s => { const p = String(s || '').trim().split(':'); if (!p.length || p.some(x => x === '' || isNaN(+x))) return null; return p.reduce((t, x) => t * 60 + (+x), 0); };
  const pad = n => String(n).padStart(2, '0');
  const formatTime = sec => { sec = Math.max(0, Math.round(sec)); const h = Math.floor(sec / 3600), m = Math.floor(sec % 3600 / 60), s = sec % 60; return h ? `${h}:${pad(m)}:${pad(s)}` : `${m}:${pad(s)}`; };
  const weekPace = (cur, goal, w) => { const b = cur / 5, g = goal / 5; return roundHalfUp(b - (b - g) * (w - 1) / 5); };
  /** How long a cardio replacement should take to stand in for a run session (30–60 min, nearest 5). */
  const swapMinutes = session => { const m = /(\d+)\s*[×x]\s*(\d+(?:\.\d+)?)\s*(km|m|min|s)\b/.exec(session); let total;
    if (m) { const reps = +m[1], n = +m[2]; const work = m[3] === 'km' ? n * 5.5 * 60 : m[3] === 'm' ? n / 1000 * 5.5 * 60 : m[3] === 'min' ? n * 60 : n; const r = /(\d+)\s*(min|s)\s*(rest|jog|walk|easy)/.exec(session); const rest = r ? +r[1] * (r[2] === 'min' ? 60 : 1) : 90; total = 15 * 60 + reps * (work + rest); }
    else { const r = /(\d+)\s*(?:–\s*(\d+)\s*)?min/.exec(session); total = r ? +r[1] * 60 : 35 * 60; }
    return Math.min(60, Math.max(30, Math.round(total / 60 / 5) * 5)); };
  const zone2 = hr => [roundHalfUp(hr * 0.685), roundHalfUp(hr * 0.79)];
  const hardReps = hr => [roundHalfUp(hr * 0.90), roundHalfUp(hr * 0.95)];
  const estimateMaxHr = age => roundHalfUp(208 - 0.7 * age);
  const progressionGroup = w => Math.floor((w - 1) / 2);
  const ZONE2 = ['45–60 min', '50–60 min', '60 min'], VO2MAX = ['6 × 3 min hard, 2 min jog', '7 × 3 min hard, 90 s jog', '5 × 4 min hard, 2 min jog'], INTERVALS = ['10 × 400 m, 90 s rest', '12 × 400 m, 75 s rest', '8 × 800 m, 2 min rest'];
  const bands = (fiveK, maxHr) => { const p = Math.floor(fiveK / 5); return { easyPace: [p + 80, p + 110], easyHrMax: roundHalfUp(maxHr * 0.77), thresholdPace: [p + 15, p + 22], thresholdHr: [roundHalfUp(maxHr * 0.85), roundHalfUp(maxHr * 0.91)], racePace: p, intervalPace: [p - 10, p - 5], intervalHr: [roundHalfUp(maxHr * 0.90), roundHalfUp(maxHr * 0.95)] }; };
  const paceRange = r => `${formatTime(r[0])}–${formatTime(r[1])}/km`;
  // Check-in. entries: [{week, avgWeight, energy, soreness, avgProtein}] with absolute week numbers.
  const HARD = ['VERY_HIGH', 'HIGH'], EASY = ['MODERATE', 'REST'];
  const fatigue = (entries, latest) => { const a = entries.find(e => e.week === latest), b = entries.find(e => e.week === latest - 1); if (!a || !b) return false; const lowE = e => (e.energy ?? 5) <= 2, sore = e => (e.soreness ?? 1) >= 4; return (lowE(a) && lowE(b)) || (sore(a) && sore(b)); };
  const suggest = (entries, mode, targetWeight, floor) => {
    const byWeek = {}; entries.filter(e => e.avgWeight != null).forEach(e => byWeek[e.week] = e);
    const weeks = Object.keys(byWeek).map(Number); if (!weeks.length) return [{ type: 'notyet', text: 'Two weeks of check-ins are needed before a suggestion.' }];
    const latest = Math.max(...weeks), now = byWeek[latest]; const out = [];
    if (mode === 'CUT' && now.avgWeight <= targetWeight) out.push({ type: 'maintain', text: 'Target weight reached. Switch to maintenance?' });
    if (floor != null && now.avgProtein != null && now.avgProtein < floor) out.push({ type: 'protein', text: 'Average protein is below the floor. Fix protein first.' });
    const before = byWeek[latest - 2]; const fat = fatigue(entries, latest);
    if (!before) { out.push({ type: 'notyet', text: 'Two weeks of check-ins are needed before a suggestion.' }); if (fat) out.push(FAT); return out; }
    const change = now.avgWeight - before.avgWeight, bw = now.avgWeight; let carb = null;
    if (mode === 'CUT') { const loss = -change; if (loss < bw * 0.01) carb = adj(-50, EASY, 'Losing slower than 0.5–1% a week.'); else if (loss > bw * 0.02) carb = adj(50, HARD, 'Losing faster than 0.5–1% a week.'); }
    else { const tol = bw * 0.005; if (change > tol) carb = adj(-50, EASY, 'Weight up more than 0.5% over two weeks.'); else if (change < -tol) carb = adj(50, HARD, 'Weight down more than 0.5% over two weeks.'); }
    if (carb) out.push(carb); if (fat) out.push(FAT); if (!carb && !fat && !out.length) out.push({ type: 'keep', text: 'On track. Keep it.' });
    return out;
  };
  const FAT = { type: 'fatigue', text: 'Energy 2 or lower, or soreness 4 or higher, two weeks running: drop one conditioning session and check sleep and calories.' };
  const label = t => ({ VERY_HIGH: 'Very high', HIGH: 'High', MODERATE: 'Moderate', REST: 'Rest' })[t];
  const adj = (g, tiers, reason) => ({ type: 'carbs', grams: g, tiers, text: `${reason} Suggest ${g > 0 ? '+' : ''}${g} g carbs on ${tiers.map(label).join(' and ')} days (${g > 0 ? '+' : '−'}200 kcal).` });
  const weeksToTarget = (entries, target) => { const pts = entries.filter(e => e.avgWeight != null).sort((a, b) => a.week - b.week).slice(-4); if (pts.length < 2) return null; const n = pts.length, mx = pts.reduce((a, p) => a + p.week, 0) / n, my = pts.reduce((a, p) => a + p.avgWeight, 0) / n; const sxx = pts.reduce((a, p) => a + (p.week - mx) ** 2, 0); if (!sxx) return null; const slope = pts.reduce((a, p) => a + (p.week - mx) * (p.avgWeight - my), 0) / sxx; if (slope >= 0) return null; return (pts[n - 1].avgWeight - target) / -slope; };
  // Workout helpers
  const warmup = (target, bwLift, bar = 20) => { if (bwLift) return { kg: null, reps: 5, label: 'bodyweight' }; const k = roundToStep(target * 0.6, 2.5); return k <= bar ? { kg: bar, reps: 8, label: 'bar' } : { kg: k, reps: 5, label: '60%' }; };
  const plates = (total, bar = 20) => { let side = (total - bar) / 2; const out = []; if (side <= 0) return out; for (const p of [25, 20, 15, 10, 5, 2.5, 1.25]) while (side >= p - 1e-9) { out.push(p); side -= p; } return out; };
  const supersetKey = name => { const m = /^([A-D])[1-3] /.exec(name); return m ? m[1] : null; };
  const groups = names => { const out = []; names.forEach((n, i) => { const k = supersetKey(n), last = out[out.length - 1]; if (k && last && supersetKey(names[last[last.length - 1]]) === k) last.push(i); else out.push([i]); }); return out; };
  return { swapMinutes, importParse, importMapLift, importSlug, HYROX_STATIONS, HYROX_OPEN, hyroxTargets, hyroxPredict, hyroxPredictSim, hyroxSimCount, hyroxBrick, hyroxGains, hyroxRunsFromLaps, emptySim, roundHalfUp, TIERS, DAYS, CUT, MAINTAIN, kcal, daily, proteinFloor, week, weeklyAverage, fatShareWarning, caffeineMg, showVitaminD, MEALS, mealPlan, preCarbsGkg, roundToStep, epley, estimated1RM, suggestedStart, missedLastWeek, target, resolve, parseTime, formatTime, weekPace, zone2, hardReps, estimateMaxHr, progressionGroup, ZONE2, VO2MAX, INTERVALS, bands, paceRange, suggest, weeksToTarget, label, warmup, plates, supersetKey, groups };
})();
if (typeof module !== 'undefined') module.exports = Engine;

/* Adaptation: mirrors engine Adapt.kt */
const Adapt = (() => {
  const round = (x, step) => Math.floor(x / step + 0.5) * step;
  const nextSetLoad = (kg, missedBy, step = 2.5) => missedBy <= 0 ? null : round(kg * (missedBy >= 3 ? 0.90 : 0.95), step);
  function tdee(weeks) { const ok = weeks.filter(w => w.daysLogged >= 4 && w.avgKcal > 800).sort((a, b) => a.week - b.week); const est = []; for (let i = 1; i < ok.length; i++) { const a = ok[i - 1], b = ok[i]; if (b.week !== a.week + 1) continue; est.push((a.avgKcal + b.avgKcal) / 2 - (b.avgWeight - a.avgWeight) * 7700 / 7); } if (!est.length) return null; const last = est.slice(-3), w = [1, 2, 3].slice(-last.length); return { kcal: Math.round(last.reduce((s, v, i) => s + v * w[i], 0) / w.reduce((a, b) => a + b)), weeksUsed: last.length }; }
  const intakeFor = (tdee, bw, ratePct) => Math.round(tdee - bw * ratePct / 100 * 7700 / 7);
  const carbDelta = (planAvg, target) => Math.max(-100, Math.min(100, Math.round((target - planAvg) / 4)));
  const runLoad = (minutes, type) => minutes * ({ ZONE2: 1, EASY: 1, LONG: 1, THRESHOLD: 1.5, TEMPO: 1.5 }[String(type || '').toUpperCase()] ?? (type ? 2 : 0));
  const liftLoad = sets => sets * 1.5;
  const acwr = loads => { if (loads.length < 2) return null; const prev = loads.slice(0, -1).slice(-4); const mean = prev.reduce((a, b) => a + b) / prev.length; return mean <= 0 ? null : loads[loads.length - 1] / mean; };
  const acwrLabel = r => r < 0.8 ? 'undertraining' : r <= 1.3 ? 'sweet spot' : r <= 1.5 ? 'caution' : 'spike';
  const smooth = (v, alpha = 0.6) => { let s = 0; return v.map((x, i) => (s = i === 0 ? x : alpha * x + (1 - alpha) * s)); };
  return { nextSetLoad, tdee, intakeFor, carbDelta, runLoad, liftLoad, acwr, acwrLabel, smooth };
})();
if (typeof module !== 'undefined') module.exports.Adapt = Adapt;

/* Readiness: mirrors engine Readiness.kt */
const Readiness = (() => {
  function score(sleepH, hrv, hrvBase, rhr, rhrBase, soreness) {
    const parts = []; let total = 0, weight = 0; const add = (name, v, w) => { const c = Math.max(0, Math.min(100, v)); parts.push([name, Math.round(c)]); total += c * w; weight += w; };
    if (sleepH != null) add('Sleep', 100 * Math.min(1, sleepH / 7.5) - (sleepH < 6 ? 10 : 0), 0.4);
    if (hrv != null && hrvBase > 0) add('HRV', 70 + (hrv / hrvBase - 1) * 150, 0.3);
    if (rhr != null && rhrBase > 0) add('Resting HR', 85 - (rhr - rhrBase) * 5, 0.2);
    if (soreness != null) add('Soreness', 110 - soreness * 20, 0.2);
    const s = weight === 0 ? 70 : Math.round(total / weight); const label = s >= 75 ? 'ready' : s >= 55 ? 'steady' : 'ease off';
    const advice = s >= 75 ? 'Go as planned.' : s >= 55 ? 'Train as planned, stop a rep short of failure, skip the finisher if it drags.' : 'Keep the main lifts, drop one set per accessory, run easy instead of hard.';
    return { score: s, label, advice, parts };
  }
  return { score };
})();
if (typeof module !== 'undefined') module.exports.Readiness = Readiness;

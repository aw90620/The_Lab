// Same worked examples as engine/src/test (BUILD_PLAN.md). Run: node web/engine.test.js
const E = require('./engine.js'); const fs = require('fs');
const athx = JSON.parse(fs.readFileSync(__dirname + '/plans/athx.json')), fb = JSON.parse(fs.readFileSync(__dirname + '/plans/fullbody.json'));
let n = 0; const eq = (a, b, msg) => { n++; if (JSON.stringify(a) !== JSON.stringify(b)) { console.error('FAIL', msg, 'got', JSON.stringify(a), 'want', JSON.stringify(b)); process.exitCode = 1; } };
const bw = 95, cut = E.CUT;
eq(E.daily(bw, 'VERY_HIGH', cut), { p: 209, c: 523, f: 76 }, 'vh'); eq(E.kcal(E.daily(bw, 'VERY_HIGH', cut)), 3612, 'vh kcal');
eq([ 'HIGH', 'MODERATE', 'REST'].map(t => E.kcal(E.daily(bw, t, cut))), [3040, 2801, 2562], 'tiers'); eq(E.proteinFloor(bw, cut), 171, 'floor');
const map = { MON: 'HIGH', TUE: 'VERY_HIGH', WED: 'MODERATE', THU: 'HIGH', FRI: 'HIGH', SAT: 'HIGH', SUN: 'REST' };
const avg = E.weeklyAverage(E.week(bw, cut, map)); eq([avg.kcal, avg.p, avg.c, avg.f, Math.round(avg.fatShare * 100)], [3019, 209, 370, 78, 23], 'avg');
const meals = E.mealPlan(E.daily(bw, 'VERY_HIGH', cut), false); const m = Object.fromEntries(meals.map(x => [x.id, [x.p, x.c, x.f]]));
eq(m.breakfast, [38, 105, 19], 'b'); eq(m.lunch, [42, 115, 19], 'l'); eq(m.pre, [21, 105, 4], 'pre'); eq(m.post, [29, 68, 0], 'post'); eq(m.dinner, [41, 104, 23], 'd'); eq(m.bed, [38, 26, 11], 'bed'); eq(E.preCarbsGkg(meals, bw), 1.1, 'pre gkg');
eq(E.daily(87, 'VERY_HIGH', E.MAINTAIN), { p: 174, c: 566, f: 78 }, 'maintain'); eq(E.caffeineMg(bw), 285, 'caf');
const sq = { start: 80, increment: 2.5, step: 2.5 }; eq([1,2,3,4,5,6].map(w => E.target(athx, sq, w)), [80, 82.5, 85, 87.5, 90, 92.5], 'athx targets'); eq(E.target(athx, sq, 4, 4), 80, 'setup deload');
const bp = { start: 80, increment: 2.5, step: 2.5 }; eq([1,2,3].map(w => E.roundToStep(E.target(athx, bp, w) * 0.625, 2.5)), [50, 52.5, 52.5], 'speed bench');
eq(Math.round(E.epley(100, 5) * 10) / 10, 116.7, 'epley'); eq(Math.round(E.estimated1RM([{ kg: 20, reps: 5, done: true }], 95) * 10) / 10, 134.2, 'pu 1rm'); eq(E.suggestedStart(100, 5, 2.5), 87.5, 'start helper');
eq([1,2,3,4,5,6].map(w => E.formatTime(E.weekPace(28*60, 25*60, w))), ['5:36','5:29','5:22','5:14','5:07','5:00'], 'paces'); eq(E.zone2(190), [130, 150], 'z2'); eq(E.hardReps(190), [171, 181], 'hard');
const ent = (...w) => w.map(([wk, kg]) => ({ week: wk, avgWeight: kg }));
eq(E.suggest(ent([1,95],[2,94.8],[3,94.4]), 'CUT', 87, null)[0].grams, -50, 'slow'); eq(E.suggest(ent([1,95],[2,93.8],[3,92.6]), 'CUT', 87, null)[0].grams, 50, 'fast'); eq(E.suggest(ent([1,95],[2,94.3],[3,93.6]), 'CUT', 87, null)[0].type, 'keep', 'ok');
eq(E.suggest(ent([9,88],[10,87.4],[11,86.9]), 'CUT', 87, null)[0].type, 'maintain', 'switch'); eq(Math.round(E.weeksToTarget(ent([1,95],[2,94.3],[3,93.6],[4,92.9]), 87) * 10) / 10, 8.4, 'proj');
const fsq = fb.lifts.find(l => l.id === 'sq'); eq([1,2,3,4,5,6].map(w => E.target(fb, fsq, w)), [102.5, 105, 107.5, 96.25, 110, 110], 'v5 squat'); eq(E.target(fb, fb.lifts.find(l => l.id === 'cp'), 4), 73.75, 'v5 cp deload');
const thu = fb.days.find(d => d.day === 'THU'); const cp6 = E.resolve(fb, thu.exercises.find(e => e.id === 'cp'), 6, {}); eq([cp6.test, cp6.sets, cp6.targetKg], [true, 1, 85], 'cp test');
const bp4 = E.resolve(fb, thu.exercises.find(e => e.id === 'bp'), 4, {}); eq([bp4.sets, bp4.reps, bp4.targetKg], [2, '4', 95], 'bp deload');
eq(E.resolve(fb, fb.days.find(d => d.day === 'SAT').exercises.find(e => e.id === 'pb'), 6, {}).skipped, true, 'pb skip');
const b = E.bands(23*60, 195); eq([E.paceRange(b.easyPace), b.easyHrMax, E.paceRange(b.thresholdPace), b.thresholdHr, E.paceRange(b.intervalPace), b.intervalHr], ['5:56–6:26/km', 150, '4:51–4:58/km', [166,177], '4:26–4:31/km', [176,185]], 'bands');
eq(E.groups(['A1 x', 'A2 y', 'Front squat', 'D1 a', 'D2 b', 'D3 c']), [[0,1],[2],[3,4,5]], 'groups'); eq(E.plates(102.5), [25, 15, 1.25], 'plates'); eq(E.warmup(100, false), { kg: 60, reps: 5, label: '60%' }, 'warmup');
console.log(`${n} checks, ${process.exitCode ? 'FAILED' : 'all passed'}`);
{ const A = require('./engine.js').Adapt; const eq = (a, b, m) => { if (JSON.stringify(a) !== JSON.stringify(b)) { console.error('FAIL', m, a, b); process.exit(1); } };
  eq([A.nextSetLoad(100, 0), A.nextSetLoad(100, 1), A.nextSetLoad(100, 3), A.nextSetLoad(82.5, 2)], [null, 95, 90, 77.5], 'nextSet');
  const t = A.tdee([{ week: 1, avgWeight: 95, avgKcal: 2800, daysLogged: 7 }, { week: 2, avgWeight: 94.5, avgKcal: 2800, daysLogged: 7 }, { week: 3, avgWeight: 94, avgKcal: 2800, daysLogged: 6 }]);
  eq([t.kcal, t.weeksUsed, A.intakeFor(3350, 94, 0.75), A.carbDelta(2800, 2575)], [3350, 2, 2575, -56], 'tdee');
  eq([A.runLoad(30, 'INTERVALS'), A.runLoad(40, 'ZONE2'), A.acwr([100, 100, 125]), A.acwrLabel(1.6)], [60, 40, 1.25, 'spike'], 'load');
  eq(A.smooth([95, 94, 93.666666]).map(x => Math.round(x * 100) / 100), [95, 94.4, 93.96], 'smooth'); console.log('adapt checks pass'); }
{ const R = require('./engine.js').Readiness; const g = R.score(8, 60, 55, 50, 52, 1), b = R.score(5, 40, 55, 60, 52, 4); if (!(g.score >= 85 && g.label === 'ready' && b.score < 55 && b.label === 'ease off' && R.score(null, null, null, null, null, null).score === 70)) { console.error('FAIL readiness', g, b); process.exit(1); } console.log('readiness checks pass'); }

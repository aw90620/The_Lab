const G = require('./garmin.js'); let n = 0; const eq = (a, b, m) => { n++; if (JSON.stringify(a) !== JSON.stringify(b)) { console.error('FAIL', m, a, b); process.exit(1); } };
const a = G.tcx('<TrainingCenterDatabase><Activities><Activity Sport="Running"><Id>2026-12-21T07:05:00.000Z</Id><Lap><TotalTimeSeconds>1500.0</TotalTimeSeconds><DistanceMeters>5000.0</DistanceMeters><Calories>300</Calories><AverageHeartRateBpm><Value>150</Value></AverageHeartRateBpm></Lap></Activity></Activities></TrainingCenterDatabase>')[0];
eq([a.distanceKm, a.seconds, a.avgHr, a.paceSecPerKm, a.isRun], [5, 1500, 150, 300, true], 'tcx');
const g = G.gpx('<gpx><trk><type>running</type><trkseg><trkpt lat="51.5" lon="-0.1"><time>2026-12-21T07:00:00Z</time><extensions><ns3:hr>140</ns3:hr></extensions></trkpt><trkpt lat="51.509" lon="-0.1"><time>2026-12-21T07:05:00Z</time><extensions><ns3:hr>160</ns3:hr></extensions></trkpt></trkseg></trk></gpx>')[0];
eq([Math.round(g.distanceKm * 100) / 100, g.seconds, g.avgHr], [1, 300, 150], 'gpx');
const c = G.csv('Activity Type,Date,Favorite,Title,Distance,Calories,Time,Avg HR\nRunning,2026-12-21 07:05:00,false,"London Running",5.02,310,00:25:10,151\nStrength Training,2026-12-20 18:00:00,false,Gym,0,200,00:50:00,110\n');
eq([c.length, c[0].isRun, c[0].seconds, G.runA(c[0], false), G.runA(c[0], true)], [2, true, 1510, '25:10', '25.2'], 'csv');
const le = v => [v & 255, (v >> 8) & 255, (v >> 16) & 255, (v >>> 24) & 255];
const body = [0x40, 0, 0, 18, 0, 5, 253, 4, 0x86, 7, 4, 0x86, 9, 4, 0x86, 16, 1, 2, 5, 1, 0, 0, ...le(1000000), ...le(1500000), ...le(500000), 152, 1];
const bytes = new Uint8Array([12, 0x10, 0, 0, ...le(body.length), 46, 70, 73, 84, ...body, 0, 0]);
const f = G.fit(bytes)[0]; eq([f.distanceKm, f.seconds, f.avgHr, f.isRun, f.startUtc], [5, 1500, 152, true, 631065600 + 1000000 - 1500], 'fit');
eq(G.parse('x.fit', bytes).length, 1, 'parse fit'); console.log(n, 'garmin checks pass');

{ const laps = [[1, 258], [0.4, 180], [1, 267], [0.4, 182], [1, 269], [0.4, 185], [1, 281], [0.4, 180], [1, 268]].map(([d, s]) => ({ distanceKm: d, seconds: s, avgHr: null, paceSecPerKm: Math.round(s / d) })); const r = G.score(laps, 1, 265, 270); eq([r.reps.length, r.reps.map(x => x.verdict), r.on], [5, ['fast', 'on', 'on', 'slow', 'on'], 3], 'score'); eq(G.races(1500)[1].seconds, 3127, 'riegel'); eq(G.sleepDebt(7, 7), 3.5, 'debt');
  const t = G.tcx('<TrainingCenterDatabase><Activities><Activity Sport="Running"><Id>2026-12-21T07:05:00.000Z</Id><Lap StartTime="x"><TotalTimeSeconds>268.0</TotalTimeSeconds><DistanceMeters>1000.0</DistanceMeters><Calories>60</Calories></Lap><Lap StartTime="y"><TotalTimeSeconds>180.0</TotalTimeSeconds><DistanceMeters>400.0</DistanceMeters><Calories>20</Calories></Lap></Activity></Activities></TrainingCenterDatabase>')[0]; eq([t.laps.length, t.laps[0].paceSecPerKm], [2, 268], 'tcx laps'); console.log('laps/predict checks pass'); }

// Corre el código REAL de la página de crianza (sin navegador) con un stock de breeders.txt y guarda lo que elige,
// para que los tests del mod comprueben que el motor de Java da exactamente lo mismo.
// Uso: node tools/paridad.js "<carpeta diosesmonwiki>" "<breeders.txt>"
// Escribe src/test/resources/crianza/breeders.txt (anónimo) y src/test/resources/crianza/paridad.json
const fs = require('fs'), path = require('path'), vm = require('vm');
const [wiki, txt] = process.argv.slice(2);
if (!wiki || !txt) { console.error('Uso: node tools/paridad.js <wiki> <breeders.txt>'); process.exit(1); }
const outDir = path.join(__dirname, '..', 'src', 'test', 'resources', 'crianza');
fs.mkdirSync(outDir, {recursive: true});

// Stock anónimo: sin jugador y con ids inventados (siempre los mismos para el mismo archivo)
let k = 0;
const ids = {};
const anon = fs.readFileSync(txt, 'utf8').split(/\r?\n/).filter(l => !/^#\s*jugador:/i.test(l)).map(l => {
  if (l.startsWith('#') || !l.trim()) return l;
  const c = l.split('|'); if (c.length < 7) return l;
  const id = c[6].trim(); ids[id] = ids[id] || '00000000-0000-0000-0000-' + String(++k).padStart(12, '0');
  c[6] = ' ' + ids[id] + ' '; return c.join('|');
}).join('\n');
fs.writeFileSync(path.join(outDir, 'breeders.txt'), anon);

// Un navegador de mentira: lo justo para que carguen los scripts
function el(){ const e = {innerHTML: '', textContent: '', hidden: false, disabled: false, value: '', title: '', dataset: {}, style: {}, files: null,
  classList: {add(){}, remove(){}, toggle(){}, contains(){ return false; }}, setAttribute(){}, getAttribute(){ return null; }, removeAttribute(){},
  addEventListener(){}, removeEventListener(){}, appendChild(x){ return x; }, insertAdjacentHTML(){}, remove(){}, focus(){}, click(){},
  querySelector(){ return el(); }, querySelectorAll(){ return []; }, closest(){ return null; }, getBoundingClientRect(){ return {height: 0, width: 0}; },
  firstElementChild: null, offsetParent: null, scrollTop: 0, clientHeight: 0, parentNode: null};
  return e; }
const store = {};
const ctx = {console, Math, JSON, Date, Object, Array, Set, Map, String, Number, Promise, RegExp, Infinity, NaN, parseInt, parseFloat, isNaN,
  setTimeout: () => 0, clearTimeout(){}, requestAnimationFrame: () => 0, MutationObserver: class { observe(){} },
  localStorage: {getItem: k => store[k] ?? null, setItem: (k, v) => { store[k] = String(v); }, removeItem: k => { delete store[k]; }},
  location: {hash: '', protocol: 'file:', pathname: '/crianza/index.html', search: ''}, history: {replaceState(){}},
  addEventListener(){}, fetch: () => Promise.reject(new Error('sin red')), navigator: {}};
ctx.document = {querySelector: () => el(), querySelectorAll: () => [], getElementById: () => el(), createElement: () => el(),
  addEventListener(){}, head: el(), body: el(), activeElement: null, fonts: null, documentElement: el()};
ctx.window = ctx; ctx.self = ctx; vm.createContext(ctx);
const run = f => { try { vm.runInContext(fs.readFileSync(path.join(wiki, f), 'utf8'), ctx, {filename: f}); } catch (e) { console.error('Error en', f, e.message, String(e.stack || '').split(String.fromCharCode(10)).slice(1, 6).join(' | ')); } };
['crianza/js/config.js', 'crianza/js/datos.js', 'crianza/js/motor.js', 'crianza/js/utilidades.js', 'crianza/js/configurador.js', 'crianza/js/stock-pc.js',
 'crianza/js/resultados.js', 'pokedex/datos.js', 'pokedex/datos-extra.js', 'js/safari.js', 'crianza/js/safari-rec.js', 'crianza/js/app.js', 'crianza/js/crianza-pc.js']
  .forEach(run);
run('datos/safari.js');
// El Safari como lo deja cargarSafari (con los iniciales muy raros que agrega a mano)
vm.runInContext(`(function(){ const zonas = window.SAFARI_POKEMON || [];
  const linea = (...l) => l.flatMap(i => [i, i + 1, i + 2]).map(id => ({id, rare: true, ur: true}));
  const EXTRA = {selva: linea(1, 152, 252, 387, 495, 650), igneas: linea(4, 155, 255, 390, 498, 653), rio: linea(7, 158, 258, 393, 501, 656)};
  Object.entries(EXTRA).forEach(([zid, l]) => { const z = zonas.find(x => x.id === zid); if (!z) return;
    l.forEach(e => { const ya = z.pokemon.find(p => p.id === e.id); if (ya) Object.assign(ya, e); else z.pokemon.push(Object.assign({}, e)); }); });
  const porId = {}; zonas.forEach(z => z.pokemon.forEach(p => (porId[p.id] = porId[p.id] || []).push({zona: z, rare: !!p.rare || !!p.ur, ur: !!p.ur})));
  SAFARI = {zonas, porId, nombres: {}, huevos: {}};
})();`, ctx);

// Casos: especies de tu stock con hembra (o sin sexo) de su familia y varias cadenas
const S = ['PS', 'Ataque', 'Defensa', 'Ataque Especial', 'Defensa Especial', 'Velocidad'];
const conjuntos = [
  {PS: 31, Ataque: 31, Defensa: 31},
  {PS: 31, Defensa: 31, 'Defensa Especial': 31, Velocidad: 31},
  {PS: 31, Ataque: 31, Defensa: 31, 'Defensa Especial': 31, Velocidad: 31},
  {PS: 31, 'Ataque Especial': 31, Defensa: 31, 'Defensa Especial': 31, Velocidad: 31},
  {PS: 31, Ataque: 31, Defensa: 31, 'Ataque Especial': 31, 'Defensa Especial': 31, Velocidad: 31},
  {PS: 31, 'Ataque Especial': 31, Defensa: 31, 'Defensa Especial': 31, Velocidad: 0, Ataque: 0},
  {Ataque: 31, Velocidad: 0, PS: 31}
];
const lista = vm.runInContext('leerTxtPC(' + JSON.stringify(anon) + ').lista', ctx);
const especies = [...new Set(lista.filter(b => (b.t === 'B' || b.t === 'U') && b.g !== 'M').map(b => vm.runInContext('lineaDe(' + b.dex + ').slice(-1)[0]', ctx)))]
  .filter(d => d && vm.runInContext('!LEGENDARIO.has(' + d + ') && !SOLO_MACHO.has(' + d + ') && ' + d + ' !== 132', ctx)).sort((a, b) => a - b);
vm.runInContext('STOCK_PC = {activo: true, origen: "archivo", fecha: "", jugador: "", lista: leerTxtPC(' + JSON.stringify(anon) + ').lista}; invMode = "r";', ctx);
const casos = [];
especies.slice(0, 40).forEach((dex, i) => {
  const vals = conjuntos[i % conjuntos.length];
  const r = vm.runInContext(`(function(){
    PCPLAN = {}; SLOT = 'a'; SLOTS = []; HEMBRA_FIJA = {}; PLANPC_C = {k: null, v: null}; PLAN_KEY = '';
    spId = ${dex}; spName = PDX[${dex}] ? PDX[${dex}].n : '#${dex}'; spFrom = null; rare = false;
    val = ${JSON.stringify(vals)}; N = Object.keys(val).length; ord = [...STATS]; spMas = []; spStat = STATS.filter(s => val[s] != null).slice(-1)[0];
    hembraAuto();
    const pp = planPC();
    crearPlan();
    const p = PCPLAN[SLOT], cam = {};
    if (p) p.nodos.forEach(n => { cam[n.id] = caminoDe(p, n.id); });
    const asig = {}; if (p) Object.entries(p.asig).forEach(([id, u]) => { asig[cam[id]] = u; });
    return {dex: ${dex}, val, spStat, spMas, plan: pp.PLAN, picks: pp.picks, hembra: pp.hembra ? {id: pp.hembra.b ? pp.hembra.b.id : null, set: pp.hembra.set} : null,
      asig, cambio: p ? Object.keys(p.cambio).sort() : [], fijo: p && p.fijo ? p.fijo.PLAN : null};
  })()`, ctx);
  casos.push(r);
});
fs.writeFileSync(path.join(outDir, 'paridad.json'), JSON.stringify(casos, null, 1));
console.log('casos:', casos.length, '· especies con hembra:', especies.length);

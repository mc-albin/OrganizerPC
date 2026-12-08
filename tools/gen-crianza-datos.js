// Genera los datos de crianza que usa el mod a partir de los mismos archivos que la página de la wiki:
//   pokedex/datos.js + pokedex/datos-extra.js  →  especies.tsv  (número, nombre, grupos huevo, preevolución, captura, sexo, stats)
//   datos/safari.js (o mapa-safari/spawns-respaldo.js)  →  safari.tsv  (número y si sale común en alguna zona)
// Uso: node tools/gen-crianza-datos.js "<carpeta diosesmonwiki>"
const fs = require('fs'), path = require('path'), vm = require('vm');
const wiki = process.argv[2];
if (!wiki) { console.error('Falta la carpeta de la wiki'); process.exit(1); }
const out = path.join(__dirname, '..', 'src', 'main', 'resources', 'assets', 'organizerpc', 'crianza');
fs.mkdirSync(out, {recursive: true});
const ctx = {window: {}}; ctx.window.window = ctx.window; vm.createContext(ctx);
const run = f => vm.runInContext(fs.readFileSync(path.join(wiki, f), 'utf8'), ctx, {filename: f});
run('pokedex/datos.js'); run('pokedex/datos-extra.js');
const PDX = {};
(ctx.window.POKEDEX || []).forEach(p => { PDX[p.i] = p; });
// Igual que safari-rec.js: las especies bloqueadas toman sus datos de datos-extra.js
Object.values(ctx.window.POKEDEX_EXTRA || {}).forEach(x => { if (x && x.i && (!PDX[x.i] || PDX[x.i].lock)) PDX[x.i] = Object.assign({}, PDX[x.i], x, {lock: 1}); });
const clean = s => String(s == null ? '' : s).replace(/[\t\n\r]/g, ' ');
const filas = ['# i\tn\te\tv\tcr\tgr\ts\tlock'];
Object.keys(PDX).map(Number).sort((a, b) => a - b).forEach(i => { const p = PDX[i];
  filas.push([i, clean(p.n), (p.e || []).join(','), p.v || 0, p.cr || 0, p.gr == null ? 4 : p.gr, (p.s || []).join(','), p.lock ? 1 : 0].join('\t')); });
fs.writeFileSync(path.join(out, 'especies.tsv'), filas.join('\n') + '\n');

// Safari: igual que js/safari.js (cargarSafari), con los iniciales muy raros que agrega a mano
const sctx = {window: {}}; sctx.window.window = sctx.window; vm.createContext(sctx);
const sf = fs.existsSync(path.join(wiki, 'datos/safari.js')) ? 'datos/safari.js' : 'mapa-safari/spawns-respaldo.js';
vm.runInContext(fs.readFileSync(path.join(wiki, sf), 'utf8'), sctx);
const zonas = sctx.window.SAFARI_POKEMON || [];
const linea = (...l) => l.flatMap(i => [i, i + 1, i + 2]).map(id => ({id, rare: true, ur: true}));
const EXTRA = {selva: linea(1, 152, 252, 387, 495, 650), igneas: linea(4, 155, 255, 390, 498, 653), rio: linea(7, 158, 258, 393, 501, 656)};
Object.entries(EXTRA).forEach(([zid, l]) => { const z = zonas.find(x => x.id === zid); if (!z) return;
  l.forEach(e => { const ya = z.pokemon.find(p => p.id === e.id); if (ya) Object.assign(ya, e); else z.pokemon.push(Object.assign({}, e)); }); });
const porId = {};
zonas.forEach(z => z.pokemon.forEach(p => (porId[p.id] = porId[p.id] || []).push(!!p.rare || !!p.ur)));
const sfil = ['# i\tcomun (1 = sale común en alguna zona)'];
Object.keys(porId).map(Number).sort((a, b) => a - b).forEach(i => sfil.push(i + '\t' + (porId[i].some(r => !r) ? 1 : 0)));
fs.writeFileSync(path.join(out, 'safari.tsv'), sfil.join('\n') + '\n');
// Reglas de especie de la página (crianza/js/datos.js): bebés, evoluciones, un solo sexo, sin género, legendarios…
const rctx = {}; vm.createContext(rctx);
vm.runInContext(fs.readFileSync(path.join(wiki, 'crianza/js/datos.js'), 'utf8')
  + '\n;this.__r = {BABY, EVO, EVOG, SOLO_MACHO: [...SOLO_MACHO], SOLO_HEMBRA: [...SOLO_HEMBRA], TWIN, TWIN_F, SIN_GENERO: [...SIN_GENERO],'
  + ' LEGENDARIO: [...LEGENDARIO], EGG_SG, EGG_BREEDER, BLOQUEAR_SOLO_HEMBRA, QUICK};', rctx);
fs.writeFileSync(path.join(out, 'reglas.json'), JSON.stringify(rctx.__r));
console.log('especies:', filas.length - 1, '· safari:', sfil.length - 1, '(' + sf + ') · reglas.json');

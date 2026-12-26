// Petit serveur d'essai (sans dépendance), utilisé uniquement par les tests Playwright sur 127.0.0.1 :
// sert le build Angular et relaie /api vers le backend, comme le fait Caddy en production.
import { createReadStream, existsSync, statSync } from 'node:fs';
import { createServer, request } from 'node:http';
import { extname, resolve, sep } from 'node:path';

const PORT = Number(process.env.E2E_WEB_PORT ?? 4300);
const BACKEND = new URL(process.env.E2E_BACKEND_URL ?? 'http://127.0.0.1:8081');
const ROOT = resolve(import.meta.dirname, '../dist/frontend/browser');
const INDEX = resolve(ROOT, 'index.html');
const TYPES = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css',
  '.jpg': 'image/jpeg', '.png': 'image/png', '.ico': 'image/x-icon', '.json': 'application/json' };
// En-têtes de réponse du backend relayés tels quels (liste fermée : pas de redirection, pas d'en-tête arbitraire)
const RELAYED = ['content-type', 'content-length', 'content-disposition', 'cache-control'];

/** Requête /api relayée au backend fixe : seul le chemin est repris, jamais l'hôte. */
function proxy(req, res, target) {
  const headers = Object.create(null);
  for (const name of ['content-type', 'content-length', 'authorization', 'accept', 'x-forwarded-for']) {
    if (typeof req.headers[name] === 'string') headers[name] = req.headers[name];
  }
  headers.host = BACKEND.host;
  const p = request({ protocol: BACKEND.protocol, hostname: BACKEND.hostname, port: BACKEND.port,
    path: target.pathname + target.search, method: req.method, headers }, r => {
    const out = Object.create(null);
    for (const name of RELAYED) {
      if (typeof r.headers[name] === 'string') out[name] = r.headers[name];
    }
    res.writeHead(r.statusCode ?? 502, out);
    r.pipe(res);
  });
  p.on('error', () => { res.writeHead(502); res.end(); });
  req.pipe(p);
}

/** Fichier du build demandé, ou index.html (routes Angular) ; jamais en dehors du dossier du build. */
function staticFile(pathname) {
  let decoded;
  try { decoded = decodeURIComponent(pathname); } catch { return INDEX; }
  const file = resolve(ROOT, '.' + decoded);
  if (!file.startsWith(ROOT + sep) || !existsSync(file) || statSync(file).isDirectory()) return INDEX;
  return file;
}

createServer((req, res) => {
  const target = new URL(req.url ?? '/', BACKEND);
  if (target.origin !== BACKEND.origin) { res.writeHead(400); res.end(); return; }
  if (target.pathname.startsWith('/api/')) { proxy(req, res, target); return; }
  const file = staticFile(target.pathname);
  res.writeHead(200, { 'Content-Type': TYPES[extname(file)] ?? 'application/octet-stream' });
  createReadStream(file).pipe(res);
}).listen(PORT, '127.0.0.1', () => console.log(`Serveur d'essai sur http://127.0.0.1:${PORT}`));

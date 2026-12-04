// Petit serveur d'essai (sans dépendance) : sert le build Angular et relaie /api vers le backend,
// comme le fait Caddy en production.
import { createReadStream, existsSync, statSync } from 'node:fs';
import { createServer, request } from 'node:http';
import { extname, join, normalize, resolve } from 'node:path';

const PORT = Number(process.env.E2E_WEB_PORT ?? 4300);
const BACKEND = new URL(process.env.E2E_BACKEND_URL ?? 'http://127.0.0.1:8081');
const ROOT = resolve(import.meta.dirname, '../dist/frontend/browser');
const TYPES = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css',
  '.jpg': 'image/jpeg', '.png': 'image/png', '.ico': 'image/x-icon', '.json': 'application/json' };

createServer((req, res) => {
  if (req.url.startsWith('/api/')) {
    const p = request({ host: BACKEND.hostname, port: BACKEND.port, path: req.url, method: req.method,
      headers: { ...req.headers, host: BACKEND.host } }, r => {
      res.writeHead(r.statusCode, r.headers);
      r.pipe(res);
    });
    p.on('error', () => { res.writeHead(502); res.end(); });
    req.pipe(p);
    return;
  }
  let file = join(ROOT, normalize(decodeURIComponent(req.url.split('?')[0])));
  if (!file.startsWith(ROOT) || !existsSync(file) || statSync(file).isDirectory()) file = join(ROOT, 'index.html');
  res.writeHead(200, { 'Content-Type': TYPES[extname(file)] ?? 'application/octet-stream' });
  createReadStream(file).pipe(res);
}).listen(PORT, '127.0.0.1', () => console.log(`Serveur d'essai sur http://127.0.0.1:${PORT}`));

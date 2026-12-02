import { AngularNodeAppEngine, createNodeRequestHandler, isMainModule, writeResponseToNodeResponse } from '@angular/ssr/node';
import express from 'express';
import { createProxyMiddleware } from 'http-proxy-middleware';
import { resolve } from 'node:path';

const app = express();
const angular = new AngularNodeAppEngine();
const browser = resolve(import.meta.dirname, '../browser');
const target = process.env['API_ORIGIN'] ?? 'http://127.0.0.1:8082';

app.disable('x-powered-by');
app.use(createProxyMiddleware({
  target,
  changeOrigin: true,
  pathFilter: pathname => pathname.startsWith('/api/'),
  proxyTimeout: 10_000
}));
app.use(express.static(browser, { index: false, redirect: false, maxAge: '1h' }));
app.use((req, res, next) => {
  angular.handle(req).then(response => response ? writeResponseToNodeResponse(response, res) : next()).catch(next);
});

if (isMainModule(import.meta.url)) {
  const port = Number(process.env['PORT'] ?? 4000);
  app.listen(port, () => console.log('Vira Rua em http://localhost:' + port));
}

export const reqHandler = createNodeRequestHandler(app);

FROM node:24-bookworm-slim AS build
WORKDIR /workspace
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY angular.json tsconfig.json ./
COPY shared ./shared
COPY storefront ./storefront
COPY admin ./admin
ENV NG_BUILD_MAX_WORKERS=2

FROM build AS storefront-build
RUN npm run build:storefront

FROM build AS admin-build
RUN npm run build:admin

FROM node:24-bookworm-slim AS storefront
WORKDIR /app
ENV NODE_ENV=production PORT=4000
COPY --from=storefront-build /workspace/dist/storefront ./
USER node
EXPOSE 4000
CMD ["node", "server/server.mjs"]

FROM nginx:1.28-alpine AS admin
COPY infrastructure/admin.nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=admin-build /workspace/dist/admin/browser /usr/share/nginx/html

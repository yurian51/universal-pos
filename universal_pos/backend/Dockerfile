# Multi-stage non-root production container for Universal POS Cloud Run Backend
FROM node:22-alpine AS builder
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY tsconfig.json tsconfig.build.json ./
COPY src ./src
RUN npm run build:prod && npm prune --omit=dev

FROM node:22-alpine AS runner
WORKDIR /app
ENV NODE_ENV=production
ENV PORT=8080
RUN addgroup -S upos && adduser -S upos -G upos
COPY --from=builder --chown=upos:upos /app/package.json ./package.json
COPY --from=builder --chown=upos:upos /app/node_modules ./node_modules
COPY --from=builder --chown=upos:upos /app/dist ./dist
COPY --chown=upos:upos sql ./sql
USER upos
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 CMD wget -qO- http://127.0.0.1:8080/health/live || exit 1
CMD ["node", "dist/server.js"]

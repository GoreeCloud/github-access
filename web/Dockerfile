FROM node:24-bookworm-slim@sha256:57701ab7c5e907b8a28c043c4ae5dad66156fc2016bc05602f07d688cf2c0202 AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --ignore-scripts
COPY index.html session.mjs session.test.mjs actions.mjs actions.test.mjs sw.js make-sw.mjs sw.test.mjs server.mjs identity.test.mjs ./
COPY src ./src
COPY public ./public
RUN npm test && npm run build
FROM node:24-bookworm-slim@sha256:57701ab7c5e907b8a28c043c4ae5dad66156fc2016bc05602f07d688cf2c0202
WORKDIR /app
COPY --from=build --chown=node:node /app/dist ./dist
COPY --chown=node:node server.mjs session.mjs actions.mjs ./
USER node
EXPOSE 8780
CMD ["node","server.mjs"]

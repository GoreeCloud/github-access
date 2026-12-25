FROM node:24-bookworm-slim AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --ignore-scripts
COPY index.html session.mjs session.test.mjs actions.mjs actions.test.mjs ./
COPY src ./src
COPY public ./public
RUN npm test && npm run build
FROM node:24-bookworm-slim
WORKDIR /app
COPY --from=build /app/dist ./dist
COPY server.mjs session.mjs actions.mjs ./
USER node
EXPOSE 8780
CMD ["node","server.mjs"]

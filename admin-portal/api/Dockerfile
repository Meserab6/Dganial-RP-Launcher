FROM oven/bun:1.2.22
WORKDIR /app
COPY package.json ./
RUN bun install --production
COPY server.ts ./
ENV NODE_ENV=production
EXPOSE 3000
CMD ["bun", "run", "server.ts"]

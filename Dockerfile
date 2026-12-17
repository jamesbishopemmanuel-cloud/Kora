FROM node:22-alpine

ENV NODE_ENV=production
WORKDIR /app

COPY backend/package.json ./package.json
RUN npm install --omit=dev --no-audit --no-fund

COPY backend/ ./

EXPOSE 3000
CMD ["npm", "start"]

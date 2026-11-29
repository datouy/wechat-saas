FROM node:22-alpine AS build
WORKDIR /app
ARG VITE_BASE=/mobile/
ARG VITE_API_BASE=/api
ARG VITE_DEFAULT_TENANT=t-default
ARG VITE_ALLOW_MOCK_LOGIN=false
ENV VITE_BASE=$VITE_BASE \
    VITE_API_BASE=$VITE_API_BASE \
    VITE_DEFAULT_TENANT=$VITE_DEFAULT_TENANT \
    VITE_ALLOW_MOCK_LOGIN=$VITE_ALLOW_MOCK_LOGIN
COPY package*.json .npmrc ./
RUN npm ci
COPY . .
RUN npm run build:h5

FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/build/h5 /usr/share/nginx/html
EXPOSE 80

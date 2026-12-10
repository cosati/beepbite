# syntax=docker/dockerfile:1
# Build this image on the desktop, never on the Pi (see docs/deployment.md).
# The React build does not depend on the CPU, so it runs on the build machine's own platform.
# Only the nginx stage uses the target platform (linux/arm64 for the Pi), and it runs no
# commands, so no emulation is needed. The nginx site config is mounted from deploy/nginx.conf.

FROM --platform=$BUILDPLATFORM node:22-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:1.27-alpine
COPY --from=build /src/dist /usr/share/nginx/html

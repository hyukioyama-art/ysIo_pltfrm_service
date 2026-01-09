# syntax=docker/dockerfile:1

# Build do container SEM Android SDK: empacota o APK já gerado no workspace.
# Pré-requisito: app/build/outputs/apk/debug/app-debug.apk existir.

FROM alpine:3.20 AS artifact
WORKDIR /artifact
COPY app/build/outputs/apk/debug/app-debug.apk ./MyApplication-debug.apk
CMD ["sh", "-c", "ls -lah /artifact && tail -f /dev/null"]

# Saída: servir o APK via HTTP
FROM nginx:alpine AS http
COPY app/build/outputs/apk/debug/app-debug.apk /usr/share/nginx/html/MyApplication-debug.apk
RUN printf '%s\n' '<!doctype html><meta charset="utf-8"><h1>APK</h1><a href="/MyApplication-debug.apk">Download MyApplication-debug.apk</a>' > /usr/share/nginx/html/index.html
EXPOSE 80

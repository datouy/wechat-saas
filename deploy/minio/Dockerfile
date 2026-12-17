FROM golang:1.24-alpine AS build

ARG MINIO_COMMIT=9e49d5e7a648f00e26f2246f4dc28e6b07f8c84a
ARG MINIO_SHORT_COMMIT=9e49d5e7a648
ARG MINIO_SOURCE_SHA256=45521908307306E925C98D629E1C17D78C8B72B6EE242B1BFB1409F7D8EE5841
ARG MINIO_VERSION=DEVELOPMENT.2025-10-15T17-29-55Z

RUN apk add --no-cache ca-certificates curl
WORKDIR /src

RUN curl -fsSL --retry 3 --connect-timeout 15 \
      "https://codeload.github.com/minio/minio/tar.gz/${MINIO_COMMIT}" \
      -o /tmp/minio.tar.gz \
    && echo "${MINIO_SOURCE_SHA256}  /tmp/minio.tar.gz" | sha256sum -c - \
    && tar -xzf /tmp/minio.tar.gz --strip-components=1 \
    && rm /tmp/minio.tar.gz

RUN CGO_ENABLED=0 go build -tags kqueue -trimpath -o /out/minio \
      -ldflags "-s -w \
        -X github.com/minio/minio/cmd.Version=${MINIO_VERSION} \
        -X github.com/minio/minio/cmd.ReleaseTag=${MINIO_VERSION} \
        -X github.com/minio/minio/cmd.CopyrightYear=2025 \
        -X github.com/minio/minio/cmd.CommitID=${MINIO_COMMIT} \
        -X github.com/minio/minio/cmd.ShortCommitID=${MINIO_SHORT_COMMIT}" .

FROM alpine:3.22

RUN apk add --no-cache ca-certificates curl \
    && addgroup -S -g 10001 minio \
    && adduser -S -D -H -u 10001 -G minio minio \
    && mkdir -p /data /licenses \
    && chown -R minio:minio /data

COPY --from=build /out/minio /usr/local/bin/minio
COPY --from=build /src/LICENSE /licenses/LICENSE

ENV HOME=/tmp \
    MC_CONFIG_DIR=/tmp/.mc

USER minio
EXPOSE 9000 9001
VOLUME ["/data"]
HEALTHCHECK --interval=10s --timeout=5s --start-period=10s --retries=10 \
  CMD curl -fsS http://127.0.0.1:9000/minio/health/live || exit 1
ENTRYPOINT ["minio"]
CMD ["server", "/data", "--console-address", ":9001"]

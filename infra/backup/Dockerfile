FROM postgres:17-alpine
RUN apk add --no-cache restic
COPY backup.sh /backup.sh
ENTRYPOINT ["sh", "/backup.sh"]

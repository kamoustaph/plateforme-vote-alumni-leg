FROM postgres:16-alpine
RUN apk add --no-cache rclone tzdata
ENV TZ=Africa/Dakar
COPY backup.sh /usr/local/bin/backup.sh
RUN chmod +x /usr/local/bin/backup.sh
ENTRYPOINT ["/usr/local/bin/backup.sh"]

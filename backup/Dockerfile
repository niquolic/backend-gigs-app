# Daily backup of the database: see docs/backup.md.
# The major version must be at least the one of the database: an older pg_dump refuses to read it.
FROM postgres:19-alpine
COPY --chmod=0755 backup.sh /usr/local/bin/backup.sh
# Checks the certificate of the database, on top of the encryption.
ENV PGSSLMODE=verify-full PGSSLROOTCERT=system PGCONNECT_TIMEOUT=30
# PostgreSQL refuses to run as root, and the check of the backup starts one.
USER postgres
ENTRYPOINT ["/usr/local/bin/backup.sh"]

# RC6 staging changes

Use only after local checks. Never use the live V16 database or import personal records for public demos. Use a separate database with synthetic data. The RC6 API Dockerfile is for the local demo. On Linux the supplied systemd service launches the JAR with Caddy, and Redis can run in its own container.

* The prod profile expects a readable PEM CA file and an explicit JDBC URL with exactly the two options shown in staging.env.example, in that order. The password goes in the private environment file. Configure an exact HTTPS frontend origin on the same site as the API.
* Prod migration defaults to off. Use an already migrated V18 schema. Only for an intentionally isolated empty staging database, temporarily set APP_STAGING_MIGRATE=true and APP_MIGRATION_APPROVAL=STAGING in the host file to initialize it. Check the database target independently before starting. Remove both overrides after successful initialization and restart. Do not use this switch on the live database.
* Use either a separate authenticated TLS Redis endpoint with REDIS_SSL=true and APP_ALLOW_LOOPBACK_REDIS=false or the Linux local option below. Changing endpoints invalidates old sessions and resets rate-limit state.
* Local option requires a trusted single-user Linux VM. Generate a unique random Redis password on the VM and store it only in the protected staging.env. Put a Redis ACL entry in /etc/dukaankhata/redis.acl using the SHA-256 digest of exactly that password without a newline. Format: user default on #<64-lowercase-hex> ~* &* +@all -@dangerous +info. Replace the entire placeholder including brackets. Make it readable by the image's redis user and restrict other access. Validate the ACL with the app before release. Start with docker compose -f deploy/compose.redis.yml up -d. This container uses host networking with Redis bound to IPv4 loopback only. Never open port 6379 externally. Sessions and throttles are volatile. Set a memory alert before the 128 MiB limit.
* Testing and artifact delivery are automated. No cloud deployment, paid resources or external Git repository are created by this package. Replace template domains and configure DNS before using Caddy.

# AWS staging runbook

Use a private staging environment with synthetic shop data. This setup assumes one Linux VM with systemd, Java 25 at /usr/bin/java, Python 3, Bash, util-linux, GNU coreutils and Caddy on the same host. PostgreSQL and Redis are separate services. Confirm the monthly price and transfer, address, backup, tax and database charges against your ₹1,000 budget before provisioning. A 512 MB host has no demonstrated headroom here. Start testing on a 1 GB or larger host when affordable. No resources have been purchased.

## Prepare

1. On a Lightsail or EC2 test instance restrict SSH to your administrator address. Restrict staging ingress to approved testers where feasible. Only the reverse proxy should be reachable over HTTP and HTTPS. Block external access to 8080, PostgreSQL and Redis on both IPv4 and IPv6. Set up staging DNS and TLS. If access is private, arrange a compatible DNS challenge or use an existing trusted certificate.
2. Set up an unprivileged system account and group named dukaan. Create /opt/dukaankhata and /opt/dukaankhata/releases as root-owned 0755 directories. Install health.py there and the three .service/.timer files under /etc/systemd/system. Use a root-owned 0600 /etc/dukaankhata/staging.env populated from staging.env.example. Keep secrets out of Git and shell history. Supply the PostgreSQL provider CA for verify-full and the dedicated Redis option described above. Use the same site for the HTTPS frontend and API. Never combine dev and prod.
3. Replace api.example.org in the Caddyfile and shop.example.org in CORS_ALLOWED_ORIGINS. Only use this template with one trusted local proxy connecting from 127.0.0.1. Validate with caddy validate --config /etc/caddy/Caddyfile and review existing routes before reload. Do not overwrite unrelated virtual hosts. Review DNS and certificate issuance. Do not expose private actuator endpoints.
4. Run the isolated suite and restore rehearsal. For a staged upgrade, take an encrypted, access-controlled backup using the database provider. Restore to an isolated database and compare financial totals and stock. Confirm migration privileges, disk space and V17 index creation time. Never run verification/recovery.sh on a shared or live database.

## Stage a verified build

Use the JAR from a successful trusted build and verify its digest against that release's SHA256SUMS. Run from the trusted deploy folder with your own paths. The promotion script starts Spring, which can migrate the configured database.

~~~bash
sudo systemctl daemon-reload
sudo bash promote.sh /path/to/verified.jar EXPECTED_64_CHARACTER_SHA256
sudo systemctl enable dukaankhata.service
sudo systemctl enable --now dukaankhata-check.timer
sudo systemctl status dukaankhata.service
sudo journalctl -u dukaankhata-check.service -n 10
~~~

Enable the service and timer only after successful promotion. If startup fails, the script normally leaves the service stopped. A failed deployment may already have applied Flyway. Restore the matching database snapshot before reverting incompatible releases. Only if a prior JAR has been proven schema-compatible, setting DK_SCHEMA_COMPATIBLE=yes for promotion permits restarting that previous artifact on failed health. Do not revert to a writer that fails to advance generations while newer readers are active. A JAR rollback does not restore data. Rehearse interruption and rollback before release.

## Observe

- Verify external HTTPS health, secure cookie flags, owner isolation, the 900-second idle timeout, logout, password rotation and separate proxy client identities. Check that the direct API port is unreachable externally.
- Read aggregate lines with journalctl -u dukaankhata.service. Production logs HTTP request counts, 5xx counts, mean response time, heap use and Hikari waiters each minute. A pool value of -1 means the gauge is unavailable. No customer identifiers are used in these metrics.
- Start investigation after repeated failed health checks, persistent 5xx responses, mean request latency over 1 second, heap at least 85 percent or a waiting connection. These are initial operational thresholds. Compare with measured latency percentiles and host memory. The timer writes locally only. Connect your approved alerting service and verify that a test outage and recovery are delivered.
- On a problem inspect the service, memory and disk, then PostgreSQL pool and Redis connectivity. Keep authentication enforced. Pause releases if data cannot be reconciled. Preserve a timeline and use synthetic IDs for troubleshooting.

References
- https://docs.aws.amazon.com/lightsail/latest/userguide/understanding-firewall-and-port-mappings-in-amazon-lightsail.html
- https://caddyserver.com/docs/automatic-https
- https://docs.spring.io/spring-boot/reference/actuator/metrics.html
- https://www.postgresql.org/docs/current/app-pgrestore.html

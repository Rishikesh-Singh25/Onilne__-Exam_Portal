# Deployment checklist

## Before exposing the service

1. **Rotate the old database password and JWT signing secret.** Previous revisions
   committed them. Removing them from the current source does not remove Git history.
   Generate new, unrelated secrets in your hosting platform's secret manager. A
   signing secret can be generated with `openssl rand -base64 48`. Never paste it
   into source, screenshots, tickets or commits. Rotation signs all existing users out.
   History rewriting is not part of this change; it would require a separate decision
   and coordination with anyone who has cloned the repository.
2. Choose a region, domain, hosting platform and MySQL 8+ service. Keep MySQL private.
   Use `sslMode=VERIFY_IDENTITY` with the provider's trusted CA configuration for a
   remote database. The Compose URL disables TLS only on its isolated local network;
   it is not a remote production database URL.
3. Use a schema-scoped migration account for DDL and a runtime user restricted to
   `SELECT, INSERT, UPDATE, DELETE` on the application's schema. For separated
   migration credentials, Spring Boot supports `SPRING_FLYWAY_USER` and
   `SPRING_FLYWAY_PASSWORD`. Never run the production application as MySQL root.
4. Set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, and optionally `PORT`
   and `DB_POOL_SIZE` (default 10). Inject them; Spring alone does not load `.env`.
   Reserve memory for the OS/database; the example app container limit is 768 MiB.
5. Terminate HTTPS at the trusted edge and block direct public access to port 8080.
   Add HSTS only after HTTPS is working. `deploy/nginx.conf.example` shows body-size
   and per-client rate limits; adapt certificate paths/hostname and run `nginx -t`.
   The default CORS policy rejects other origins. The UI and API must share an origin.
6. Application auth limiting is bounded, in-memory and per instance/IP: default
   30 login/registration requests per minute. It deliberately ignores forwarded
   client IP headers. Behind a proxy, clients share the proxy's app-side bucket:
   tune `AUTH_REQUESTS_PER_MINUTE` for expected aggregate login traffic while keeping
   strict per-client limits at the edge. Across replicas, enforce limits at that
   shared edge; the local limiter alone is not distributed abuse protection.
7. For a fresh installation, bootstrap one admin on **one instance** using
   `BOOTSTRAP_ADMIN_ENABLED=true`, a valid `BOOTSTRAP_ADMIN_EMAIL`, and a strong
   `BOOTSTRAP_ADMIN_PASSWORD`. Verify login, then remove these bootstrap variables.
   Other public registrations are always students. Never publish bootstrap credentials.
8. Run build, backend and frontend tests. Build and scan the exact container image
   for your target architecture; use an immutable tag/digest in hosting. Docker is
   required for this verification. The repository CI builds the container but does
    not deploy it or constitute a vulnerability-free certification.
9. **Resolve the dependency release gate in [security-review.md](security-review.md).**
   The retained Spring Boot 3.5 line has outstanding vendor advisories. Passing
   functional tests is not approval to expose this release publicly.

## Existing database: explicit, backed-up upgrade

**Do not point tests at the existing database. Do not enable Hibernate schema update.**

1. Take an encrypted backup and verify it restores into an isolated database. Stop
   all old application instances and block new attempts during the migration.
2. Audit existing admin accounts. Old public registration allowed anyone to become
   an admin. Keep only independently verified admins; do not assume existing roles
   are trustworthy just because the endpoint is now fixed.
3. Compare the restored schema to `V1__initial_schema.sql`. Flyway baselining is
   permission to assume that schema; it does not verify every existing constraint.
   Review missing uniqueness/FKs and inconsistent records before continuing.
4. Audit duplicates; do not delete rows automatically:

   ```sql
   SELECT attempt_id, question_id, COUNT(*)
   FROM answers GROUP BY attempt_id, question_id HAVING COUNT(*) > 1;
   SELECT student_id, exam_id, COUNT(*)
   FROM exam_attempts WHERE status = 'IN_PROGRESS'
   GROUP BY student_id, exam_id HAVING COUNT(*) > 1;
   ```

   Resolve each duplicate with an explicit decision about the student's intended
   answer/attempt and dependent results. V2 intentionally fails on duplicate answers.
5. Old timestamps were written in the old server's local timezone. New timestamps
   are UTC. With a DBA, identify that old timezone and convert existing `start_time`,
   `submit_time` and all `created_at` columns to UTC **once**, on the restored copy
   first. Do not blindly treat local timestamps as UTC. Decide how to finish any
   in-progress assessments during maintenance; deadlines in V2 are derived from the
   stored start time and exam duration. Review previously changed answer keys too.
6. On the audited restored copy, set `DB_BASELINE_ON_MIGRATE=true` for **one startup**.
   This records V1 as the baseline and applies V2. Validate record counts, scores,
   constraints, deadlines and login. Remove this flag immediately afterwards.
7. Repeat the proven process against production during maintenance. Keep all old
   instances stopped: old binaries are not safe with the new exam rules. Baseline
   mode must remain disabled on subsequent deployments.

MySQL DDL is not transactional. A failed migration may have partially changed the
schema. Stop, inspect and restore the tested backup when needed; do not run Flyway
`repair`, discard history, drop columns or rerun statements blindly.

## Release checks and operations

- Require passing GitHub CI for `main` through branch protection (repository setting).
  Do not enable force pushes. Dependabot proposes dependency updates weekly.
- Check `/actuator/health/readiness` before sending traffic. Liveness does not
  depend on database connectivity; readiness does. Only health is publicly exposed.
- Test admin login, student registration/login, draft creation, questions, publishing,
  answer saving, refresh/resume, expiry, submission and result ownership in staging.
  Test a longer exam with your selected session lifetime. Retakes are currently allowed.
- Load-test at the expected simultaneous-student count in staging. The database
  serializes starts for one exam and serializes writes per attempt. No capacity/SLA
  claim is made by the functional tests. Monitor database pool wait, 5xx errors,
  expiry-worker failures/backlog, response latency, disk and backup age.
- Schedule encrypted backups, retention and restore drills outside the app. Decide
  student-data retention/deletion rules and access controls before onboarding users.
- Keep clocks synchronized. All app instances must share the same JWT secret and
  database, run UTC, and use this release. The expiry worker is safe to run on more
  than one instance because grading uses row locks and one unique result per attempt.
- Graceful shutdown waits 30 seconds; configure hosting termination grace above
  that. Never use automatic schema rollback. After a schema change, restore to a
  tested compatible release/database backup rather than blindly rolling binaries back.
- Session storage is readable by same-origin scripts. Keep the strict CSP, avoid
  third-party scripts, and maintain short sessions. Tokens are renewed at exam start;
  opening a new browser session requires login. Password reset/email verification,
  institutional SSO, proctoring and one-attempt-only policies are not implemented.

These files prepare the application for a controlled staging/release process. They
do not provision hosting, TLS, secrets, backups or monitoring automatically.

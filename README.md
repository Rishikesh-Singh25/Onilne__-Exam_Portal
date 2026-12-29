# Online Exam Portal

Spring Boot 3.5 / Java 17+ / MySQL exam portal with a same-origin HTML/JS frontend.
Use Java 21 LTS for deployment. No Node dependencies are needed at runtime.

## Checks

```sh
./mvnw -B verify
node --test tests/frontend.test.cjs
```

On Windows use `mvnw.cmd`. Tests use a disposable H2 database by default, never the
configured application database. To test MySQL, point `TEST_DB_URL`,
`TEST_DB_USERNAME`, and `TEST_DB_PASSWORD` at a **disposable** schema: the tests
delete their fixture tables. CI runs the same suite with H2 and MySQL 8.4.

## Local application

Create an empty MySQL 8 database and a dedicated database user. Set these environment
variables in the shell (or your IDE run configuration), then run `./mvnw spring-boot:run`:

| Variable | Purpose |
| --- | --- |
| `DB_URL` | JDBC URL, e.g. `jdbc:mysql://localhost:3306/exam_portal?serverTimezone=UTC` |
| `DB_USERNAME`, `DB_PASSWORD` | Credentials for that schema, not a shared root account |
| `JWT_SECRET` | Independently generated random secret, at least 32 bytes |
| `BOOTSTRAP_ADMIN_ENABLED` | `true` for the first single-instance startup only |
| `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` | First admin credentials (password: at least 12 characters, at most 72 UTF-8 bytes) |

Flyway creates a **new, empty** schema. Existing databases need the explicit upgrade
procedure in [deployment.md](docs/deployment.md); do not bypass that check.
Open `http://localhost:8080`. Public registration is student-only. Disable bootstrap
and remove its password after the admin is created. Bootstrap never promotes an
existing student, resets an account, or changes an existing admin.

The application fails startup if required credentials or a suitable signing secret
are missing. Spring Boot does not read `.env` automatically.

## Docker Compose

Copy `.env.example` to `.env`, replace the placeholder values with new secrets, and
set the bootstrap variables for the first run. Then:

```sh
docker compose up --build -d
docker compose logs -f app
```

The application is bound to **127.0.0.1:8080**, not the public internet. MySQL is not
published to the host. This Compose stack is a single-host starting point; TLS,
backups, edge rate limiting and monitoring are deployment requirements, not included
services. Never run `docker compose down -v` on a database you need to keep.

## Exam rules

- Only drafts without attempts can be edited or deleted. Unpublish hides an exam
  from new attempts, but does not unlock content once any attempt exists.
- An exam needs questions and passing marks no greater than its total. Maximum:
  500 questions, 10,000 marks per question, and 1,440 minutes. Published duration
  must also fit `JWT_EXPIRATION_MS` with one minute reserved for submission.
- Starting/resuming an exam renews the access token. Default session lifetime is
  one hour; set `JWT_EXPIRATION_MS` appropriately (at most 24 hours) **before**
  publishing longer exams. Tokens are kept in session storage, not persistent local storage.
- Concurrent starts resume one active attempt. Students can retake a completed
  exam; unlimited retakes preserve the original project's behaviour.
- Saves and submission lock the attempt row. Submission is idempotent: retrying
  returns the existing result. Only the student's own attempts/results are accessible.
- Deadlines and new timestamps are UTC. Saved selections survive refresh. The server
  finalizes expired attempts in batches of 250, normally within 15 seconds; closing
  the browser does not pause an exam. A backlog may take multiple scan intervals.

## Deployment

See [the deployment and existing-database checklist](docs/deployment.md).
Outstanding dependency advisories and the public-release gate are recorded in
[the security review](docs/security-review.md); passing tests alone is not release approval.
Readiness: `/actuator/health/readiness`; liveness: `/actuator/health/liveness`.
Health responses expose status only. Deployment is intentionally separate from building.

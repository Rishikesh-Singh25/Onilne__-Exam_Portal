# Dependency review and release gate

Reviewed on 2026-12-29 using OSV's Maven advisory database and the runtime
dependency list. This is a point-in-time dependency review, not a penetration test
or a certification. Re-scan the final application and container before release.
The final scan covered 83 runtime dependencies and retained 10 distinct advisory
IDs, listed below; no advisories were returned for the patched Tomcat, Jackson or
Log4j artifacts at review time.

## Compatible updates applied

- Spring Boot 3.5.16 with Flyway 11.20.3 and JJWT 0.13.0.
- Override the Boot BOM's Tomcat with 10.1.63, Jackson BOM with 2.21.10, and
  Log4j BOM with 2.25.6 to include subsequent compatible security patches.
- Keep these overrides until a supported platform BOM includes equivalent fixes;
  review them on every platform upgrade rather than removing them blindly.

## Outstanding advisory review

The retained public Spring Boot 3.5 / Framework 6.2 / Security 6.5 versions still
match advisories. No newer public patch in those lines was listed on Maven Central
at review time. A major platform migration is not silently included in this change.

| Advisory | Current application configuration and remaining action |
| --- | --- |
| [GHSA-qrf8-rpgm-gx6r](https://osv.dev/vulnerability/GHSA-qrf8-rpgm-gx6r) | Security uses explicit path matchers and a deny-all fallback, not Boot `EndpointRequest` or `PathRequest`. Retain that boundary and recheck routing after upgrades. |
| [GHSA-53cv-4frm-9p27](https://osv.dev/vulnerability/GHSA-53cv-4frm-9p27) | The application uses servlet MVC on Tomcat, not the Jetty reactive adapter. |
| [GHSA-549f-4rpc-3rw9](https://osv.dev/vulnerability/GHSA-549f-4rpc-3rw9) | No server-rendered escaped error views are used. Validation errors are JSON, and browser rendering escapes text. |
| [GHSA-96vf-qc2m-7q49](https://osv.dev/vulnerability/GHSA-96vf-qc2m-7q49) | API bodies use Jackson `@RequestBody` DTOs rather than user-supplied Spring property-path binding. Reassess if form/model binding is introduced. |
| [GHSA-cqhh-73qg-8434](https://osv.dev/vulnerability/GHSA-cqhh-73qg-8434), [GHSA-j9f9-w8pj-32f8](https://osv.dev/vulnerability/GHSA-j9f9-w8pj-32f8) | No functional SSE endpoints or SSE view fragments are implemented. |
| [GHSA-pc63-qcmh-9cmg](https://osv.dev/vulnerability/GHSA-pc63-qcmh-9cmg) | No XSLT views or implicit server-side view rendering are configured. |
| [GHSA-jvvm-h938-83p5](https://osv.dev/vulnerability/GHSA-jvvm-h938-83p5) | No `ELRequestMatcher` properties are bound from input. Do not introduce expression-based request matchers from user input. |
| [GHSA-vj7f-9q44-g5xv](https://osv.dev/vulnerability/GHSA-vj7f-9q44-g5xv) | The library remains flagged. Authentication uses BCrypt through Spring and signed JWTs through JJWT; this review does not certify all affected library paths as unreachable. Require a supported patched dependency plan or a security owner's explicit documented assessment before public release. |
| [GHSA-j78m-9g88-c867](https://osv.dev/vulnerability/GHSA-j78m-9g88-c867) | The application only parses signed claims with a verification key; it configures no JWE decryption key. No fixed JJWT release was listed at review time. Keep JWE/decompression out of the authentication flow and recheck upstream before release. |

These configuration observations are not global suppressions and do not remove
the advisories from dependency scanners. Before public deployment, use a supported
patched Spring platform (or vendor-maintained patches), or have a security owner
formally review and accept each remaining finding with a dated remediation plan.
Do not treat this repository synchronization as that acceptance.

## Other mandatory release work

- Rotate the database password and JWT secret previously committed in Git history.
- Audit legacy administrator accounts and rehearse the documented database upgrade
  on a restored backup, never on the live database first.
- Verify the target container, HTTPS edge, rate limits, backups, restore process,
  monitoring and expected concurrent-student load in staging.
- GitHub CI builds and tests; it does not deploy or approve a public release.

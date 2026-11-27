# MediSium Verification and Deployment Status

**Status: READY WITH DOCUMENTED LIMITATIONS for local demo; NOT READY for production deployment.**

This report replaces earlier status claims that were not supported by a running PostgreSQL-backed test run or a real application startup. The local demo was built and launched against an isolated PostgreSQL cluster. No external deployment, publication, push, or production database change was made.

## Verified environment and database isolation

- Java: Temurin 21.0.9.
- Maven wrapper: Maven 3.9.16.
- Test database: PostgreSQL 18.6 at `127.0.0.1:55435/medisium_test`.
- Demo database: PostgreSQL 18.6 at `127.0.0.1:55435/medisium`.
- Both databases are in the project-local PostgreSQL cluster configured by `MEDISIUM_LOCAL_DEMO_DATA_DIR` and `MEDISIUM_LOCAL_DEMO_PORT`; the scripts verify the cluster's data directory and port before use. Tests cannot fall back to the regular PostgreSQL port or to H2.
- The existing Windows PostgreSQL service and its data directory were not used or modified. The project's `.env` was not edited, is ignored by Git, and its secret values were not printed in this report.

The previous test run reported green while using H2. The test-specific H2 overrides have been removed. The integration test profile now requires the three `MEDISIUM_TEST_DB_*` values, uses PostgreSQL and Flyway, and the local test script verifies that the final URL is exactly the isolated `medisium_test` database.

## Build and tests

| Check | Result | Evidence |
|---|---|---|
| Java/Maven wrapper | PASS | Java 21.0.9 and Maven 3.9.16 independently reported by the installed JDK and `mvnw.cmd`. |
| Maven package | PASS | `start-local-demo.ps1` completed `mvnw.cmd -q -DskipTests package`; the resulting JAR launched. |
| Backend and integration tests | PASS | `test-local.ps1` completed with **41 tests, 0 failures, 0 errors, 0 skipped** against PostgreSQL 18.6 on port 55435. |
| Rendered frontend views | PASS | The test suite includes 8 `FrontendViewTests` for login/recovery/registration, management pages, navigation, stylesheet delivery, and OTP-related view behavior. |
| Frontend JavaScript syntax | PASS | `node --check` passed for `app.js`, `login.js`, `register.js`, and `ambulance.js`. |
| Separate npm frontend build | NOT CONFIGURED | The project has no standalone frontend build; the root npm `test` entry is still a placeholder. Thymeleaf/CSS/JS are served by Spring Boot. |
| n8n workflow syntax | PASS, static only | Workflow JSON parsed and each embedded Code node passed JavaScript syntax compilation. |
| n8n/email end-to-end | NOT VERIFIED | No local n8n executable or listener and no usable Header Auth or SMTP credential were available. |

The test run exercised ambulance APIs, application context loading, billing calculations, email OTP delivery logic, test-datasource identity, rendered frontend views, hospital CRUD/reference safety, patient/doctor record isolation, password encoding and policy, after-commit webhook behavior, OTP challenges, password recovery, persistent role access, registration, and scheduling.

The test command was `PowerShell: .\test-local.ps1` from `backend`; the script exited **0** after its Maven wrapper test run. The package command was `PowerShell: .\start-local-demo.ps1`; packaging succeeded and the script remained attached to the running demo process. The JavaScript checks were four separate `node --check <file>` commands and each exited **0**.

## Local demo startup and smoke check

`start-local-demo.ps1` packaged and started Spring Boot with Java 21.0.9 and the `dev` profile. The startup log confirmed:

- PostgreSQL 18.6 connection to the isolated `medisium` database on port 55435.
- Flyway successfully applied migrations V1 and V2.
- Hibernate initialized against PostgreSQL.
- Tomcat started on port **8081** and Spring Boot reported `Started BackendApplication`.

HTTP smoke checks returned:

- `GET http://127.0.0.1:8081/login` → **200**
- `GET http://127.0.0.1:8081/css/app.css` → **200**
- `GET http://127.0.0.1:8081/js/login.js` → **200**

The server was left running for local review. The previous demo-seeder password-validation failure did not occur during this startup. The demo profile now explicitly overrides its H2 defaults to use the isolated PostgreSQL cluster, Flyway migrations, and schema validation.

## Application findings addressed

- Added the Flyway PostgreSQL database module so migrations recognize PostgreSQL 18.
- Removed hardcoded H2 datasource overrides from test configuration; required test-only PostgreSQL environment variables prevent silent fallback to personal or production data.
- Updated the test launcher to start/verify the isolated cluster, wait for readiness, verify its identity, prepare only its `medisium` and `medisium_test` databases, and run tests against `medisium_test`.
- Made the local demo launcher explicitly select PostgreSQL properties because the ordinary `dev` profile defaults to H2.
- Added the missing n8n callback for API-created appointments and kept both API and UI notifications after transaction commit.
- Added tests for after-commit behavior and API appointment-to-webhook metadata.
- Replaced the malformed legacy n8n workflow with a Webhook → payload validation → SMTP confirmation → JSON response flow. The workflow export contains no real credentials and remains inactive pending credential setup.
- Inspected patient/doctor portal authorization and tested hospital/doctor/receptionist/patient route restrictions and account access through the PostgreSQL-backed integration suite.

Webhook delivery is still best-effort: it is called after commit and immediate failures are retried/logged, but there is no durable outbox to re-deliver events after a process restart or a prolonged n8n outage. The current in-memory duplicate suppression is also not a durable exactly-once guarantee.

## Files updated for this verification

- `backend/pom.xml`
- `backend/local-demo-common.ps1`
- `backend/src/main/resources/application-dev.properties`
- `backend/src/main/resources/application-test.properties`
- `backend/src/test/resources/application-test.properties`
- `backend/src/main/java/MEDISIUM/N8nWebhookService.java`
- `backend/src/main/java/MEDISIUM/AppointmentController.java`
- `backend/src/main/java/MEDISIUM/api/AppointmentApiController.java`
- `backend/src/test/java/MEDISIUM/AmbulanceApiTests.java`
- `backend/src/test/java/MEDISIUM/BackendApplicationTests.java`
- `backend/src/test/java/MEDISIUM/EnvCheckTest.java`
- `backend/src/test/java/MEDISIUM/FrontendViewTests.java`
- `backend/src/test/java/MEDISIUM/FullModuleApiCrudTests.java`
- `backend/src/test/java/MEDISIUM/PersistentUserAccessTests.java`
- `backend/src/test/java/MEDISIUM/N8nWebhookServiceTests.java` (new)
- `backend/src/test/java/MEDISIUM/PortalRecordIsolationTests.java` (new)
- `ops/n8n/workflows/medisium-appointment-confirmation.json`
- `ops/n8n/README.md` (new)
- `DEPLOYMENT.md`
- `docs/FINAL_STATUS_REPORT.md`

The workspace currently has no Git commits and reports the source tree as untracked, so Git cannot provide a trustworthy tracked-file diff. No files were staged or committed.

## Remaining work before production

1. Import the workflow into the intended n8n installation, attach a Header Auth credential matching the local backend secret, configure approved SMTP credentials, activate the workflow, and verify a synthetic appointment end to end.
2. Decide whether email OTP is enabled in production and provide tested provider credentials through deployment secrets. The local OTP challenge and password-recovery behavior passed integration tests; this does not prove delivery by an actual mail provider.
3. Review transfer and retention of patient name, email, appointment time, doctor, and appointment reason through n8n and SMTP. Use only approved services for real patient data.
4. Configure production PostgreSQL, HTTPS, external secret management, backups/restore tests, monitoring, and operational access controls. Perform security, privacy, load, and user-acceptance reviews.
5. Replace the placeholder npm test script or formally keep frontend verification within Maven tests; there is no separate frontend build pipeline today.

## Local test and demo commands

Run these in PowerShell from the backend folder:

```powershell
.\test-local.ps1
.\start-local-demo.ps1
```

The test and demo instructions, cluster-isolation behavior, and credential setup are documented in [DEPLOYMENT.md](../DEPLOYMENT.md) and [ops/n8n/README.md](../ops/n8n/README.md).

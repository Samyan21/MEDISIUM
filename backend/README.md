# MediSium

MediSium is a Spring Boot hospital management demo with Thymeleaf screens and JSON APIs for patient, doctor, department, appointment, medical-record, prescription, billing, and ambulance workflows.

## Requirements

- Java 21
- Maven 3.9+
- PostgreSQL 18 (or a compatible supported PostgreSQL server)

## Configure local environment

The application reads passwords from environment variables; do not put them in `application.properties`, source control, screenshots, or shared logs.

Set these variables in the PowerShell session that starts the app. Replace the placeholders with the values for your local database and demo accounts:

```powershell
$env:MEDISIUM_DB_PASSWORD = '<PostgreSQL password>'
$env:MEDISIUM_HOSPITAL_PASSWORD = '<hospital demo password>'
$env:MEDISIUM_PATIENT_PASSWORD = '<patient demo password>'
$env:MEDISIUM_OTP_CONSOLE_ENABLED = 'true'
```

Optional username variables default to `admin` and `patient`:

```powershell
$env:MEDISIUM_HOSPITAL_USERNAME = 'admin'
$env:MEDISIUM_PATIENT_USERNAME = 'patient'
```

The first startup creates persistent administrator and patient accounts in PostgreSQL, storing passwords with BCrypt hashes. Existing accounts are never reset from environment variables on later starts. Set strong, distinct passwords before first startup. Optional `MEDISIUM_DOCTOR_USERNAME`, `MEDISIUM_DOCTOR_PASSWORD`, and `MEDISIUM_RECEPTIONIST_USERNAME`, `MEDISIUM_RECEPTIONIST_PASSWORD` seed staff accounts once. Administrators can create and enable/disable accounts at `/admin/users`; the account roles are administrator, doctor, receptionist, and patient.

After a correct password, a six-digit one-time code is required before a session is authenticated. In local development, `MEDISIUM_OTP_CONSOLE_ENABLED=true` sends the generated code to the backend terminal. Codes are hashed in the session, expire after five minutes, allow five attempts, and have a 60-second resend cooldown with at most three resends. Console delivery is disabled by default and rejected in production profiles. Do not expose the development console or use it on an internet-facing deployment. Configure a real delivery provider before enabling production authentication.

To deliver sign-in, registration, and password-reset codes by email, set `MEDISIUM_OTP_EMAIL_ENABLED=true`, `MEDISIUM_MAIL_HOST`, `MEDISIUM_MAIL_PORT`, `MEDISIUM_MAIL_USERNAME`, `MEDISIUM_MAIL_PASSWORD`, and `MEDISIUM_OTP_FROM` in `.env` or the launching terminal. The local launcher honors this opt-in, validates that the sender is not an example or reserved address, and disables console OTP when email is enabled. Keep the flag `false` for the local terminal-code demo until a real sender and SMTP provider are configured. Add and maintain each account's real email at `/admin/users` (or set the corresponding `MEDISIUM_ADMIN_EMAIL`, `MEDISIUM_PATIENT_EMAIL`, `MEDISIUM_DOCTOR_EMAIL`, and `MEDISIUM_RECEPTIONIST_EMAIL` before those accounts are first seeded). SMTP delivery is implemented, but this project does not send a live email during tests.

The login page links to `/forgot-password`. A user can request a code by username or registered email and set a new password after verification. Reset codes are hashed in the session, expire after five minutes, allow five attempts, and use the same resend limits as sign-in OTP. The response does not reveal whether an account exists. Local console delivery can be used for a development demo; configure email before using recovery outside local development.

The local database URL and username default to `jdbc:postgresql://127.0.0.1:5432/medisium` and `postgres`. Set `SPRING_DATASOURCE_URL` and `SPRING_DATASOURCE_USERNAME` for another database. Development uses Hibernate `ddl-auto=update`; the production profile validates the schema after Flyway migrations. Back up important databases before deploying schema changes.

## Start PostgreSQL

Start the PostgreSQL 18 service from an elevated PowerShell window when the Windows service is configured correctly:

```powershell
Start-Service postgresql-x64-18
```

If the Windows service is stopped, a local development server can be started manually with `pg_ctl`:

```powershell
& 'C:\Program Files\PostgreSQL\18\bin\pg_ctl.exe' start `
  -D 'C:\Program Files\PostgreSQL\18\data' `
  -l 'C:\Program Files\PostgreSQL\18\data\log\manual-start.log' -w
```

Check readiness with:

```powershell
& 'C:\Program Files\PostgreSQL\18\bin\pg_isready.exe' -h 127.0.0.1 -p 5432
```

## Run the app

For an isolated local demo, open the `backend` folder in VS Code and run this in its PowerShell terminal:

```powershell
powershell.exe -ExecutionPolicy Bypass -File .\start-local-demo.ps1
```

The script reads `.env` without printing its values, builds the app, and starts a separate PostgreSQL 18 cluster under the ignored `target/local-postgres` folder on `127.0.0.1:55433` by default. It creates only the local demo databases `medisium` and `medisium_test`; it does not use or change the installed PostgreSQL data directory. The isolated cluster uses the PostgreSQL password in `.env`. The demo administrator is created from the configured hospital account credentials and its first one-time code is printed in the same terminal. Open [http://127.0.0.1:8081/login](http://127.0.0.1:8081/login). The hospital, doctor, and patient portals are separated by Spring Security roles. Stop only this demo cluster with `powershell.exe -ExecutionPolicy Bypass -File .\stop-local-demo.ps1`.

Patient and doctor sign-in accounts must be linked to exactly one profile using the same email address. Create the profile and account with matching email addresses from the hospital workspace before testing those portals. Patient booking, cancellation, rescheduling, and check-in are scoped to the signed-in patient's linked profile; doctor appointment actions are scoped to the linked doctor profile.

The public ambulance request page is [http://127.0.0.1:8081/ambulance/request](http://127.0.0.1:8081/ambulance/request). Browser location access requires a user-approved permission prompt and a supported device/browser. A request is only submitted after the browser returns a GPS fix. Hospital dispatch is at `/ambulances`; a private tracking link is created per request. This demo does not contact or dispatch a real ambulance service.

## APIs

See [API.md](API.md) for endpoint methods, access requirements, CSRF handling, scheduling rules, and ambulance tracking behavior. `/api/health` is a public readiness endpoint.

## Test

Run the suite against the isolated PostgreSQL test database from the VS Code terminal:

```powershell
powershell.exe -ExecutionPolicy Bypass -File .\test-local.ps1
```

The script creates `medisium_test` if needed and keeps it separate from the local demo database. Integration tests are configured to target `medisium_test`; do not point the test profile at a database containing user data. The suite covers application startup, account and role rules, CRUD dependencies, ambulance dispatch/tracking, OTP behavior and email composition, scheduling, billing arithmetic, and Thymeleaf views. Tests do not send live SMTP messages.

## Deploy with Docker

The repository includes a Java 21 container image, Docker Compose deployment, and a PostgreSQL 18 service with a persistent named data volume. Copy `.env.example` to `.env`, replace every sample value with unique production secrets and actual SMTP details, then start the stack:

```powershell
Copy-Item .env.example .env
docker compose up --build -d
```

The app is available on `http://localhost:8081/login` by default. Set `MEDISIUM_HTTP_PORT` to change the host port. The `/api/health` endpoint returns `UP` only when PostgreSQL accepts a connection; use it as the platform readiness probe. Put the app behind an HTTPS reverse proxy for public access; the production profile marks session cookies secure and honors forwarded headers.

For a new deployment, set `MEDISIUM_BOOTSTRAP_ENABLED=true` in `.env` for the first start and supply a unique strong `MEDISIUM_HOSPITAL_PASSWORD`. The administrator is created once; existing accounts are never overwritten. Set bootstrap back to `false` after confirming admin access. A patient demo account is created only when `MEDISIUM_PATIENT_PASSWORD` is supplied. Production starts with `SPRING_PROFILES_ACTIVE=prod`, disables console OTP, requires configured email OTP, and uses Hibernate schema validation.

Flyway creates the initial schema on a fresh database. For an existing non-empty database without Flyway history, Flyway records the current schema as baseline version 1 and Hibernate validates it; it does not replay the initial migration or delete rows. Take a database backup before the first deployment and resolve any validation failure before serving traffic.

For a platform that builds Java directly, package with `mvn -B package` and run `java -jar target/backend-0.0.1-SNAPSHOT.jar`. Configure `SPRING_PROFILES_ACTIVE=prod`, `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `MEDISIUM_DB_PASSWORD`, `MEDISIUM_OTP_FROM`, `MEDISIUM_MAIL_HOST`, `MEDISIUM_MAIL_PORT`, `MEDISIUM_MAIL_USERNAME`, and `MEDISIUM_MAIL_PASSWORD` in the host's secret manager. Keep `MEDISIUM_BOOTSTRAP_ENABLED=false` after initial account creation. Do not deploy with console OTP or without HTTPS.

## Configuration and known limits

- PostgreSQL connection secrets and demo passwords are supplied through environment variables.
- Local development and production use Flyway with Hibernate schema validation. The local demo disables the secure-cookie flag for localhost; production requires HTTPS, secure session cookies, disabled console OTP, and configured SMTP OTP delivery.
- Accounts are persisted in PostgreSQL and support administrator, doctor, receptionist, and patient roles. Patient and doctor portals resolve their profile through the sign-in account's verified email and fail closed if the match is missing or ambiguous. Hospital-wide CRUD APIs remain restricted to hospital staff.
- SMTP delivery for sign-in OTP and password recovery is configurable. Email transport, sender identity, recipient addresses, and provider credentials still require local setup; SMTP delivery was not live-tested without a real provider account.
- Billing now uses Java `BigDecimal` and PostgreSQL `NUMERIC(12,2)` for charges and totals; the server recalculates totals and validates charge precision.
- Existing database rows are preserved. Do not remove old appointment or clinical data to hide missing-reference issues; inspect and repair those records deliberately.
- This student demo is not a clinical decision system and has not been assessed for regulatory compliance.

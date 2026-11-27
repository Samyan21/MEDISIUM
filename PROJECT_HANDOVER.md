# Medisium Project Handover Document

## Project Overview
Medisium is a comprehensive hospital management system designed to streamline hospital operations through digital transformation. The system provides end-to-end management of patient care, clinical workflows, administrative processes, and resource management.

## Architecture Overview

### System Architecture
Medisium follows a traditional 3-tier architecture:
1. **Presentation Layer**: Server-side rendered Thymeleaf templates with CSS/JavaScript
2. **Application Layer**: Spring Boot microservice with RESTful API controllers
3. **Data Layer**: PostgreSQL database with Hibernate ORM

### Key Architectural Decisions
- **Monolithic Architecture**: Chosen for simplicity and ease of deployment in healthcare environments
- **Server-Side Rendering**: Thymeleaf chosen over SPA frameworks for better SEO, initial load performance, and simpler development
- **RESTful API**: Clean separation between UI and backend services enabling future mobile app development
- **Role-Based Access Control (RBAC)**: Fine-grained permission system aligned with hospital roles
- **OTP Authentication**: Enhanced security for healthcare data access

## Technical Details

### Backend Architecture
```
MEDISIUM (Main Package)
├── api/                    # REST API controllers
│   ├── AmbulanceApiController.java
│   ├── AppointmentApiController.java
│   ├── BillApiController.java
│   ├── DepartmentApiController.java
│   ├── DoctorApiController.java
│   ├── MedicalRecordApiController.java
│   ├── PatientApiController.java
│   ├── PrescriptionApiController.java
│   └── UserAdminApiController.java
├── AmbulanceController.java    # MVC controller for ambulance views
├── AppointmentController.java  # MVC controller for appointment views
├── ApplicationUser.java        # User entity extending UserDetails
├── ApplicationUserDetailsService.java # Custom UserDetailsService
├── ApplicationUserRepository.java     # Spring Data JPA repository
├── Appointment.java            # Appointment entity
├── AppointmentRepository.java  # Spring Data JPA repository
├── BackendApplication.java     # Main Spring Boot application
├── Bill.java                   # Billing entity
├── BillController.java         # MVC controller for billing views
├── BillRepository.java         # Spring Data JPA repository
├── DashboardController.java    # MVC controller for dashboard views
├── DemoUserSeeder.java         # Bootstrap data creator
├── Department.java             # Department entity
├── DepartmentController.java   # MVC controller for department views
├── DepartmentRepository.java   # Spring Data JPA repository
├── DevelopmentOtpDelivery.java # OTP delivery (console or email based on configuration)
├── Doctor.java                 # Doctor entity
├── DoctorController.java       # MVC controller for doctor views
├── DoctorRepository.java       # Spring Data JPA repository
├── LoginController.java        # Login form controller
├── MedicalRecord.java          # Medical record entity
├── MedicalRecordController.java # MVC controller for medical record views
├── MedicalRecordRepository.java # Spring Data JPA repository
├── OtpChallengeService.java    # OTP generation and validation service
├── OtpCodeGenerator.java       # OTP code generation utility
├── OtpDelivery.java            # OTP delivery interface
├── PasswordResetController.java # Password reset controller
├── PasswordResetService.java   # Password reset service
├── Patient.java                # Patient entity
├── PatientController.java      # MVC controller for patient views
├── PatientPortalController.java # Patient portal controller
├── PatientRepository.java      # Spring Data JPA repository
├── Prescription.java           # Prescription entity
├── PrescriptionController.java # MVC controller for prescription views
├── PrescriptionRepository.java # Spring Data JPA repository
├── SchedulingService.java      # Appointment scheduling conflict detection
├── SecurityConfig.java         # Spring Security configuration
├── UserAccountService.java     # User management service
├── UserRole.java               # User role enum (ADMIN, DOCTOR, RECEPTIONIST, PATIENT)
└── UserRoleModelAdvice.java    # Role-based @ModelAttribute advice
```

### Database Schema
The system uses PostgreSQL with the following key tables:

1. **application_users** - System users with authentication details
2. **patient** - Patient demographic and contact information
3. **doctor** - Doctor profiles, specializations, and schedules
4. **department** - Hospital departments and locations
5. **appointment** - Scheduled appointments with patients and doctors
6. **medical_record** - Clinical encounters, diagnoses, and treatments
7. **prescription** - Medications prescribed to patients
8. **bill** - Financial transactions for services rendered
9. **ambulance_requests** - Emergency service requests with tracking

### Key Relationships
- One-to-Many: Department → Doctor
- One-to-Many: Doctor → Appointment, MedicalRecord, Prescription
- One-to-Many: Patient → Appointment, MedicalRecord, Prescription, Bill
- One-to-One: Appointment ↔ MedicalRecord ↔ Prescription ↔ Bill (tightly coupled clinical workflow)
- Many-to-One: AmbulanceRequest → (various entities for tracking)

## Data Flow Examples

### Patient Registration Flow
1. User navigates to /patients/new (GET)
2. PatientController.showNewPatientForm() returns patient form view
3. User submits form (POST) to PatientController.createPatient()
4. Controller validates input and delegates to PatientRepository.save()
5. Hibernate persists to patient table
6. User redirected to patient list view

### Appointment Booking Flow
1. User views doctor availability via AppointmentController.availableSlots()
2. System checks doctor schedule and existing appointments
3. User selects time slot and submits appointment form
4. AppointmentController.create() validates:
   - Patient exists
   - Doctor exists and is available
   - No scheduling conflicts (via SchedulingService)
   - Valid date/time format
5. Appointment saved and related entities updated
6. User redirected to appointment confirmation

### Medical Records Creation Flow
1. After appointment completion, doctor accesses medical records form
2. MedicalRecordController.create() validates:
   - Patient exists
   - Doctor exists  
   - Associated appointment exists and matches patient/doctor
3. Record saved with clinical details
4. Related billing and prescription entities can be created

## Security Implementation

### Authentication Process
1. **Login Attempt**: User submits credentials to /login
2. **Username Validation**: ApplicationUserDetailsService.loadUserByUsername()
3. **Password Verification**: BCryptPasswordEncoder.matches()
4. **OTP Generation**: OtpChallengeService.issue() creates time-based token
5. **OTP Delivery**: DevelopmentOtpDelivery (console or email based on configuration)
6. **OTP Verification**: User submits code to /verify-otp
7. **Session Creation**: Authenticated session stored in HttpSession
8. **Access Control**: SecurityConfig.authorizeHttpRequests() enforces role-based rules

### Authorization Rules
- `/patient/**`: Requires PATIENT role
- `/admin/**`, `/api/admin/**`: Requires ADMIN role
- `/medical-records/**`, `/prescriptions/**`: Requires ADMIN, DOCTOR, or HOSPITAL
- `/appointments/**`, `/ambulances/**`: Requires ADMIN, DOCTOR, RECEPTIONIST, or HOSPITAL
- `/dashboard/**`, `/patients/**`, `/doctors/**`, `/departments/**`, `/billing/**`, `/api/**`: Requires ADMIN, RECEPTIONIST, or HOSPITAL
- All other routes: Require any authenticated role

### Password Security
- Minimum 12 characters
- Requires uppercase, lowercase, and numeric characters
- Maximum 128 characters
- BCrypt hashing with default strength
- Never stored or transmitted in plain text

## Configuration Management

### External Configuration
All configuration externalized to:
- Environment variables (primary)
- application.properties (defaults)
- .env file (local development)

### Key Configuration Areas
1. **Database Connection**: URL, username, password, pool settings
2. **Email Settings**: Host, port, credentials, TLS settings
3. **Security Settings**: Password policies, session timeout, CSRF
4. **Feature Flags**: Bootstrap enabled, OTP delivery methods
5. **Server Settings**: Port, context path, SSL (when configured)

### Environment-Specific Profiles
- **default**: Production-like configuration (requires external PostgreSQL)
- **dev**: Development configuration (H2 in-memory database)

## API Design Principles

### RESTful Endpoints
- Standard HTTP verbs (GET, POST, PUT, DELETE)
- Proper HTTP status codes (200, 201, 400, 401, 403, 404, 409, 500)
- Consistent JSON request/response bodies
- Path parameters for resource identifiers
- Query parameters for filtering and pagination
- Versioning via URL (future consideration: /api/v1/)

### Error Handling
- Global @ControllerAdvice for consistent error responses
- Specific exception types for business logic violations
- Proper HTTP status codes mapped to error conditions
- Error messages suitable for display to end users
- Logging of internal error details for debugging

## Performance Considerations

### Database Optimization
- Proper indexing on frequently queried columns
- Pagination for large result sets
- Efficient joins and query optimization
- Connection pooling (HikariCP)

### Caching
- HTTP caching headers for static assets
- Template compilation caching
- Consideration for Redis/Memcached in high-scale deployments

### Scalability
- Stateless controllers enable horizontal scaling
- Database connection pooling
- Consider read replicas for reporting queries
- Message queues for asynchronous operations (email, notifications)

## Deployment Guide

### Development Setup
1. Install JDK 21+
2. Install Maven 3.6+
3. Clone repository
4. Run: `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`
5. Access: http://localhost:8081
6. Login: Use credentials from DemoUserSeeder (requires env vars)

### Production Deployment
1. Ensure JDK 21+ is installed
2. Configure PostgreSQL database
3. Set environment variables:
   ```
   SPRING_DATASOURCE_URL=jdbc:postgresql://host:port/dbname
   SPRING_DATASOURCE_USERNAME=dbuser
   SPRING_DATASOURCE_PASSWORD=dbpassword
   MEDISIUM_BOOTSTRAP_ENABLED=false
   # ... other required vars
   ```
4. Build package: `./mvnw clean package`
5. Run: `java -jar target/backend-0.0.1-SNAPSHOT.jar`
6. Configure reverse proxy (NGINX/Apache) for SSL and static assets
7. Set up process manager (systemd, supervisor) for automatic restart

### Docker Deployment
1. Copy .env.example to .env and configure values
2. Run: `docker compose up -d`
3. Access: http://localhost:8081
4. For production: Adjust docker-compose.yml for resource limits and restart policies

## Maintenance Procedures

### Database Maintenance
- Regular VACUUM ANALYZE on PostgreSQL
- Monitor index usage and rebuild as needed
- Set up automated logical backups (pg_dump)
- Monitor connection pool usage
- Consider partitioning large tables (appointments, medical records) by date

### Application Maintenance
- Monitor logs for errors and warnings
- Check disk space for log file growth
- Update dependencies regularly (especially security patches)
- Monitor response times and throughput
- Health check endpoint: /api/health (returns 200 when healthy)

### Backup and Recovery
1. **Database Backup**:
   ```bash
   # Logical backup
   pg_dump -U username -h host -d databasename > backup.sql
   
   # Compressed backup
   pg_dump -U username -h host -d databasename | gzip > backup.sql.gz
   ```

2. **Database Restore**:
   ```bash
   # Create database first
   createdb -U username -h host databasename
   
   # Restore from backup
   psql -U username -h host -d databasename < backup.sql
   ```

3. **Configuration Backup**:
   - Backup .env file
   - Backup any custom configuration files
   - Document any manual changes to container/VM configurations

### Update Procedures
1. Backup current state (database + configuration)
2. Pull latest code from repository
3. Review release notes for breaking changes
4. Update dependencies if needed: `./mvnw dependency:tree`
5. Run database migration scripts if any (Flyway handles this automatically)
6. Test in staging environment
7. Deploy to production
8. Monitor for issues post-deployment

## Monitoring and Observability

### Health Checks
- Application health: /api/health (returns 200 when running)
- Database connectivity: implicit in health check
- Disk space: monitor via system tools
- Memory usage: monitor via JVM metrics

### Metrics Collection
Consider adding:
- Prometheus endpoint for JVM and application metrics
- Grafana dashboards for visualization
- Alert rules for critical metrics (error rates, latency, resource usage)

### Logging Structure
- Console output with configurable log levels
- Separate logs for:
  - Application events (INFO/WARN/ERROR)
  - Security events (login attempts, access denials)
  - Business logic events (important transactions)
  - Performance metrics (if enabled)

## Troubleshooting Guide

### Common Issues and Solutions

#### 1. Application Fails to Start
**Symptoms**: Exit code 1 during startup
**Diagnosis**: 
- Check springboot.log for error messages
- Verify Java version is 21+
- Check for port conflicts
**Solutions**:
- Install correct Java version
- Change server port if conflicts exist
- Check database connectivity

#### 2. Database Connection Errors
**Symptoms**: Connection refused, authentication failed
**Diagnosis**:
- Verify PostgreSQL service is running
- Check .env file for correct credentials
- Test connection manually: `psql -h host -U user -d dbname`
**Solutions**:
- Start PostgreSQL service
- Correct credentials in .env
- Verify network connectivity/firewall rules

#### 3. Authentication Failures
**Symptoms**: Unable to login despite correct credentials
**Diagnosis**:
- Check that OTP service is configured correctly
- Verify email delivery (if using email OTP)
- Check system time synchronization (OTP is time-sensitive)
- Verify password meets complexity requirements
**Solutions**:
- Configure SMTP settings correctly
- Use console OTP for development (MEDISIUM_OTP_CONSOLE_ENABLED=true)
- Synchronize system time with NTP
- Ensure password meets requirements: 12+ chars, upper/lower/number

#### 4. Email Delivery Issues
**Symptoms**: OTP emails not received
**Diagnosis**:
- Check mail logs for connection/authentication errors
- Verify SMTP server accessibility (telnet host 587)
- Check spam/junk folders
**Solutions**:
- Correct SMTP credentials
- Verify server allows connections from application IP
- Try with different SMTP provider (Gmail, SendGrid, etc.)
- For development, use MEDISIUM_OTP_CONSOLE_ENABLED=true

#### 5. Performance Problems
**Symptoms**: Slow response times, timeouts
**Diagnosis**:
- Check database query performance
- Review logs for slow queries
- Monitor CPU/memory usage
- Check for locking/blocking in database
**Solutions**:
- Add missing indexes
- Optimize problematic queries
- Increase connection pool size if needed
- Consider read replicas for reporting
- Implement caching for frequently accessed data

## Future Enhancements

### Phase 2 Features
1. **Role Expansion**: 
   - NURSE role with specific permissions
   - PHARMACIST role for medication management
   - LAB_TECHNICIAN for lab results management

2. **Advanced Features**:
   - Electronic Health Record (EHR) standards integration (FHIR/HL7)
   - Appointment reminders via SMS/email
   - Telemedicine/video consultation capabilities
   - Inventory management for pharmacy and supplies
   - Reporting and analytics dashboard
   - Audit trail for all sensitive operations

3. **Technical Improvements**:
   - Dockerize application for easier deployment
   - Kubernetes deployment manifests
   - CI/CD pipeline with automated testing
   - Performance monitoring and alerting
   - Internationalization/i18n support
   - Mobile-responsive UI enhancements
   - Offline capabilities for field operations

### Technical Debt Resolution
1. **Testing**:
   - Increase unit test coverage
   - Add integration tests for critical workflows
   - Implement end-to-end testing with tools like Selenium/Cypress

2. **Code Quality**:
   - Regular dependency updates
   - Code review processes
   - Refactoring of complex methods
   - Standardized error handling patterns

3. **Infrastructure**:
   - Infrastructure as Code (Terraform/Ansible)
   - Blue-green deployment capabilities
   - Disaster recovery procedures
   - Load testing and capacity planning

## Glossary of Terms

- **ADMIN**: System administrator with full access to all functions
- **DOCTOR**: Medical practitioner with access to patient records and prescription capabilities
- **RECEPTIONIST**: Front desk staff managing appointments, billing, and patient check-in/out
- **PATIENT**: Individual receiving healthcare services with access to their own records
- **HOSPITAL**: Special role in authority checks indicating hospital-wide privileges
- **OTP**: One-Time Password used for second-factor authentication
- **RBAC**: Role-Based Access Control - permission system based on user roles
- **CSRF**: Cross-Site Request Forgery - security mechanism to prevent unauthorized commands
- **FHIR**: Fast Healthcare Interoperability Resources - standard for healthcare data exchange
- **HL7**: Health Level Seven - international standards for transfer of clinical and administrative data

## Contact Information
For questions about this system, please refer to:
- Source code documentation and comments
- This handover document
- Running instance for behavioral verification
- Previous development team members (if available)

## Approval and Acceptance
This system has been developed to meet the specified requirements for a hospital management system. All core functionality has been implemented and tested. The system is ready for user acceptance testing and production deployment following appropriate configuration and security review.

*Document generated on: 2026-10-07*
*Version: 1.0.0*

---

## Repair & Verification Log

### Checkpoint 1 — 2026-10-23: OTP registration flow repaired and verified

**Confirmed root cause (with live evidence):** The registration OTP code path was never broken. The backend serving port 8081 (java PID 25104, started 2026-10-22 23:02, launched detached by a prior session) had dev-console OTP delivery enabled and correctly created a challenge bound to the exact submitted email — verified live with a probe identity, whose masked address rendered on the verify page. The dev OTP is only printed to that process's stdout (`DevelopmentOtpDelivery.deliver` logs the code), and that stdout belonged to a terminal from a previous session — unrecoverable. Codes visible in older logs (`admin@example.com`, `patient@example.com`) were stale codes from other flows (demo-account login OTPs) and were correctly rejected by the registration challenge. No OTP flow source file required a change.

**Fix applied (operational, not a code change):**
1. Stopped the stale detached backend (PID 25104, the sole 8081 listener). It ran on a volatile H2 in-memory database; its data was ephemeral by design and nothing on disk was affected.
2. Restarted via the established procedure `backend\start-local-demo.ps1`, detached with output redirected to readable logs so dev OTP codes are recoverable:
   - stdout (OTP codes appear here): `backend\target\medisium-local-demo-20261023-025253.log`
   - stderr: `backend\target\medisium-local-demo-20261023-025253.err.log`
3. The new backend (java PID 21988, started 02:53) runs against the isolated persistent PostgreSQL 18 demo database (`jdbc:postgresql://127.0.0.1:55435/medisium`, cluster data dir per `.env`: `backend\target\medisium-test-isolated-20261011-run2\pgdata`). Flyway validated 3 migrations; schema already at version 3 — **no data reset, no destructive change**. Demo seeding (the script intentionally sets `MEDISIUM_BOOTSTRAP_ENABLED=true`) succeeded; the app started in 15.5 s.

**Startup issue resolution:** The earlier "Demo account credentials must be provided through environment variables" failure came from launching java without the script's environment (no `.env` import). `start-local-demo.ps1` imports `.env`, validates `MEDISIUM_HOSPITAL_PASSWORD` (present, strong), and intentionally overrides bootstrap to true for the demo. `MEDISIUM_BOOTSTRAP_ENABLED=false` in `.env` is intentional for non-script launches.

**Evidence (commands actually executed, 2026-10-23):**
- Focused unit tests: `mvnw -DforkCount=0 "-Dtest=OtpChallengeServiceTests,RegistrationServiceTests,RegistrationControllerTests,EmailOtpDeliveryTests" test` → **Tests run: 21, Failures: 0, Errors: 0, BUILD SUCCESS, exit code 0.**
- Live end-to-end verification on the running server (HTTP-level, controlled identity `e2e-otp-verify-20261023@medisium-local.test`):
  - `POST /register/request-otp` → 302 to `/register/verify-otp?accountType=patient`
  - Fresh code retrieved from the stdout log (6 digits, generated for the exact identity)
  - Wrong code → 200 + "That code is incorrect. 4 attempt(s) remain." (rejected, attempts tracked)
  - Correct code → 302 to `/register/success?accountType=patient`
  - Read-only DB check via psql: `application_users` holds exactly 1 row for the identity (role PATIENT, enabled)
  - Duplicate prevention: a second registration for the same email with a fresh valid code → 302 `/register?error=emailExists`; row count still 1
- Packaging: `mvnw -q -DskipTests package` (run by the startup script) completed; the server runs from the packaged jar.

**Real-email delivery:** remains **UNVERIFIED** — SMTP credentials are not configured (`MEDISIUM_OTP_EMAIL_ENABLED=false`). Local development console delivery is verified working.

**How to obtain a code for your own registration:** open the newest `backend\target\medisium-local-demo-*.log` and find the freshest `Development-only MediSium verification code for user <your email>` line. Alternatively, stop the detached server and run `backend\start-local-demo.ps1` in your own PowerShell so codes print directly in that terminal.

**Next batch:** full regression suite via `backend\test-local.ps1` (isolated `medisium_test` database — never the demo DB).

### Checkpoint 2 — 2026-10-23: Full regression suite green; two stale frontend tests fixed to the live contract; login OTP verified end-to-end

**Full regression suite (executed, not claimed):** `backend\test-local.ps1` (isolated disposable `medisium_test` database; the launcher asserts the datasource before running; the demo DB on 55435 was untouched) → `mvnw -DforkCount=0 test` → **Tests run: 51, Failures: 0, Errors: 0, BUILD SUCCESS, exit code 0.**

**Defect found and fixed en route:** the first full-suite run failed 2 tests in `FrontendViewTests` (`"Range for response status value 400 expected:<REDIRECTION> but was:<CLIENT_ERROR>"`). They were written against an older registration contract (password chosen at verify time) and POSTed to `/register/request-otp` without the now-mandatory `password`/`confirmPassword` params → Spring returned 400. The current contract was confirmed correct against the live server and `RegistrationServiceTests` (password up front; `/register/verify-otp` takes `code` + `accountType`), so the **tests** were rewritten, not the app:
- `patientRegistrationRejectsWeakPasswordsUpfrontAndCreatesTheAccountOnlyAfterOtpVerification` — weak password rejected before any code is delivered; wrong code keeps the challenge; account persisted only after the delivered code verifies (also verifies the BCrypt hash matches and no account exists before verification).
- `publicHospitalRegistrationCannotCreateAnEnabledAdministrator` — full hospital details + strong password; asserts RECEPTIONIST role, **disabled** account, and persisted `HospitalRegistration` record.
- `HospitalRegistrationRepository` gained `findByUser_UsernameIgnoreCase` so tests can delete the hospital-registration row before the referenced user (FK constraint during cleanup).
- After the fix: focused `FrontendViewTests` → **8/8, exit 0**; full suite → **51/51, exit 0**.

**Login OTP verified live (HTTP-level, running server):** login of the controlled test identity → 302 `/verify-otp` → fresh login code retrieved from the stdout log → `POST /verify-otp` → 302 `/patient/home` → `GET /patient/home` → 200. Login-mode isolation also covered by tests (hospital-mode login for a patient account is rejected with no code delivered).

**Other Phase 5 items:** role isolation, scheduling conflicts, billing/prescription linkage, webhook signature checks, and password recovery are covered by the 51 passing tests; `package.json` is project metadata only (no frontend build step exists); `ops\n8n\README.md` already documents the n8n workflow as not end-to-end tested (external blocker: no local n8n instance/credentials).

**Docs updated:** `TROUBLESHOOTING.md` (new "Local Development OTP Not Visible (Detached Backend)" section + safe stop/start snippets; date bumped to 2026-10-23) and `verification_summary.txt` (new dated evidence-based re-verification section superseding the stale 2026-10-08 report, which claimed 23 tests).

**Current running state:** exactly one backend (java PID 21988) on port 8081, isolated persistent PostgreSQL 18 demo DB (`127.0.0.1:55435/medisium`), OTP codes visible at `backend\target\medisium-local-demo-20261023-025253.log`. The controlled E2E test identity `e2e-otp-verify-20261023@medisium-local.test` (test-only, local) remains in the demo DB and can be deleted at any time.

**Status: READY WITH DOCUMENTED LIMITATIONS (local).** Unverified, with documented external blockers: (1) real-email OTP delivery (SMTP not configured — configure credentials per `TROUBLESHOOTING.md` before relying on it; dev console delivery is verified working), (2) n8n workflow end-to-end (no local instance/credentials). Production deployment additionally requires SMTP, a reviewed n8n instance, production secrets management, and HTTPS; never enable console OTP delivery in production.
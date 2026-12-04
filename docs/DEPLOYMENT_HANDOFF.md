# MediSium Hospital Management System - Production Deployment Handoff

**Generated:** 2026-11-24  
**Version:** 0.0.1-SNAPSHOT  
**Build Status:** ✅ All 51 tests passing | ✅ Production JAR built successfully

---

## 📦 Production Artifact

**JAR File:** `backend/target/backend-0.0.1-SNAPSHOT.jar`  
**Size:** ~50 MB (fat JAR with all dependencies)  
**Java Version:** 21 (tested with Eclipse Temurin 21.0.12)

---

## 🚀 Production Start Command

```bash
# Option 1: Run with explicit environment variables (recommended for cloud)
java -jar backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod

# Option 2: Run with JVM tuning for production
java -Xms512m -Xmx2g -XX:+UseG1GC -XX:MaxGCPauseMillis=200 \
  -jar backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod

# Option 3: Using Docker (see compose.yaml)
docker compose up --build -d
```

---

## 🔐 Required Environment Variables (Production)

### Database (PostgreSQL 18+)
| Variable | Required | Description | Example |
|----------|----------|-------------|---------|
| `POSTGRES_USER` | ✅ | Database username | `medisium_app` |
| `POSTGRES_PASSWORD` | ✅ | Database password (long random string) | `changeme-database-secret-32chars` |
| `SPRING_DATASOURCE_URL` | ✅ | JDBC URL | `jdbc:postgresql://db-host:5432/medisium` |
| `SPRING_DATASOURCE_USERNAME` | ✅ | Same as POSTGRES_USER | `medisium_app` |
| `MEDISIUM_DB_PASSWORD` | ✅ | Same as POSTGRES_PASSWORD | `changeme-database-secret-32chars` |

### Connection Pool (HikariCP) - Tuned for Production
| Variable | Default | Description |
|----------|---------|-------------|
| `SPRING_DATASOURCE_MAXIMUM_POOL_SIZE` | `10` | Max connections |
| `SPRING_DATASOURCE_MINIMUM_IDLE` | `2` | Min idle connections |
| `SPRING_DATASOURCE_CONNECTION_TIMEOUT` | `30000` | Connection timeout (ms) |
| `SPRING_DATASOURCE_IDLE_TIMEOUT` | `600000` | Idle timeout (ms) |
| `SPRING_DATASOURCE_MAX_LIFETIME` | `1800000` | Max connection lifetime (ms) |

### Flyway Migrations
| Variable | Default | Description |
|----------|---------|-------------|
| `SPRING_FLYWAY_ENABLED` | `true` | Enable migrations on startup |

---

## 👤 Bootstrap / Demo Accounts (Set Once, Then Disable)

| Variable | Required | Description | Example |
|----------|----------|-------------|---------|
| `MEDISIUM_BOOTSTRAP_ENABLED` | ✅ | Enable bootstrap (set `false` after first admin created) | `false` |
| `MEDISIUM_HOSPITAL_USERNAME` | If bootstrap=true | Initial admin username | `admin` |
| `MEDISIUM_HOSPITAL_PASSWORD` | If bootstrap=true | Admin password (12+ chars, upper/lower/digit) | `AdminSecurePass123` |
| `MEDISIUM_ADMIN_EMAIL` | If bootstrap=true | Admin email for notifications | `admin@hospital.com` |

**Optional demo users (development only):**
| Variable | Description |
|----------|-------------|
| `MEDISIUM_PATIENT_USERNAME` / `PASSWORD` / `EMAIL` | Demo patient account |
| `MEDISIUM_DOCTOR_USERNAME` / `PASSWORD` / `EMAIL` | Demo doctor account |
| `MEDISIUM_RECEPTIONIST_USERNAME` / `PASSWORD` / `EMAIL` | Demo receptionist account |

---

## 📧 OTP / Email (Gmail SMTP Required for Production)

| Variable | Required | Description | Example |
|----------|----------|-------------|---------|
| `MEDISIUM_OTP_EMAIL_ENABLED` | ✅ | Enable email OTP delivery | `true` |
| `MEDISIUM_OTP_CONSOLE_ENABLED` | ✅ | Disable console OTP (must be `false` in prod) | `false` |
| `MEDISIUM_OTP_FROM` | ✅ | Sender email address | `medisium@hospital.com` |
| `MEDISIUM_MAIL_HOST` | ✅ | SMTP host | `smtp.gmail.com` |
| `MEDISIUM_MAIL_PORT` | ✅ | SMTP port | `587` |
| `MEDISIUM_MAIL_USERNAME` | ✅ | SMTP username (Gmail address) | `your-email@gmail.com` |
| `MEDISIUM_MAIL_PASSWORD` | ✅ | SMTP password (Gmail App Password, 16 chars) | `abcd efgh ijkl mnop` |
| `MEDISIUM_MAIL_SMTP_AUTH` | | SMTP auth enabled | `true` |
| `MEDISIUM_MAIL_SMTP_STARTTLS` | | STARTTLS enabled | `true` |

> ⚠️ **Gmail Setup:** Use an [App Password](https://support.google.com/accounts/answer/185833), not your regular password. Enable 2FA first.

---

## 🌐 Server Configuration

| Variable | Default | Description |
|----------|---------|-------------|
| `PORT` | `8081` | Server port |
| `MEDISIUM_HTTP_PORT` | `8081` | External port (for Docker mapping) |

**Production Hardening (auto-configured in `application-prod.properties`):**
- Graceful shutdown enabled (`server.shutdown=graceful`)
- Secure session cookies (`secure=true`, `httponly=true`, `samesite=lax`)
- Stack traces disabled (`server.error.include-stacktrace=never`)
- Forward headers strategy for reverse proxy (`framework`)
- Management endpoint: only `/actuator/health` exposed

---

## 🔗 n8n Integration (Optional)

| Variable | Default | Description |
|----------|---------|-------------|
| `MEDISIUM_N8N_ENABLED` | `false` | Enable webhook integration |
| `MEDISIUM_N8N_URL` | - | Webhook endpoint URL |
| `MEDISIUM_N8N_SECRET` | - | Shared secret (32+ chars) |
| `MEDISIUM_N8N_TIMEOUT` | `10` | Request timeout (seconds) |
| `MEDISIUM_N8N_MAX_RETRIES` | `3` | Retry attempts |

---

## 🐳 Docker Deployment

### Quick Start with Docker Compose
```bash
cd backend
cp .env.example .env
# Edit .env with ALL required values
docker compose up --build -d
```

### compose.yaml Services
| Service | Image | Port | Health Check |
|---------|-------|------|--------------|
| `db` | `postgres:18.6-trixie` | 5432 (internal) | `pg_isready` |
| `app` | Built from `Dockerfile` | 8081 (mapped) | `curl /api/health` |

### Docker Image Build
```dockerfile
# Multi-stage build in backend/Dockerfile
# Stage 1: Maven build
# Stage 2: JRE runtime (eclipse-temurin:21-jre)
```

---

## ✅ Pre-Deployment Checklist

- [ ] PostgreSQL 18+ provisioned and accessible
- [ ] Database `medisium` created (Flyway will migrate schema)
- [ ] All **Required** environment variables set
- [ ] `MEDISIUM_BOOTSTRAP_ENABLED=false` (after first admin created)
- [ ] Gmail SMTP configured with App Password (or other SMTP provider)
- [ ] `MEDISIUM_OTP_CONSOLE_ENABLED=false`
- [ ] `MEDISIUM_OTP_EMAIL_ENABLED=true`
- [ ] HTTPS reverse proxy configured (NGINX/Apache/Cloud Load Balancer)
- [ ] `server.servlet.session.cookie.secure=true` (enforced by prod profile)
- [ ] JVM memory: `-Xms512m -Xmx2g` minimum
- [ ] Process manager configured (systemd, supervisor, or cloud equivalent)
- [ ] Database backup strategy in place
- [ ] Log aggregation configured

---

## 🔍 Health Check

```bash
# Application health
curl http://localhost:8081/api/health
# Expected: {"status":"UP"}

# Database connectivity (via actuator)
curl http://localhost:8081/actuator/health
# Expected: {"status":"UP","components":{"db":{"status":"UP"},"db":{"status":"UP"}}}
```

---

## 📁 Key Files Reference

| File | Purpose |
|------|---------|
| `backend/target/backend-0.0.1-SNAPSHOT.jar` | Production executable |
| `backend/compose.yaml` | Docker Compose for PostgreSQL + App |
| `backend/.env.example` | Environment variable template |
| `backend/Dockerfile` | Multi-stage Docker build |
| `backend/src/main/resources/application-prod.properties` | Production profile config |
| `backend/src/main/resources/logback-spring.xml` | Structured logging config |
| `PROJECT_HANDOVER.md` | Architecture & maintenance guide |
| `TROUBLESHOOTING.md` | Common issues & solutions |

---

## 🧪 Test Results Summary

```
Tests run: 51, Failures: 0, Errors: 0, Skipped: 0
- AmbulanceApiTests: 3
- BackendApplicationTests: 1
- BillCalculationTests: 2
- EmailOtpDeliveryTests: 4
- EnvCheckTest: 1
- FrontendViewTests: 8
- FullModuleApiCrudTests: 2
- LengthSafeBCryptPasswordEncoderTests: 2
- N8nWebhookServiceTests: 2
- OtpChallengeServiceTests: 5
- PasswordResetServiceTests: 3
- PersistentUserAccessTests: 2
- PortalRecordIsolationTests: 1
- RegistrationControllerTests: 2
- RegistrationServiceTests: 10
- SchedulingServiceTests: 3
```

All modules verified: Authentication, Patients, Doctors, Departments, Appointments, Medical Records, Prescriptions, Billing, Ambulance, Dashboard, Admin APIs.

---

## 📞 Support Contacts

- **Architecture:** See `PROJECT_HANDOVER.md`
- **Operations:** See `DEPLOYMENT.md`
- **Issues:** See `TROUBLESHOOTING.md`

---

*MediSium v0.0.1-SNAPSHOT — Ready for Production Deployment*
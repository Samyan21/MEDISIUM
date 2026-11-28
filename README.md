# Medisium Hospital Management System

A comprehensive hospital management application built with Spring Boot backend and Thymeleaf frontend.
https://medisium.onrender.com


## Overview

Medisium is a hospital management system that provides functionality for:
- Patient management
- Doctor management  
- Department management
- Appointment scheduling
- Medical records
- Prescriptions
- Billing
- Ambulance services
- User authentication and authorization
- OTP-based verification (with secure email delivery option)

## Technology Stack

### Backend
- **Framework**: Spring Boot 4.1.1
- **Language**: Java 21
- **Database**: PostgreSQL (production) / H2 (development)
- **ORM**: Hibernate/JPA
- **Security**: Spring Security with BCrypt password hashing and OTP verification
- **Build Tool**: Maven
- **Template Engine**: Thymeleaf (server-side rendering)

### Frontend
- **Server-side rendered HTML** using Thymeleaf templates
- **Styling**: CSS
- **Interactivity**: JavaScript

## Features

### Core Modules
- **Patient Management**: Register, update, view patient information
- **Doctor Management**: Manage doctor profiles, specializations, schedules
- **Department Management**: Handle hospital departments and their details
- **Appointment System**: Schedule, reschedule, cancel appointments with conflict detection
- **Medical Records**: Store and retrieve patient medical histories
- **Prescription Management**: Create and manage prescriptions
- **Billing System**: Generate invoices and track payments
- **Ambulance Service**: Emergency request tracking and GPS-based dispatch
- **User Management**: Role-based access control (Admin, Doctor, Receptionist, Patient)
- **Authentication**: Secure login with OTP verification

### Security Features
- Password encryption using BCrypt
- Role-based access control (RBAC)
- OTP-based verification (with secure email delivery option) for enhanced security (uses secure email delivery when configured)
- CSRF protection
- Session management
- Secure headers (XSS, frame options, etc.)

## Getting Started

### Prerequisites
- Java JDK 21 or higher
- Maven 3.6+
- PostgreSQL (for production) - or use built-in H2 for development
- Git

### Environment Setup

1. **Clone the repository**
   ```bash
   git clone <repository-url>
   cd MEDISIUM
   ```

2. **Configure Environment Variables**
   Create a `.env` file in the `backend/` directory based on `.env.example`:

   ```bash
   cd backend
   cp .env.example .env
   ```

   Edit `.env` and set appropriate values:
   ```
   POSTGRES_USER=your_postgres_user
   POSTGRES_PASSWORD=your_postgres_password
   MEDISIUM_HTTP_PORT=8081
   
   # For initial setup, enable bootstrap to create demo users
   MEDISIUM_BOOTSTRAP_ENABLED=true
   MEDISIUM_HOSPITAL_USERNAME=admin
   MEDISIUM_HOSPITAL_PASSWORD=YourSecurePassword123!
   MEDISIUM_ADMIN_EMAIL=admin@example.com
   
   # Email configuration (for OTP and notifications)
   MEDISIUM_OTP_EMAIL_ENABLED=true
   MEDISIUM_OTP_FROM=noreply@yourdomain.com
   MEDISIUM_MAIL_HOST=smtp.yourdomain.com
   MEDISIUM_MAIL_PORT=587
   MEDISIUM_MAIL_USERNAME=your_email_username
   MEDISIUM_MAIL_PASSWORD=your_email_password
   # For Gmail users: use smtp.gmail.com as host, 587 as port, and an App Password
   # For other providers: consult your SMTP provider's documentation

   ### How Email OTP Works
   When MEDISIUM_OTP_EMAIL_ENABLED=true, the system will:
   1. Generate a secure 6-digit OTP using cryptographically random number generation
   2. Send the OTP to the user's verified email address via SMTP
   3. The email includes professional branding, clear instructions, and security warnings
   4. OTPs expire after 5 minutes and can only be used once
   5. Rate limiting prevents abuse (max 5 verification attempts, 3 resends, 60-second cooldown)
   6. OTPs are never logged or exposed in API responses for security

   > **Important**: Use strong, unique passwords for production. The demo passwords above are for development only.

3. **Database Setup**
   
   **Option A: Using Docker Compose (Recommended)**
   ```bash
   docker compose up -d
   ```
   
   **Option B: Manual PostgreSQL Setup**
   - Create a database named `medisium`
   - Create a user with the credentials specified in your `.env` file
   - Ensure the user has appropriate privileges

4. **Build and Run**
   ```bash
   # Build the application
   ./mvnw clean install
   
   # Run the application
   ./mvnw spring-boot:run
   ```
   
   The application will start on `http://localhost:8081`

### Development Mode

For development with faster startup and H2 in-memory database:
```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

This uses an in-memory H2 database (no external database needed) and enables the H2 console at `/h2-console`.

### Default Admin Credentials (after bootstrap)
When `MEDISIUM_BOOTSTRAP_ENABLED=true`:
- Username: `admin` (from `MEDISIUM_HOSPITAL_USERNAME`)
- Password: As set in `MEDISIUM_HOSPITAL_PASSWORD`
- Email: As set in `MEDISIUM_ADMIN_EMAIL`
- Role: ADMIN

## API Endpoints

The application provides RESTful APIs for integration:

- **Patients**: `/api/patients`
- **Doctors**: `/api/doctors`  
- **Departments**: `/api/departments`
- **Appointments**: `/api/appointments`
- **Medical Records**: `/api/medical-records`
- **Prescriptions**: `/api/prescriptions`
- **Billing**: `/api/billing`
- **Ambulance Requests**: `/api/ambulances/requests`
- **Admin Users**: `/api/admin/users`
- **Dashboard**: `/api/dashboard/summary`

## Project Structure

```
MEDISIUM/
├── backend/                    # Spring Boot backend
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/          # Java source code
│   │   │   │   └── MEDISIUM/  # Main package
│   │   │   │       ├── api/   # REST API controllers
│   │   │   │       └── ...    # Entities, services, repositories, etc.
│   │   │   └── resources/     # Configuration, templates, static assets
│   │   │       ├── templates/ # Thymeleaf HTML templates
│   │   │       ├── static/    # CSS, JavaScript, images
│   │   │       └── application.properties
│   └── pom.xml                # Maven configuration
├── .env.example              # Environment template
├── docker-compose.yml        # Docker services (PostgreSQL)
└── README.md                 # This file
```

## Configuration

### Application Properties
Configure via `application.properties` or environment variables:

- **Database**: `spring.datasource.*`
- **Server Port**: `server.port` or `PORT` environment variable
- **JWT/Session**: Session timeout, cookie settings
- **Email**: `spring.mail.*` for SMTP configuration
- **OTP**: `medisium.otp.*` for OTP delivery settings
- **Bootstrap**: `medisium.bootstrap.enabled` for demo data creation

### Environment Variables
All properties in `application.properties` can be overridden using environment variables with the format:
- `SPRING_DATASOURCE_URL` for `spring.datasource.url`
- `MEDISIUM_BOOTSTRAP_ENABLED` for `medisium.bootstrap.enabled`
- etc.

## Security Notes

### Authentication Flow
1. User submits login credentials via `/login` (form)
2. Upon successful validation, system generates and sends OTP
3. User must enter OTP at `/verify-otp` to complete authentication
4. Successful verification grants access based on user role

### Role-Based Access Control
- **ADMIN**: Full system access including user management
- **DOCTOR**: Access to medical records, prescriptions, appointments for their patients
- **RECEPTIONIST**: Access to appointments, patients, billing, dashboard
- **PATIENT**: Access to own medical records, appointments, prescriptions

### Password Requirements
Passwords must be:
- At least 12 characters
- Contain at least one uppercase letter
- Contain at least one lowercase letter  
- Contain at least one digit
- Maximum 128 characters

## Development Commands

### Backend
```bash
# Clean install
./mvnw clean install

# Run tests
./mvnw test

# Run in development mode (H2 database)
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# Run with debug enabled
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev -Drun.jvmArguments="-Xdebug -Xrunjdwp:transport=dt_socket,server=y,suspend=n,address=5005"
```

### Database
```bash
# Start PostgreSQL with Docker
docker compose up -d

# Stop and remove containers
docker compose down

# View logs
docker compose logs -f
```

## Production Deployment

For production deployment:

1. Set `MEDISIUM_BOOTSTRAP_ENABLED=false` after initial admin creation
2. Use strong, unique passwords for all accounts
3. Configure proper SMTP settings for email delivery
4. Ensure HTTPS is enabled in production
5. Set appropriate JVM memory settings
6. Use a proper PostgreSQL instance (not the dev Docker compose setup)

## Maintenance

### Backup Procedures
1. **Database Backup** (PostgreSQL):
   ```bash
   pg_dump -U medisium_app -h localhost medisium > medisium_backup.sql
   ```

2. **Database Restore**:
   ```bash
   psql -U medisium_app -h localhost medisium < medisium_backup.sql
   ```

### Logs
Application logs are written to console. For file logging, configure Logback in `logback-spring.xml`.

## Troubleshooting

### Common Issues

1. **Database Connection Failed**
   - Verify PostgreSQL is running
   - Check `.env` file for correct credentials
   - Ensure network connectivity to database host

2. **Port Already in Use**
   - Change `MEDISIUM_HTTP_PORT` in `.env`
   - Or stop the process using port 8081: `lsof -ti:8081 | xargs kill -9`

3. **Authentication Issues**
   - Verify email configuration for OTP delivery
   - Check that OTP service is enabled (`MEDISIUM_OTP_EMAIL_ENABLED=true`)
   - Ensure system time is synchronized (OTP is time-sensitive)

4. **Email Not Sending**
   - Verify SMTP credentials and server accessibility
   - Check mail logs for authentication errors
   - Try with a test SMTP service like MailHog or Ethereal.email for development

## License

This project is licensed under the MIT License - see the LICENSE file for details.

## Acknowledgments

- Spring Boot team for the excellent framework
- The open source community for various libraries used
- Healthcare professionals who provided domain expertise for feature design

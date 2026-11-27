# Medisium Troubleshooting Guide

This guide provides solutions to common issues encountered during installation, configuration, and operation of the Medisium hospital management system.

## Table of Contents
1. [Installation Issues](#installation-issues)
2. [Database Problems](#database-problems)
3. [Authentication Issues](#authentication-issues)
4. [Email/SMTP Problems](#email-smtp-problems)
5. [Performance Issues](#performance-issues)
6. [API Issues](#api-issues)
7. [UI/UX Issues](#ui-ux-issues)
8. [Environment Specific Issues](#environment-specific-issues)
9. [Debugging Techniques](#debugging-techniques)

## Installation Issues

### Java Version Not Supported
**Symptoms**: Application fails to start with error about unsupported Java version
**Diagnosis**: 
```
UnsupportedClassVersionError: MEDISIUM/BackendApplication has been compiled by a more recent version of the Java Runtime
```
**Solution**: 
- Install Java JDK 21 or higher
- Verify with `java -version`
- Ensure JAVA_HOME points to correct installation
- On Windows, check that the correct java.exe is in PATH

### Maven Build Failures
**Symptoms**: `mvn clean install` fails with dependency resolution errors
**Diagnosis**:
- Network connectivity issues to Maven Central
- Corrupted local Maven repository
- Missing dependencies in pom.xml
**Solutions**:
- Check internet connectivity
- Clear local repository: `rm -rf ~/.m2/repository` (Linux/Mac) or delete `%USERPROFILE%\.m2\repository` (Windows)
- Retry build: `mvn clean install`
- If behind proxy, configure Maven settings.xml

### Port Already in Use
**Symptoms**: Application fails to start with "Port 8081 already in use" error
**Diagnosis**:
- Another process is listening on port 8081
- Previous instance of Medisium didn't shut down cleanly
**Solutions**:
- Find and kill the process:
  - Windows: `netstat -ano | findstr :8081` then `taskkill /PID <PID> /F`
  - Linux/Mac: `lsof -ti:8081 | xargs kill -9` or `ss -tulpn | grep :8081`
- Change the port by setting `MEDISIUM_HTTP_PORT` or `SERVER_PORT` environment variable
- Restart the application

## Database Problems

### Connection Refused
**Symptoms**: Application logs show "Connection to localhost:5432 refused" or similar
**Diagnosis**:
- PostgreSQL service not running
- Incorrect host/port in connection string
- Firewall blocking connection
- Database not accepting connections
**Solutions**:
- Start PostgreSQL service:
  - Windows: `services.msc` → find PostgreSQL → Start
  - Linux: `sudo systemctl start postgresql`
  - Mac: `brew services start postgresql` (if using Homebrew)
- Verify connection parameters in .env:
  ```
  SPRING_DATASOURCE_URL=jdbc:postgresql://host:port/database
  SPRING_DATASOURCE_USERNAME=username
  MEDISIUM_DB_PASSWORD=password
  ```
- Test connection manually:
  ```bash
  psql -h host -p port -U username -d database
  ```
- Check PostgreSQL configuration:
  - Ensure `listen_addresses` in postgresql.conf includes your host
  - Verify pg_hba.conf allows connections from your application host
  - Restart PostgreSQL after config changes

### Database Migration Failures
**Symptoms**: Application starts but fails during Flyway migration with SQL errors
**Diagnosis**:
- Database schema mismatch
- Failed migration scripts
- Manual database modifications conflicting with migrations
**Solutions**:
- Check application logs for specific SQL error
- For development: Drop and recreate database (data loss!)
  ```bash
  # PostgreSQL
  dropdb -U username -h host databasename
  createdb -U username -h host databasename
  
  # Then restart application to recreate schema
  ```
- For production: Backup database, then manually apply missing migrations
- Never skip migrations in production without understanding impact
- Check flyway_schema_history table for failed migrations

### Connection Pool Exhaustion
**Symptoms**: Application becomes unresponsive, logs show "Timeout acquiring connection"
**Diagnosis**:
- Database connections not being returned to pool
- Long-running database transactions
- Connection pool size too small for load
**Solutions**:
- Increase maximum pool size in .env:
  ```
  spring.datasource.hikari.maximum-pool-size=30
  ```
- Identify and fix long-running transactions:
  - Check for missing @Transactional annotations
  - Look for blocking operations in service methods
  - Ensure database connections are properly closed
- Monitor database connections:
  ```sql
  SELECT * FROM pg_stat_activity WHERE state = 'active';
  ```
- Consider implementing connection leak detection

## Authentication Issues

### Login Page Not Loading
**Symptoms**: Browser shows error or blank page when accessing /login
**Diagnosis**:
- Application not running
- Incorrect URL
- Template resolution issues
**Solutions**:
- Verify application is running: `curl -s http://localhost:8081/`
- Check logs for template loading errors
- Ensure Thymeleaf templates are in classpath:
  - `src/main/resources/templates/login.html` should exist
- Clear browser cache and try incognito/private window

### Credentials Rejected Despite Being Correct
**Symptoms**: Valid username/password combination rejected by login
**Diagnosis**:
- Password encoding mismatch
- User not found in database
- Account disabled
- Password doesn't meet complexity requirements
**Solutions**:
- Verify user exists in database:
  ```sql
  SELECT username, enabled FROM application_users WHERE username = 'admin';
  ```
- Check password complexity requirements (12+ chars, upper/lower/number)
- Ensure account is enabled:
  ```sql
  UPDATE application_users SET enabled = true WHERE username = 'admin';
  ```
- Verify password matches what's in database (should be BCrypt hash)
- For bootstrap users: Check that MEDISIUM_BOOTSTRAP_ENABLED was true on first startup
- Check logs for authentication failure reasons

### OTP Not Being Generated/Sent
**Symptoms**: After login, no OTP received and user stuck on login page
**Diagnosis**:
- OTP service not configured correctly
- Email delivery failing
- Console OTP not enabled in development
**Solutions**:
- Check application logs for OTP service initialization
- For development: Enable console OTP to see codes in logs:
  ```
  MEDISIUM_OTP_CONSOLE_ENABLED=true
  MEDISIUM_OTP_EMAIL_ENABLED=false
  ```
- For production: Verify email configuration:
  ```
  MEDISIUM_OTP_EMAIL_ENABLED=true
  MEDISIUM_OTP_FROM=noreply@yourdomain.com
  MEDISIUM_MAIL_HOST=smtp.yourdomain.com
  MEDISIUM_MAIL_PORT=587
  MEDISIUM_MAIL_USERNAME=your_username
  MEDISIUM_MAIL_PASSWORD=your_password
  MEDISIUM_MAIL_SMTP_AUTH=true
  MEDISIUM_MAIL_SMTP_STARTTLS=true
  ```
- Test email delivery independently:
  ```bash
  echo "Test OTP: 123456" | mail -s "Test OTP" user@domain.com
  ```
- Check system time synchronization (OTP is time-based):
  ```bash
  # Linux
  timedatectl status
  
  # Windows
  w32tm /query /status
  
  # Sync if needed
  sudo timedatectl set-ntp true  # Linux
  w32tm /resync  # Windows
  ```

### Local Development OTP Not Visible (Detached Backend)
**Symptom**: Registration or login reaches the "Verify your account" page, and the page says the code is printed in the backend terminal, but no visible terminal shows a fresh code for your identity. Codes found in old logs (for example `admin@example.com` or `patient@example.com`) are rejected as incorrect.
**Diagnosis**: In local development (`MEDISIUM_OTP_CONSOLE_ENABLED=true`, email delivery disabled), the one-time code is only printed to the backend process's standard output. If the backend was started detached or from a previous session's terminal, that output is not visible — the codes are still generated correctly, they are just unreachable. Codes in older logs belong to older challenges and are correctly rejected: each challenge stores only its own code, resending replaces it, and codes expire after five minutes.
**Solutions**:
- Find the log file the detached backend is writing to (newest first):
  ```powershell
  Get-ChildItem .\backend\target\medisium-local-demo-*.log | Sort-Object LastWriteTime -Descending | Select-Object -First 5 Name, LastWriteTime
  ```
- Read the freshest code line for your identity from the newest log (replace `<your email or username>`):
  ```powershell
  Select-String -Path .\backend\target\medisium-local-demo-*.log -Pattern "verification code for user <your email or username>" | Select-Object -Last 3
  ```
  The six-digit value in the newest line for your identity is the current code. Older lines are invalidated by resends or expired.
- If you prefer codes to print in a terminal you can see, stop the detached backend (below) and run `backend\start-local-demo.ps1` from your own PowerShell window; codes print directly in that terminal.
- **Stop only the MediSium backend** (the process listening on port 8081):
  ```powershell
  $listener = Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
  if ($listener) { Get-Process -Id $listener.OwningProcess | Select-Object Id, ProcessName, StartTime; Stop-Process -Id $listener.OwningProcess -Confirm:$false }
  ```
- **Start the backend detached with a readable log** (survives closing the terminal; codes go to the log file):
  ```powershell
  $stamp = Get-Date -Format "yyyyMMdd-HHmmss"
  $root  = "C:\path\to\MEDISIUM\backend"   # adjust to your checkout
  $out = "$root\target\medisium-local-demo-$stamp.log"
  $err = "$root\target\medisium-local-demo-$stamp.err.log"
  Start-Process powershell -ArgumentList '-NoProfile','-ExecutionPolicy','Bypass','-File',"$root\start-local-demo.ps1" -WorkingDirectory $root -RedirectStandardOutput $out -RedirectStandardError $err -WindowStyle Hidden
  ```
  The script refuses to start a second server if port 8081 already serves MediSium, so stop the existing backend first.
- Never reuse a code from an old log: request a new one with the "Send a new code" button (60-second cooldown, at most 3 resends per challenge).

### Access Denied After Login
**Symptoms**: User logs in successfully but gets redirected to login or sees access denied pages
**Diagnosis**:
- Session not being maintained
- CSRF token validation failing
- Role-based access rules preventing access
- Cookie issues (domain, path, secure flags)
**Solutions**:
- Check that JSESSIONID cookie is being set and returned
- Ensure browser accepts cookies from localhost/domain
- For development: Disable secure cookies if not using HTTPS:
  ```
  server.servlet.session.cookie.secure=false
  ```
- Verify user has required role for accessed resource:
  - ADMIN role for /admin/** endpoints
  - PATIENT role for /patient/** endpoints
  - etc.
- Clear browser cookies for localhost and try again
- Check logs for access denial reasons (should show which rule prevented access)

## Email/SMTP Problems

### Emails Not Being Sent
**Symptoms**: No OTP emails, password reset emails, or notifications received
**Diagnosis**:
- SMTP server not reachable
- Authentication failed
- Incorrect port/security settings
- Email blocked by spam filters
**Solutions**:
- Test SMTP connectivity:
  ```bash
  # Test connection
  telnet smtp.yourdomain.com 587
  
  # Or using openssl for TLS
  openssl STARTTLS -connect smtp.yourdomain.com:587
  ```
- Verify credentials work outside application:
  ```bash
  # Using swaks (if available)
  swaks --to test@example.com --from noreply@yourdomain.com --server smtp.yourdomain.com:587 --auth LOGIN --auth-user your_username --auth-password your_password --header "Subject: Test" --body "This is a test email"
  
  # Using Python
  python3 -c "
  import smtplib
  from email.mime.text import MIMEText
  msg = MIMEText('Test email')
  msg['Subject'] = 'Test'
  msg['From'] = 'noreply@yourdomain.com'
  msg['To'] = 'user@example.com'
  server = smtplib.SMTP('smtp.yourdomain.com', 587)
  server.starttls()
  server.login('your_username', 'your_password')
  server.send_message(msg)
  server.quit()
  "
  ```
- Check application logs for mail errors
- Verify email addresses are correctly formatted
- Check spam/junk folders of recipient email
- Try different SMTP ports (465 for SSL, 587 for STARTTLS, 25 for plain)
- Consider using a transactional email service (SendGrid, Mailgun, Amazon SES) for reliability

### OTP Emails Contain Wrong Information
**Symptoms**: OTP emails received but contain incorrect codes or missing information
**Diagnosis**:
- Template issues
- Service misconfiguration
**Solutions**:
- Check OTP template in application (if custom)
- Verify OTP generation service is working correctly
- Check that the same OTP being generated is what's being sent
- Ensure no caching or session issues causing mismatch

## Performance Issues

### Slow Response Times
**Symptoms**: Pages take several seconds to load, API responses delayed
**Diagnosis**:
- Database query performance
- Missing indexes
- Inefficient algorithms
- Resource contention (CPU, memory, I/O)
**Solutions**:
- Enable SQL logging temporarily to see slow queries:
  ```
  spring.jpa.show-sql=true
  spring.jpa.properties.hibernate.format_sql=true
  logging.level.org.hibernate.type.descriptor.sql=trace
  ```
- Add database indexes for frequently queried columns:
  ```sql
  -- Example indexes
  CREATE INDEX idx_application_users_username ON application_users(username);
  CREATE INDEX idx_application_users_email ON application_users(email);
  CREATE INDEX idx_appointment_patient_date ON appointment(patient_id, appointment_date);
  CREATE INDEX idx_medical_record_patient ON medical_record(patient_id);
  CREATE INDEX idx_prescription_patient ON prescription(patient_id);
  ```
- Review complex queries in repositories and services
- Consider adding query hints or native SQL for performance-critical operations
- Monitor system resources:
  - CPU usage: `top` or `htop`
  - Memory usage: `free -h` or Task Manager
  - Disk I/O: `iostat`
  - Database connections: `SELECT * FROM pg_stat_activity;`
- Consider increasing JVM heap size if garbage collection is frequent:
  ```
  export MAVEN_OPTS="-Xmx2g -Xms1g"
  ```
  or in IDE run configuration

### Memory Leaks
**Symptoms**: Application memory usage grows steadily over time until crash
**Diagnosis**:
- OutOfMemoryError: Java heap space
- Steady increase in memory usage visible in monitoring
**Solutions**:
- Identify what's consuming memory:
  - Use heap profiler (VisualVM, YourKit, etc.)
  - Check for collections that grow without bounds
  - Look for static fields holding references
  - Check for unclosed resources (streams, connections, etc.)
- Common causes in Java web apps:
  - HttpSession not expiring (check session timeout)
  - Caches without eviction policies
  - Drivers/registers not unloaded
  - ClassLoader leaks (especially in OSGi environments)
- Increase heap size temporarily to buy time for diagnosis
- Enable heap dump on OOM:
  ```
  -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/path/to/heapdump.hprof
  ```
- Review code for:
  - Static collections that accumulate data
  - ThreadLocal variables not cleaned up
  - Unregistered listeners/callbacks
  - ByteBuffer or direct buffer leaks

### Database Connection Issues Under Load
**Symptoms**: Application works fine with light load but fails under concurrent usage
**Diagnosis**:
- Connection pool exhausted
- Database max_connections too low
- Long-running transactions holding connections
**Solutions**:
- Increase HikariCP maximum pool size:
  ```
  spring.datasource.hikari.maximum-pool-size=50
  ```
- Increase PostgreSQL max_connections (requires restart):
  ```sql
  -- In postgresql.conf
  max_connections = 200
  ```
  Then: `SELECT pg_reload_conf();` or restart PostgreSQL
- Identify and fix long-running transactions:
  - Look for @Transactional methods doing too much work
  - Break large operations into smaller chunks
  - Use pagination for large result sets
  - Ensure proper transaction boundaries
- Enable connection leak detection:
  ```
  spring.datasource.hikari.leak-detection-threshold=60000
  ```
- Monitor actual usage:
  ```sql
  SELECT * FROM pg_stat_activity WHERE state = 'active';
  SELECT * FROM pg_stat_database;
  ```

## API Issues

### Endpoints Returning 404
**Symptoms**: API endpoints return 404 Not Found
**Diagnosis**:
- Application not running
- Incorrect URL
- Controller not scanned/mapped
**Solutions**:
- Verify application is running and accessible at root level
- Check URL spelling and case sensitivity
- Ensure component scanning includes API package:
  - @SpringBootApplication should scan MEDISIUM package
  - Or explicitly specify: @SpringBootApplication(scanBasePackages = {"MEDISIUM"})
- Check logs for controller initialization messages
- Verify dependencies include spring-boot-starter-web

### Endpoints Returning 403 Forbidden
**Symptoms**: Authenticated users get 403 Forbidden on API endpoints
**Diagnosis**:
- User lacks required role/authority
- Method not allowed (POST to GET-only endpoint)
- CSRF protection blocking request
**Solutions**:
- Verify user roles in database:
  ```sql
  SELECT role FROM application_users WHERE username = 'current_user';
  ```
- Check endpoint method requirements (GET, POST, PUT, DELETE)
- For POST/PUT/DELETE: Ensure CSRF token is included:
  - Get token: GET /api/csrf
  - Send header: X-XSRF-TOKEN: <token>
- Verify authority expressions in SecurityConfig match user roles
- Check if user account is enabled and not locked
- Ensure authentication is working (check SecurityContext in logs)

### API Returning 500 Internal Server Error
**Symptoms**: API endpoints return 500 errors with stack traces
**Diagnosis**:
- Unhandled exceptions in service layer
- Validation failures
- Database constraint violations
- Null pointer exceptions
**Solutions**:
- Check application logs for full stack trace
- Enable detailed error messages temporarily for debugging:
  ```
  server.error.include-message=always
  server.error.include-binding-errors=always
  ```
- Common causes:
  - ConstraintViolationException: @Valid annotations failing
  - DataIntegrityViolationException: Database constraints (unique, not null, foreign key)
  - MethodArgumentNotValidException: Request body validation failure
  - HttpMessageNotReadableException: Invalid JSON in request
  - NullPointerException: Missing null checks
- Fix root cause in service/controller code
- Consider improving error handling with @ControllerAdvice for better client feedback

## UI/UX Issues

### Pages Not Styling Correctly
**Symptoms**: Pages appear unstyled, missing CSS/JavaScript
**Diagnosis**:
- Static resources not being served
- Incorrect paths in template
- Browser caching old versions
**Solutions**:
- Check browser console for 404 errors on CSS/JS files
- Verify static resources exist in classpath:
  - `src/main/resources/static/css/app.css`
  - `src/main/resources/static/js/app.js`
- Ensure Spring Boot is serving static resources (default behavior)
- Try hard refresh: Ctrl+F5 or Cmd+Shift+R
- Clear browser cache
- Check for typos in th:href or th:src attributes in templates
- Verify context path is correct in URLs (usually empty for root)

### JavaScript Functionality Not Working
**Symptoms**: Interactive elements (dropdowns, modals, form validation) not working
**Diagnosis**:
- JavaScript errors in console
- Failed to load JS files
- Conflicting libraries
**Solutions**:
- Open browser developer tools (F12)
- Check Console tab for JavaScript errors
- Check Network tab for failed JS requests
- Ensure jQuery or other libraries are properly loaded
- Check for $ is not defined or similar errors
- Verify script tags in HTML have correct paths
- Consider updating to newer versions of libraries if compatible
- Check for conflicts between multiple JS libraries

### Form Validation Not Working
**Symptoms**: Forms submit despite validation errors, or valid forms rejected
**Diagnosis**:
- Client-side validation bypassed
- Server-side validation too strict/too lenient
- Model binding issues
**Solutions**:
- Check browser console for validation script errors
- Verify form fields have correct validation attributes
- Ensure server-side validation matches client-side expectations
- Check @Valid annotations on controller method parameters
- Verify Bean Validation annotations on model fields
- Check that BindingResult is present after @Validated parameter:
  ```java
  public ResponseEntity<?> create(@Valid @RequestBody Patient patient, BindingResult bindingResult) {
      if (bindingResult.hasErrors()) {
          // Handle validation errors
      }
      // ...
  }
  ```
- Test with both valid and invalid data to isolate issue
- Consider using frontend validation libraries if client-side validation is complex

## Environment Specific Issues

### Windows-Specific Problems
**Symptoms**: Application behaves differently on Windows vs Linux/Mac
**Diagnosis**:
- Path separator issues (\ vs /)
- Line ending differences (CRLF vs LF)
- Case sensitivity differences (Windows filesystem case-insensitive)
- Service/process management differences
**Solutions**:
- Use forward slashes in paths when possible (Java handles them)
- Ensure consistent line endings (use LF in repository)
- Be careful with case-sensitive references (package names, imports, etc.)
- Use platform-independent Java APIs where possible
- Test on target deployment environment
- Use appropriate service managers:
  - Windows: Services control panel or nssm
  - Linux: systemd
  - Mac: launchd or brew services

### Docker-Specific Problems
**Symptoms**: Container fails to start or behaves incorrectly
**Diagnosis**:
- Container exits immediately
- Cannot connect to services from within container
- Permission issues
- Resource constraints
**Solutions**:
- Check container logs: `docker compose logs <service>`
- Ensure required ports are exposed and mapped
- Verify volume mounts are correct
- Check USER directive in Dockerfile (avoid running as root)
- Check healthcheck configurations
- Increase container resources if needed:
  ```yaml
  deploy:
    resources:
      limits:
        cpus: "2.0"
        memory: 2G
    reservations:
      cpus: "500m"
      memory: 500M
  ```
- Test container image manually:
  ```bash
  docker run -it --rm medisium-backend bash
  ```
- Check entrypoint and command directives
- Verify environment variables are passed correctly
- Use docker compose profiles for environment-specific configurations

### Cloud Deployment Issues
**Symptoms**: Application works locally but fails in cloud environment
**Diagnosis**:
- Environment variables not set correctly
- Missing secrets/configuration
- Network/security group restrictions
- Different infrastructure (load balancers, managed databases)
**Solutions**:
- Check cloud provider logs (AWS CloudWatch, Azure Monitor, GCP Logging)
- Verify environment variables in cloud console
- Test connectivity to managed services (RDS, Cloud SQL, etc.)
- Check security groups/firewall rules allow necessary traffic
- Ensure application binds to 0.0.0.0 not localhost
- Check for cloud-specific connection string formats
- Review cloud provider documentation for Java/Spring Boot best practices
- Use managed services where possible (managed PostgreSQL, managed Redis, etc.)

## Debugging Techniques

### Enabling Debug Logging
**Temporary debug logging** for troubleshooting:
```bash
# Enable debug for specific package
logging.level.org.springframework.security=DEBUG
logging.level.org.hibernate.SQL=DEBUG
logging.level.com.medisium=DEBUG

# Or enable all debug logging
logging.level.root=DEBUG
```
Add to application.properties or via environment variable:
```
LOGGING_LEVEL_ORG_SPRINGFRAMEWORK_SECURITY=DEBUG
```

### Profiling Performance Issues
**CPU Profiling**:
```bash
# Linux/Java Flight Recorder
java -XX:StartFlightRecording:duration=60s,filename=recording.jfr -jar app.jar

# Async Profiler
./profiler.sh -d 60 -f profile.html -e itimer,alloc java_pid
```

**Memory Profiling**:
```bash
# Heap dump on OOM
-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/tmp/heapdump.hprof

# Heap dump on demand
jmap -dump:live,format=b,file=heapdump.hprof <pid>

# Analyze with Eclipse MAT or jhat
```

### Database Query Analysis
**Enable SQL logging**:
```properties
spring.jpa.show-sql=true
spring.jpa.properties.hibernate.format_sql=true
logging.level.org.hibernate.type.descriptor.sql=trace
```

**Check slow queries**:
```sql
-- PostgreSQL
SELECT * FROM pg_stat_statements ORDER BY mean_time DESC LIMIT 10;
```

**Explain query plans**:
```sql
EXPLAIN ANALYZE SELECT * FROM appointment WHERE patient_id = 123;
```

### Remote Debugging
**Enable JDWP debugging**:
```bash
# Add to MAVEN_OPTS or JAVA_TOOL_OPTIONS
-Xdebug -Xrunjdwp:transport=dt_socket,server=y,suspend=n,address=5005

# Then connect IDE to port 5005
```

### Verbose Startup
**Enable verbose class loading**:
```
-verbose:class
```

**Log startup details**:
```
DEBUG org.springframework.boot
```

### Request Tracing
**Add tracing filter or use**:
- Spring Cloud Sleuth
- Zipkin/Jakarta Tracing
- Custom filter to log request/response details

## Emergency Procedures

### Application Completely Down
1. Check if server is reachable: `ping server_ip`
2. Check if SSH/management access works
3. Check application logs for recent errors
4. Verify critical services (database, message queue) are running
5. Restart application service
6. If fails to start, check logs for startup errors
7. Consider restoring from backup if corruption suspected

### Database Unavailable
1. Verify database server is reachable: `telnet db_host 5432`
2. Check database service status
3. Verify network connectivity/firewall
4. Check database logs for errors
5. Restart database service if needed
6. Check for resource exhaustion (disk space, memory)
7. Consider failover to replica if available
8. Restore from backup as last resort

### Data Corruption Suspected
1. Take immediate read-only backup
2. Do NOT write to suspected corrupted database
3. Run database consistency checks:
   ```bash
   # PostgreSQL
   pgcheck -h host -U username databasename
   # or
   psql -U username -h host -c "SELECT * FROM pg_check_corrupted();"
   ```
4. Identify extent and type of corruption
5. Repair if possible (using pg_dump/pg_restore for logical corruption)
6. Restore from clean backup if corruption severe
7. Investigate root cause to prevent recurrence

## Getting Help

When seeking help, please provide:
1. **Exact error messages** from logs
2. **Steps to reproduce** the issue
3. **Environment details**:
   - OS and version
   - Java version (`java -version`)
   - Maven version (`mvn -v`)
   - Database version and type
   - Any relevant environment variables
4. **Recent changes** made before issue appeared
5. **What you've already tried**
6. **Relevant log excerpts** (with sensitive info removed)
7. **Expected vs actual behavior**

Remember to never share passwords, API keys, or other sensitive information when asking for help.

---
*Last updated: 2026-10-23*
*For Medisium version 1.0.0*
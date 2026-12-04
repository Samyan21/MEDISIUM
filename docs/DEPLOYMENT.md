# Medisium Deployment Guide

This document provides detailed instructions for deploying the Medisium hospital management system in various environments.

## Table of Contents
1. [Deployment Overview](#deployment-overview)
2. [Prerequisites](#prerequisites)
3. [Environment Preparation](#environment-preparation)
4. [Containerized Deployment (Docker/Docker Compose)](#containerized-deployment)
5. [Traditional Server Deployment](#traditional-server-deployment)
6. [Cloud Deployment Options](#cloud-deployment-options)
7. [Post-Deployment Configuration](#post-deployment-configuration)
8. [Scaling and High Availability](#scaling-and-high-availability)
9. [Monitoring and Maintenance](#monitoring-and-maintenance)
10. [Backup and Disaster Recovery](#backup-and-disaster-recovery)
11. [Troubleshooting Deployment Issues](#troubleshooting-deployment-issues)

## Deployment Overview

Medisium can be deployed in multiple ways depending on your infrastructure, scale requirements, and operational preferences:

1. **Containerized (Recommended)**: Docker Compose for development/testing, Docker Swarm/Kubernetes for production
2. **Traditional**: Direct deployment on virtual machines or bare metal servers
3. **Cloud-Native**: AWS ECS/EKS, Azure Container Apps/AKS, Google Cloud Run/GKE
4. **Hybrid Combinations**: Mix of the above based on specific needs

All deployment methods share the same core application artifact: a Spring Boot fat JAR file.

## Verified Local Windows Workflow

From PowerShell in the `backend` directory, use the repository scripts:

```powershell
.\test-local.ps1
.\start-local-demo.ps1
```

The test script selects Java 21 and starts or verifies the isolated PostgreSQL cluster configured by `MEDISIUM_LOCAL_DEMO_PORT` and `MEDISIUM_LOCAL_DEMO_DATA_DIR` in `backend/.env`. It connects tests only to that cluster's `medisium_test` database and refuses an unverified server or an unexpected datasource URL. It does not use the standard PostgreSQL port. The demo script uses the same isolated cluster's separate `medisium` database and listens on `http://127.0.0.1:8081/login` by default. Leave the PowerShell window open while using the demo; press `Ctrl+C` there to stop the app. The PostgreSQL cluster remains in the project's `backend/target` directory for the next run.

Keep `backend/.env` local and out of version control. The demo script reads the configured hospital account and database password without printing their values. It does not modify the existing Windows PostgreSQL service or its data directory.

The frontend is served by Spring Boot and Thymeleaf; it has no separate frontend build pipeline. Run `test-local.ps1` for backend and rendered-view tests. The n8n appointment workflow is documented in `ops/n8n/README.md`; it remains inactive until the n8n header-auth and SMTP credentials are configured and the production webhook URL is placed in local environment configuration.

This local workflow is a development verification path, not a production deployment. Production still needs deployment-specific database, mail, n8n, HTTPS, backup, and operational settings reviewed and supplied outside the repository.

## Prerequisites

### Software Requirements
- **Java**: JDK 21 (LTS) - OpenJDK or Oracle JDK
- **Build Tool**: Maven 3.6+ (for building from source)
- **Container Runtime**: Docker 20.10+ (for containerized deployment)
- **Orchestration**: Docker Compose, Docker Swarm, or Kubernetes (for multi-container deployments)
- **Database**: PostgreSQL 13+ (recommended) or compatible
- **Reverse Proxy**: NGINX, Apache, or Traefik (for SSL termination and load balancing)
- **Optional**: Redis (for caching), Elasticsearch (for search/logging), Mail server (for SMTP)

### Hardware Requirements
Minimum for development/testing:
- CPU: 2 cores
- Memory: 4 GB RAM
- Storage: 10 GB SSD
- Network: 1 Gbps

Recommended for production (small hospital):
- CPU: 4-8 cores
- Memory: 8-16 GB RAM
- Storage: 50-100 GB SSD (with room for growth)
- Network: 1 Gbps (preferably 10 Gbps for database traffic)

### Network Requirements
- Inbound: HTTP (80) and/or HTTPS (443) for web access
- Outbound: DNS (53), NTP (123), SMTP (25/587/465) for email, optional external API access
- Internal: Database port (5432 default), cache ports if used

## Environment Preparation

### 1. Certificate Preparation (for HTTPS)
For production deployment, obtain SSL/TLS certificates:
- Option 1: Use Let's Encrypt (free, automated)
- Option 2: Purchase from commercial CA (DigiCert, Sectigo, etc.)
- Option 3: Use self-signed for internal/testing (not recommended for public-facing)

Store certificates securely:
```
/etc/letsencrypt/live/yourdomain.com/
├── cert.pem
├── chain.pem
├── fullchain.pem
└── privkey.pem
```

### 2. Directory Structure
Create appropriate directory structure:
```
/opt/medisium/
├── backend/                  # Application files
│   └── medisium.jar          # Spring Boot fat JAR
├── config/                   # External configuration
│   └── application.properties
├── logs/                     # Application logs
├── backups/                  # Backup storage
└── temp/                     # Temporary files
```

Set appropriate permissions:
```bash
chown -R medisium:medisium /opt/medisium
chmod -R 750 /opt/medisium
```

### 3. Service Account
Create a dedicated system user for running the application:
```bash
# Linux
sudo useradd --system --no-create-home --shell /usr/sbin/nologin medisium

# Or create with home directory
sudo useradd --system --create-home --shell /bin/bash medisium
```

## Containerized Deployment (Docker/Docker Compose)

### 1. Using Docker Compose (Development/Testing)
The repository includes a `docker-compose.yml` file for easy development setup:

```bash
# Copy environment template and configure
cp backend/.env.example backend/.env
# Edit backend/.esc with your values

# Start services
docker compose up -d

# Verify services are running
docker compose ps

# View logs
docker compose logs -f

# Stop services
docker compose down

# Stop and remove volumes (data loss!)
docker compose down -v
```

#### docker-compose.yml Contents
```yaml
services:
  db:
    image: postgres:13-alpine
    restart: unless-stopped
    environment:
      POSTGRES_DB: medisium
      POSTGRES_USER: ${POSTGRES_USER:?Set POSTGRES_USER in .env}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?Set POSTGRES_PASSWORD in .env}
    volumes:
      - medisium_postgres_data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U \"$${POSTGRES_USER}\" -d medisium"]
      interval: 10s
      timeout: 5s
      retries: 5

  app:
    build: ./backend
    restart: unless-stopped
    depends_on:
      db:
        condition: service_healthy
    environment:
      SPRING_PROFILES_ACTIVE: prod
      SPRING_DATASOURCE_URL: jdbc:postgresql://db:5432/medisium
      SPRING_DATASOURCE_USERNAME: ${POSTGRES_USER:?Set POSTGRES_USER in .env}
      MEDISIUM_DB_PASSWORD: ${POSTGRES_PASSWORD:?Set POSTGRES_PASSWORD in .env}
      # Add other required environment variables here
      MEDISIUM_BOOTSTRAP_ENABLED: ${MEDISIUM_BOOTSTRAP_ENABLED:-false}
      MEDISIUM_HTTP_PORT: ${MEDISIUM_HTTP_PORT:-8081}
    ports:
      - "${MEDISIUM_HTTP_PORT:-8081}:8081"
    healthcheck:
      test: ["CMD", "curl", "-f", "http://localhost:8081/actuator/health"]
      interval: 30s
      timeout: 10s
      retries: 3

volumes:
  medisium_postgres_data:
```

### 2. Production Docker Image
Build a production-ready Docker image:

```bash
# Build the JAR first
./mvnw clean package -DskipTests

# Build Docker image
docker build -t medisium:latest .

# Or using Dockerfile directly:
# FROM eclipse-temurin:21-jre
# COPY target/backend-0.0.1-SNAPSHOT.jar /app/medisium.jar
# EXPOSE 8081
# ENTRYPOINT ["java","-jar","/app/medisium.jar"]
```

### 3. Docker Swarm Deployment
For production Docker Swarm:

```bash
# Initialize swarm (if not already)
docker swarm init

# Deploy stack
docker stack deploy -c docker-compose.prod.yml medisium

# Check status
docker stack services medisium

# View logs
docker service logs medisium_app

# Remove stack
docker stack rm medisium
```

#### docker-compose.prod.yml (example)
```yaml
version: '3.8'

services:
  db:
    image: postgres:13-alpine
    deploy:
      replicas: 1
      placement:
        constraints: [node.role == manager]
    volumes:
      - db_data:/var/lib/postgresql/data
    environment:
      POSTGRES_DB: medisium_db
      POSTGRES_USER: ${POSTGRES_USER}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD}
    secrets:
      - db_password
    # Add healthcheck, etc.

  app:
    image: medisium:latest
    deploy:
      replicas: 3
      restart_policy:
        condition: any
        delay: 5s
        max_attempts: 3
        window: 120s
      resources:
        limits:
          cpus: "2.0"
          memory: 2G
        reservations:
          cpus: "500m"
          memory: 512MB
    ports:
      - "8081:8081"
    secrets:
      - db_password
      - jwt_secret
      - smtp_password
    # Add environment variables, healthcheck, etc.

secrets:
  db_password:
    external: true
  jwt_secret:
    external: true
  smtp_password:
    external: true

volumes:
  db_data:
```

### 4. Kubernetes Deployment
For Kubernetes environments:

```bash
# Create namespace
kubectl create namespace medisium

# Create secrets
kubectl create secret generic medisium-secrets \
  --from-literal=spring-datasource-url="jdbc:postgresql://db:5432/medisium" \
  --from-literal=spring-datasource-username="${POSTGRES_USER}" \
  --from-literal=medisium-db-password="${POSTGRES_PASSWORD}" \
  --from-literal=medisium-bootstrap-enabled="false" \
  --from-literal=medisium-http-port="8081" \
  --from-namespace=medisium

# Create ConfigMap for non-sensitive config
kubectl create configmap medisium-config \
  --from-file=backend/src/main/resources/application.properties \
  --from-namespace=medisium

# Deploy
kubectl apply -f kubernetes/

# Check status
kubectl get pods -n medisium
kubectl get services -n medisium

# View logs
kubectl logs -f deployment/medisium-backend -n medisium
```

#### Sample Kubernetes Manifests
```yaml
# kubernetes/namespace.yml
apiVersion: v1
kind: Namespace
metadata:
  name: medisium
  labels:
    name: medisium

# kubernetes/secrets.yml (apply after creating actual secrets)
apiVersion: v1
kind: Secret
metadata:
  name: medisium-secrets
  namespace: medisium
type: Opaque
data:
  # base64 encoded values
  spring-datasource-url: <base64-encoded-jdbc-url>
  spring-datasource-username: <base64-encoded-username>
  medisium-db-password: <base64-encoded-password>

# kubernetes/configmap.yml
apiVersion: v1
kind: ConfigMap
metadata:
  name: medisium-config
  namespace: medisium
data:
  application.properties: |
    # Application properties here
    server.port=${MEDISIUM_HTTP_PORT:8081}
    spring.datasource.url=${SPRING_DATASOURCE_URL}
    spring.datasource.username=${SPRING_DATASOURCE_USERNAME}
    # ... other properties

# kubernetes/deployment.yml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: medisium-backend
  namespace: medisium
spec:
  replicas: 3
  selector:
    matchLabels:
      app: medisium-backend
  template:
    metadata:
      labels:
        app: medisium-backend
    spec:
      containers:
      - name: medisium
        image: medisium:latest
        ports:
        - containerPort: 8081
        envFrom:
        - secretRef:
            name: medisium-secrets
        - configMapRef:
            name: medisium-config
        resources:
          requests:
            memory: "512Mi"
            cpu: "250m"
          limits:
            memory: "1Gi"
            cpu: "500m"
        livenessProbe:
          httpGet:
            path: /actuator/health
            port: 8081
          initialDelaySeconds: 30
          periodSeconds: 10
        readinessProbe:
          httpGet:
            path: /actuator/health
            port: 8081
          initialDelaySeconds: 5
          periodSeconds: 5
        volumeMounts:
        - name: tmp-volume
          mountPath: /tmp
      volumes:
      - name: tmp-volume
        emptyDir: {}

# kubernetes/service.yml
apiVersion: v1
kind: Service
metadata:
  name: medisium-service
  namespace: medisium
spec:
  selector:
    app: medisium-backend
  ports:
  - protocol: TCP
    port: 80
    targetPort: 8081
  type: ClusterIP
```

## Traditional Server Deployment

### 1. Manual JAR Deployment
For direct deployment on physical or virtual servers:

```bash
# 1. Prepare environment
sudo useradd --system --no-create-home --shell /usr/sbin/nologin medisium
sudo mkdir -p /opt/medisium/{backend,config,logs,backups,temp}
sudo chown -R medisium:medisium /opt/medisium
sudo chmod -R 750 /opt/medisium

# 2. Build application (on build machine or transfer pre-built JAR)
# On build machine:
./mvnw clean package -DskipTests
# Copy target/backend-0.0.1-SNAPSHOT.jar to server

# 3. Deploy JAR
sudo cp target/backend-0.0.1-SNAPSHOT.jar /opt/medisium/backend/medisium.jar
sudo chown medisium:medisium /opt/medisium/backend/medisium.jar
sudo chmod 750 /opt/medisium/backend/medisium.jar

# 4. Create configuration file
sudo vi /opt/medisium/config/application.properties
# Add required configuration (see below)

# 5. Create systemd service file
sudo vi /etc/systemd/system/medisium.service
# Add service configuration (see below)

# 6. Enable and start service
sudo systemctl daemon-reload
sudo systemctl enable medisium
sudo systemctl start medisium

# 7. Check status
sudo systemctl status medisium
sudo journalctl -u medisium -f
```

#### systemd Service File (/etc/systemd/system/medisium.service)
```ini
[Unit]
Description=Medisium Hospital Management System
After=network.target postgresql.service
Wants=postgresql.service

[Service]
Type=simple
User=medisium
Group=medisium
WorkingDirectory=/opt/medisium/backend
ExecStart=/usr/bin/java -jar \
  -Xms512m -Xmx2g \
  -XX:+UseG1GC \
  -XX:MaxGCPauseMillis=100 \
  -XX:+HeapDumpOnOutOfMemoryError \
  -XX:HeapDumpPath=/opt/medisium/backups/heapdump.hprof \
  -Djava.security.egd=file:/dev/./urandom \
  medisium.jar \
  --spring.config.location=file:/opt/medisium/config/application.properties
Restart=on-failure
RestartSec=5
StartLimitInterval=60
StartLimitBurst=3

# Limit resources (optional but recommended)
MemoryLimit=2G
CPUQuota=50%
DeviceAllow=/dev/null rw
DeviceAllow=/dev/zero rw
DeviceAllow=/dev/full rw
DeviceAllow=/dev/random rw
DeviceAllow=/dev/urandom rw

[Install]
WantedBy=multi-user.target
```

#### Configuration File (/opt/medisium/config/application.properties)
```properties
# Server
server.port=${MEDISIUM_HTTP_PORT:8081}
server.address=0.0.0.0

# Database
spring.datasource.url=${SPRING_DATASOURCE_URL:jdbc:postgresql://localhost:5432/medisium}
spring.datasource.username=${SPRING_DATASOURCE_USERNAME:postgres}
spring.datasource.password=${MEDISIUM_DB_PASSWORD}
spring.datasource.hikari.maximum-pool-size=20
spring.datasource.hikari.connection-timeout=30000
spring.datasource.hikari.idle-timeout=600000
spring.datasource.hikari.max-lifetime=1800000

# JPA/Hibernate
spring.jpa.hibernate.ddl-auto=validate
spring.jpa.show-sql=false
spring.jpa.properties.hibernate.format_sql=true
spring.jpa.open-in-view=false

# Flyway
spring.flyway.enabled=true
spring.flyway.locations=classpath:db/migration

# Security
medisium.bootstrap.enabled=false
medisium.otp.email-enabled=true
medisium.otp.from=noreply@yourdomain.com
medisium.mail.host=${MEDISIUM_MAIL_HOST}
medisium.mail.port=${MEDISIUM_MAIL_PORT:587}
medisium.mail.username=${MEDISIUM_MAIL_USERNAME}
medisium.mail.password=${MEDISIUM_MAIL_PASSWORD}
medisium.mail.smtp.auth=true
medisium.mail.smtp.starttls=true

# Session
server.servlet.session.timeout=30m
server.servlet.session.cookie.http-only=true
server.servlet.session.cookie.secure=true
server.servlet.session.cookie.same-site=strict

# File upload limits
spring.servlet.multipart.max-file-size=10MB
spring.servlet.multipart.max-request-size=12MB

# Actuator (health checks)
management.endpoints.web.exposure.include=health,info
management.endpoint.health.show-details=always

# Logging
logging.level.root=INFO
logging.level.org.springframework=WARN
logging.level.org.hibernate=WARN
```

### 2. Deploying with Application Server
Medisium can also be deployed to traditional Java application servers:

#### Tomcat Deployment
1. Build WAR instead of JAR (modify pom.xml packaging to war)
2. Deploy the WAR to Tomcat's webapps directory
3. Configure Tomcat server.xml for desired port/connector settings
4. Set up JDBC resource in Tomcat context.xml
5. Start Tomcat

#### Jetty Deployment
Similar process for Jetty - deploy WAR and configure accordingly.

## Cloud Deployment Options

### 1. AWS Deployment Options

#### Option A: AWS ECS (Elastic Container Service) with Fargate
```bash
# 1. Create ECR repository
aws ecr create-repository --repository-name medisium --region us-east-1

# 2. Build and push image
$(aws ecr get-login --no-include-email --region us-east-1)
docker build -t medisium:latest .
docker tag medisium:latest <account-id>.dkr.ecr.us-east-1.amazonaws.com/medisium:latest
docker push <account-id>.dkr.ecr.us-east-1.amazonaws.com/medisium:latest

# 3. Create task definition (JSON)
# 4. Create service and cluster
# 5. Configure Application Load Balancer
# 6. Set up RDS PostgreSQL instance
# 7. Configure service discovery if needed
```

#### Option B: AWS EKS (Elastic Kubernetes Service)
Use the Kubernetes manifests above with:
- AWS-managed control plane
- EC2 or Fargate nodes
- RDS for PostgreSQL
- ALB or NLB for ingress
- Secrets Manager or Parameter Store for secrets
- CloudWatch for logging/monitoring

#### Option C: AWS Elastic Beanstalk
```bash
# 1. Create application
eb init medisium -p java-21 --region us-east-1

# 2. Create environment
eb create medisium-prod

# 3. Configure environment variables
eb setenv SPRING_DATASOURCE_URL=jdbc:postgresql://...
eb setenv MEDISIUM_DB_PASSWORD=...
# ... other variables

# 4. Deploy
eb deploy
```

### 2. Azure Deployment Options

#### Option A: Azure Container Instances (ACI) or Azure Container Apps
#### Option B: Azure Kubernetes Service (AKS)
#### Option C: Azure App Service for Containers
#### Option D: Azure Virtual Machines (IaaS)

### 3. Google Cloud Platform Options

#### Option A: Google Kubernetes Engine (GKE)
#### Option B: Cloud Run for Anthos (fully managed)
#### Option C: Compute Engine (IaaS)
#### Option D: App Engine Flexible Environment

## Post-Deployment Configuration

### 1. Initial Setup
After first deployment:
1. Ensure `MEDISIUM_BOOTSTRAP_ENABLED=true` in environment
2. Start application - it will create initial admin user
3. Login with credentials from environment variables:
   - Username: `MEDISIUM_HOSPITAL_USERNAME`
   - Password: `MEDISIUM_HOSPITAL_PASSWORD`
   - Email: `MEDISIUM_ADMIN_EMAIL`
4. Immediately change password after first login
5. Set `MEDISIUM_BOOTSTRAP_ENABLED=false` for subsequent starts
6. Create additional users as needed via API or UI

### 2. SSL/TLS Termination
For production, terminate SSL at reverse proxy:

#### NGINX Example
```nginx
server {
    listen 443 ssl http2;
    server_name medisium.yourdomain.com;

    ssl_certificate /etc/letsencrypt/live/yourdomain.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/yourdomain.com/privkey.pem;
    ssl_trusted_certificate /etc/letsencrypt/live/yourdomain.com/chain.pem;

    # SSL Settings
    ssl_protocols TLSv1.2 TLSv1.3;
    ssl_prefer_server_ciphers on;
    ssl_ciphers ECDHE-ECDSA-AES128-GCM-SHA256:ECDHE-RSA-AES128-GCM-SHA256:ECDHE-ECDSA-AES256-GCM-SHA384:ECDHE-RSA-AES256-GCM-SHA384:ECDHE-ECDSA-CHACHA20-POLY1305:ECDHE-RSA-CHACHA20-POLY1305:DHE-RSA-AES128-GCM-SHA256:DHE-RSA-AES256-GCM-SHA384;

    # Security Headers
    add_header X-Frame-Options SAMEORIGIN;
    add_header X-Content-Type-Options nosniff;
    add_header X-XSS-Protection "1; mode=block";
    add_header Referrer-Policy "strict-origin-when-cross-origin";
    add_header Content-Security-Policy "default-src 'self'; img-src 'self' data: https:; style-src 'self' 'unsafe-inline'; font-src 'self' data:; script-src 'self' 'unsafe-inline';";

    # Location blocks
    location / {
        proxy_pass http://localhost:8081;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_cache_bypass $http_upgrade;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
    }

    # Health check endpoint
    location /actuator/health {
        access_log off;
        allow 127.0.0.1;
        deny all;
        proxy_pass http://localhost:8081;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}

# HTTP to HTTPS redirect
server {
    listen 80;
    server_name medisium.yourdomain.com;
    return 301 https://$server_name$request_uri;
}
```

#### Apache Example
```apache
<VirtualHost *:443>
    ServerName medisium.yourdomain.com
    
    SSLEngine on
    SSLCertificateFile /etc/letsencrypt/live/yourdomain.com/fullchain.pem
    SSLCertificateKeyFile /etc/letsencrypt/live/yourdomain.com/privkey.pem
    SSLCertificateChainFile /etc/letsencrypt/live/yourdomain.com/chain.pem
    
    # SSL Protocol
    SSLProtocol all -SSLv2 -SSLv3
    SSLCipherSuite ECDHE-ECDSA-AES128-GCM-SHA256:ECDHE-RSA-AES128-GCM-SHA256:ECDHE-ECDSA-AES256-GCM-SHA384:ECDHE-RSA-AES256-GCM-SHA384:ECDHE-ECDSA-CHACHA20-POLY1305:ECDHE-RSA-CHACHA20-POLY1305:DHE-RSA-AES128-GCM-SHA256:DHE-RSA-AES256-GCM-SHA384
    
    # Security Headers
    Header always set X-Frame-Options "SAMEORIGIN"
    Header always set X-Content-Type-Options "nosniff"
    Header always set X-XSS-Protection "1; mode=block"
    Header always set Referrer-Policy "strict-origin-when-cross-origin"
    Header always set Content-Security-Policy "default-src 'self'; img-src 'self' data: https:; style-src 'self' 'unsafe-inline'; font-src 'self' data:; script-src 'self' 'unsafe-inline';"
    
    ProxyPreserveHost On
    ProxyPass / http://localhost:8081/
    ProxyPassReverse / http://localhost:8081/
    
    # Health check
    ProxyPassMatch ^/actuator/health$ !
    <LocationMatch "^/actuator/health$">
        Require ip 127.0.0.1
    </LocationMatch>
    
    ErrorLog ${APACHE_LOG_DIR}/medisium_error.log
    CustomLog ${APACHE_LOG_DIR}/medisium_access.log combined
</VirtualHost>

<VirtualHost *:80>
    ServerName medisium.yourdomain.com
    Redirect permanent / https://medisium.yourdomain.com/
</VirtualHost>
```

### 3. Database Optimization
After deployment, optimize PostgreSQL:
```sql
-- Run ANALYZE to update planner statistics
ANALYZE;

-- Check and recreate indexes if needed
REINDEX DATABASE medisium;

-- Set up autovacuum (usually enabled by default)
-- Monitor and adjust as needed:
SHOW autovacuum;
SHOW vacuum_cost_delay;
SHOW vacuum_cost_page_hit;
SHOW vacuum_cost_page_miss;
SHOW vacuum_cost_page_dirty;
```

### 4. Application Warm-up
After deployment, consider warming up caches:
```bash
# Trigger some initial requests to populate caches
curl -s http://medisium.yourdomain.com/ > /dev/null
curl -s http://medisium.yourdomain.com/login.html > /dev/null
# Add other key endpoints as needed
```

## Scaling and High Availability

### 1. Horizontal Scaling (Stateless Services)
Medisium services are stateless (except for file uploads which should be stored externally):
- Add more application instances behind load balancer
- Use sticky sessions if needed for WebSocket or specific flows
- Ensure shared storage for uploads (NFS, S3-compatible, etc.)

### 2. Database Scaling Options
- **Read Replicas**: For reporting queries
- **Connection Pooling**: PgBouncer between app and database
- **Partitioning**: By date for tables like appointments, medical_records
- **Caching**: Redis for frequently accessed reference data
- **Sharding**: For very large installations (complex, consider carefully)

### 3. Load Balancer Configuration
#### Health Checks
Configure load balancer to check:
- `/actuator/health` (returns 200 when healthy)
- Or custom endpoint that checks database connectivity

#### Session Persistence
If needed for specific features:
- Cookie-based persistence (JSESSIONID)
- IP-based persistence (less preferred)
- SSL session ID persistence

### 4. Circuit Breaker Patterns
Consider implementing for external dependencies:
- Email service failures
- Third-party API integrations
- File storage services

## Monitoring and Maintenance

### 1. Health Checks
Application provides:
- `/actuator/health` - Overall health (200 when UP)
- `/actuator/info` - Application information
- Custom endpoints can be added

### 2. Metrics Collection
Enable Micrometer metrics:
```properties
# In application.properties
management.endpoints.web.exposure.include=health,info,metrics,prometheus
management.metrics.export.prometheus.enabled=true
```

Then scrape with Prometheus:
```yaml
# prometheus.yml
scrape_configs:
  - job_name: 'medisium'
    static_configs:
      - targets: ['medisium-server:8081']
    metrics_path: '/actuator/prometheus'
```

### 3. Logging Aggregation
Configure applications to send logs to central system:
- ELK Stack (Elasticsearch, Logstash, Kibana)
- Fluentd + Elasticsearch + Kibana
- Splunk
- Datadog
- Graylog
- Loki + Promtail + Grafana

### 4. Alerting Rules
Set up alerts for:
- Application downtime (health check failures)
- High error rates (5xx errors)
- High latency (95th percentile response time > threshold)
- Resource exhaustion (CPU > 85%, Memory > 85%, Disk > 90%)
- Database connection pool exhaustion
- Failed login spikes (potential brute force attack)
- Unusual geographic access patterns

### 5. Log Rotation
Configure log rotation to prevent disk space issues:
```bash
# Using logrotate (Linux)
/opt/medisium/logs/*.log {
    daily
    rotate 14
    compress
    delaycompress
    missingok
    notifempty
    create 640 medisium adminshared
    sharedscripts
    postrotate
        systemctl reload medisium >/dev/null 2>&1 || true
    endscript
}
```

### 6. Regular Maintenance Tasks
- Weekly: Check logs for warnings/errors
- Monthly: Review database performance, check index usage
- Quarterly: Test backup/restore procedures
- Annually: Full security review, penetration testing
- As needed: Apply security patches to OS, JVM, dependencies

## Backup and Disaster Recovery

### 1. Backup Strategy
Implement 3-2-1 rule:
- 3 copies of data
- 2 different media types
- 1 copy offsite

### 2. Database Backup
#### Logical Backup (Recommended for flexibility)
```bash
# Daily full backup
pg_dump -U medisium_user -h db-host -d medisium \
  | gzip > /backups/medisium_$(date +%Y%m%d_%H%M%S).sql.gz

# Retention policy: keep daily for 30 days, weekly for 12 weeks, monthly for 12 months
```

#### Physical Backup (Faster restore, same version required)
```bash
# Using pg_basebackup
pg_basebackup -h db-host -U medisium_user -D /backups/basebackup_$(date +%Y%m%d_%H%M%S) \
  -Ft -z -P -v

# Or using file system level snapshot (LVM, ZFS, storage snapshots)
```

### 3. Application Backup
Backup:
- Configuration files (`/opt/medisium/config/`)
- Custom templates or static assets (if modified)
- Uploaded files (if stored locally rather than object storage)
- SSL certificates (if not managed by separate system)
- Systemd service files or container orchestration configs

### 4. Disaster Recovery Procedures
#### RTO (Recovery Time Objective): < 4 hours
#### RPO (Recovery Point Objective): < 1 hour

**Recovery Steps**:
1. Provision new infrastructure (servers, network, storage)
2. Install OS and prerequisites (Java, etc.)
3. Restore configuration files from backup
4. Restore SSL certificates
5. Restore database from latest backup
6. Deploy application (JAR or container)
7. Start application and verify health
8. Update DNS/load balancer to point to new instances
9. Monitor closely for first 24-48 hours

### 5. Backup Validation
Regularly test backups:
- Monthly: Restore latest backup to test environment
- Quarterly: Perform full disaster recovery drill
- After major changes: Verify backup/restore works with new schema

## Troubleshooting Deployment Issues

### 1. Container Won't Start
**Symptoms**: `docker compose up` shows container exiting immediately
**Diagnosis**:
- Check container logs: `docker compose logs <service>`
- Look for Java stack traces or configuration errors
**Solutions**:
- Verify environment variables are correctly passed
- Check that required files (JAR, config) are present in image
- Validate configuration syntax
- Ensure entrypoint/command is correct
- Test image manually: `docker run -it --rm medisium bash`

### 2. Cannot Connect to Application
**Symptoms**: Browser shows connection refused or timeout
**Diagnosis**:
- Check if container/service is running: `docker compose ps` or `systemctl status medisium`
- Check ports: `netstat -tulpn | grep :8081` or `ss -tulpn | grep :8081`
- Check firewall rules
- Check reverse proxy configuration
**Solutions**:
- Start/restart service
- Fix port mapping or service binding
- Adjust firewall/security groups
- Verify reverse proxy backend configuration

### 3. Database Connection Failures in Container
**Symptoms**: Application logs show database connection errors
**Diagnosis**:
- Check if database service is running: `docker compose ps db`
- Verify network connectivity between containers
- Check database credentials in environment
- Verify database is accepting connections
**Solutions**:
- Start database service
- Fix docker-compose network configuration
- Correct credentials in .env or secrets
- Check database pg_hba.conf and postgresql.conf
- Ensure database is not maxed out on connections

### 4. Permission Issues
**Symptoms**: Application fails to write logs, uploads, or temp files
**Diagnosis**:
- Check file and directory permissions
- Verify service account has required access
- Look for "Permission denied" in logs
**Solutions**:
- Adjust ownership: `chown -R medisium:medisium /opt/medisium`
- Adjust permissions: `chmod -R 750 /opt/medisium/{logs,backups,temp}`
- Ensure tmp directory is writable
- Check SELinux/AppArmor profiles if enabled

### 5. Performance Degradation After Deployment
**Symptoms**: Application slow or unresponsive after deploying to production
**Diagnosis**:
- Check resource utilization (CPU, memory, disk, network)
- Look for garbage collection pauses in logs
- Check database query performance
- Verify connection pool settings
- Look for thread deadlocks
**Solutions**:
- Scale vertically (more CPU/RAM) or horizontally (more instances)
- Tune JVM heap size and GC settings
- Optimize database queries and add indexes
- Adjust connection pool sizes
- Review recent code changes for performance regressions
- Consider enabling caching for expensive operations

### 6. SSL/TLS Issues
**Symptoms**: Browser shows certificate errors or connection fails
**Diagnosis**:
- Check certificate validity dates: `openssl x509 -in cert.pem -text -noout`
- Verify certificate chain is complete
- Check hostname matches certificate CN/SAN
- Verify intermediate certificates are installed
- Check for mismatched certificate/private key
**Solutions**:
- Renew expired certificates
- Fix certificate chain issues
- Ensure hostname matches certificate
- Install missing intermediate certificates
- Verify private key matches certificate
- Check SNI support if multiple domains on same IP

### 7. Email Delivery Failures
**Symptoms**: OTP or notification emails not received
**Diagnosis**:
- Check mail logs for connection/authentication errors
- Verify SMTP server accessibility
- Check spam/junk folders
- Verify email addresses are correct
**Solutions**:
- Fix SMTP authentication
- Resolve network connectivity to mail server
- Correct email addresses in configuration/test data
- Check if IP is blacklisted and request delisting
- Consider using dedicated email service (SendGrid, Mailgun, etc.)

## Version Upgrade Procedures

### 1. Pre-Upgrade Checklist
- [ ] Review release notes for breaking changes
- [ ] Backup current configuration and data
- [ ] Test upgrade in staging environment
- [ ] Plan rollback procedure
- [ ] Schedule maintenance window
- [ ] Notify stakeholders of expected downtime

### 2. Upgrade Steps
1. Set `MEDISIUM_BOOTSTRAP_ENABLED=false` (if currently true)
2. Stop current application instance(s)
3. Backup database (logical backup recommended)
4. Download new version/JAR/image
5. Review any required configuration changes
6. Start new version
7. Verify health checks pass
8. Perform smoke testing of key functions
9. Monitor closely for first 30-60 minutes
10. Declare upgrade successful or initiate rollback

### 3. Rollback Procedure
1. Stop new version instances
2. Restore database from pre-upgrade backup
3. Start previous version instances
4. Verify system is functioning correctly
5. Investigate why upgrade failed and resolve issues
6. Consider trying upgrade again after fixing root cause

## Compliance and Auditing

### 1. Data Retention
Implement policies for:
- Patient records (legal requirements vary by jurisdiction)
- Audit logs (typically 6-7 years minimum)
- Financial records (typically 7 years)
- System logs (typically 90 days-1 year, depending on requirements)

### 2. Audit Logging
Ensure system logs:
- Who accessed what and when
- Data modifications (before/after values where possible)
- Failed access attempts
- Administrative changes
- Privileged operations

### 3. Regular Audits
Schedule:
- Quarterly: Access control review
- Bi-annual: Penetration testing
- Annual: Full compliance audit (HIPAA, GDPR, etc. as applicable)
- Continuous: Monitoring for anomalous behavior

## Environment-Specific Notes

### Development Environment
- Use `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`
- H2 in-memory database - no external database needed
- Console OTP enabled by default for easy testing
- Debugging tools enabled
- Less restrictive caching
- Detailed error messages

### Testing Environment
- Similar to production but with synthetic data
- May use separate database instance
- Often includes additional monitoring and test instrumentation
- Performance and load testing environment

### Staging Environment
- Near-identical to production
- Uses anonymized copy of production data
- Final verification before production deployment
- Performance testing under realistic loads

### Production Environment
- Highest security and reliability requirements
- Strict change control procedures
- Comprehensive monitoring and alerting
- Regular backup validation
- Planned maintenance windows
- Disaster recovery testing

## Glossary of Deployment Terms

- **Blue/Green Deployment**: Deployment strategy where two identical production environments exist, only one serving live traffic at a time
- **Canary Deployment**: Releasing to small subset of users before full rollout
- **Rolling Update**: Gradually replacing instances in a pool
- **Immutable Infrastructure**: Servers are never modified after deployment; changes require new instances
- **Infrastructure as Code (IaC)**: Managing infrastructure through machine-readable definition files
- **Service Mesh**: Dedicated infrastructure layer for handling service-to-service communication
- **Observability**: Ability to understand internal system state from external outputs (logs, metrics, traces)
- **SLA**: Service Level Agreement - formal commitment on service quality
- **SLO**: Service Level Objective - target value for service quality measure
- **SLI**: Service Level Indicator - carefully defined quantitative measure of service quality
- **MTBF**: Mean Time Between Failures - measure of reliability
- **MTTR**: Mean Time To Recover - average time to recover from failure
- **RPO**: Recovery Point Objective - maximum targeted period in which data might be lost
- **RTO**: Recovery Time Objective - targeted duration to settle after disruption

## Final Checklist Before Going Live

### Pre-Launch Verification
- [ ] All tests pass in staging environment
- [ ] Backup and restore procedures tested
- [ ] Security scan completed (OWASP ZAP, Nessus, etc.)
- [ ] Performance tested under expected load
- [ ] Documentation completed and reviewed
- [ ] Runbook procedures documented and tested
- [ ] On-call rotation established
- [ ] Communication plan for incidents established
- [ ] Regulatory compliance verified (if applicable)
- [ ] User acceptance testing completed and signed off

### Launch Day Procedures
- [ ] Notify stakeholders of deployment window
- [ ] Final backup taken
- [ ] Deployment executed according to plan
- [ ] Smoke testing performed immediately after deployment
- [ ] Enhanced monitoring enabled for first 24-48 hours
- [ ] Post-deployment review scheduled
- [ ] Rollback plan ready if needed

---
*Last updated: 2026-10-07*
*For Medisium version 1.0.0*

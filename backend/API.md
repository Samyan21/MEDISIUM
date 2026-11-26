# MediSium API

Base URL: `http://localhost:8081`

The JSON API is under `/api`. It uses the same Spring Security user as the application. `/api/health` is public and reports readiness (`UP` only when PostgreSQL is reachable; otherwise HTTP 503); other API routes require authentication except the one-tap ambulance request and token-based ambulance status endpoint. `GET /api` lists the endpoint groups.

## Authentication and CSRF

HTTP Basic is disabled so it cannot bypass the second verification step. Sign in through the form at `/login` using the matching hospital or patient portal, then submit the generated six-digit code at `/verify-otp`. The local demo code is printed in the backend terminal only when `MEDISIUM_OTP_CONSOLE_ENABLED=true`; for production, configure SMTP settings to enable email delivery of OTP codes. Keep the authenticated session cookie for API calls. For state-changing requests, first call `GET /api/csrf` and retain the `XSRF-TOKEN` cookie. Send the returned token in the `X-XSRF-TOKEN` header, along with the session and CSRF cookies, on `POST`, `PUT`, `PATCH`, and `DELETE` requests.

Password recovery is an HTML flow at `/forgot-password`: submit a username or registered email, then enter the six-digit code and a new password. It shares the OTP limits and delivery configuration. The request response is generic to avoid exposing which usernames/emails are registered.

## Dashboard

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/dashboard/summary` | Counts and the latest five appointments |

## Administrator account management

The HTML account manager is `/admin/users` and is restricted to administrators. API account management is also administrator-only; account passwords are never returned by the API.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/admin/users` | List usernames, email addresses, roles, and enabled state |
| POST | `/api/admin/users` | Create an account with a BCrypt password hash |
| PUT | `/api/admin/users/{id}` | Change role or verification email; change password when a new value is provided |
| PATCH | `/api/admin/users/{id}/enabled` | Enable or disable an account; the current admin and final active admin cannot be disabled |

## Patients

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/patients?name={text}` | List/search patients |
| GET | `/api/patients/{id}` | Read a patient |
| POST | `/api/patients` | Create a patient |
| PUT | `/api/patients/{id}` | Replace a patient |
| DELETE | `/api/patients/{id}` | Delete a patient with no linked records |

## Doctors and departments

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/doctors?department={name}&status={status}` | List/filter doctors |
| GET/POST | `/api/doctors[/{id}]` | Read/create a doctor |
| PUT/DELETE | `/api/doctors/{id}` | Update/delete an unreferenced doctor |
| GET | `/api/departments` | List departments |
| GET/POST | `/api/departments[/{id}]` | Read/create a department |
| PUT/DELETE | `/api/departments/{id}` | Update/delete a department |

## Appointments and smart scheduling

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/appointments?patientId=&doctorId=&date=&status=` | List/filter appointments |
| GET | `/api/appointments/{id}` | Read an appointment |
| GET | `/api/appointments/available-slots?doctorId={id}&date=yyyy-MM-dd` | Get available slots for a doctor |
| POST | `/api/appointments` | Create a slot-validated appointment |
| PUT | `/api/appointments/{id}` | Reschedule/update an appointment |
| POST | `/api/appointments/{id}/cancel` | Cancel and retain an appointment |
| DELETE | `/api/appointments/{id}` | Delete an appointment without linked records |

Appointment slots are available from 09:00 to 17:00, use the doctor's available weekdays and consultation duration, and reject past or overlapping appointments. Date values use `yyyy-MM-dd`; time values use `HH:mm`.

Hospital staff use `/api/appointments` for hospital-wide scheduling. Doctor accounts are denied access to these routes and instead use the scoped workspace routes below. Patient self-service is available in the patient portal: `POST /patient/appointments` books with form fields `doctorId`, `appointmentDate`, `appointmentTime`, and `reason`; `POST /patient/appointments/{id}/cancel`, `POST /patient/appointments/{id}/reschedule`, and `POST /patient/appointments/{id}/check-in` operate only on an appointment owned by the signed-in patient's linked profile. Check-in opens 60 minutes before the appointment and closes at the end of the slot; it is only available on the appointment date.

Queue positions are recalculated on check-in and consultation transitions. Only today's checked-in patients receive positions; completed, cancelled, future, and not-yet-arrived appointments are excluded. Emergency and urgent checked-in patients are prioritized, while an active consultation remains at the queue head. Estimated waits use the doctor's consultation duration unless at least three completed consultations provide usable duration history. Waits are estimates, not clinical service guarantees.

Doctor portal actions are limited to a uniquely linked doctor profile. The HTML workspace is `/doctor/home`; start and completion actions are `POST /doctor/appointments/{id}/start` and `POST /doctor/appointments/{id}/complete`.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/doctor/appointments` | List appointments assigned to the signed-in doctor |
| GET | `/api/doctor/records` | List records authored by the signed-in doctor |
| GET | `/api/doctor/prescriptions` | List prescriptions authored by the signed-in doctor |

## Ambulance requests and live tracking

The request page at `/ambulance/request` calls the browser Geolocation API after the user taps the request button. The browser still requires the user to grant location permission, and location access works on HTTPS or localhost. No address field is required. A private random tracking token is returned for patient status updates. The hospital dispatch board at `/ambulances` requires sign-in and polls for request and GPS updates every five seconds.

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| POST | `/api/ambulances/requests` | Public + CSRF token | Create a request with GPS coordinates and optional caller details |
| GET | `/api/ambulances/requests` | Signed-in staff | List requests for the dispatch board |
| GET | `/api/ambulances/requests/{id}` | Signed-in staff | Read one dispatch request |
| GET | `/api/ambulances/tracking/{trackingToken}` | Public token link | Read limited status, ETA and shared ambulance coordinates |
| PATCH | `/api/ambulances/requests/{id}/dispatch` | Signed-in staff | Assign a call sign, optional driver details and initial ETA |
| PATCH | `/api/ambulances/requests/{id}/status` | Signed-in staff | Move a request through its allowed status transitions |
| PUT | `/api/ambulances/requests/{id}/location` | Signed-in staff/driver | Update ambulance GPS; the first GPS fix marks the unit en route |

Example request body:

```json
{
  "latitude": 19.076,
  "longitude": 72.8777,
  "accuracyMeters": 24.5,
  "contactPhone": "+91 90000 00000",
  "emergencyType": "Medical emergency",
  "notes": "Optional short note"
}
```

The driver's signed-in page at `/ambulances/driver/{id}` shares GPS only while the driver starts location sharing and keeps the page open. Live GPS requires an ambulance device/browser with location permission; this application does not itself contact or dispatch a real-world ambulance service.

## Medical records and prescriptions

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/medical-records?patientId=&doctorId=&appointmentId=` | List/filter medical records |
| GET/POST | `/api/medical-records[/{id}]` | Read/create a medical record |
| PUT/DELETE | `/api/medical-records/{id}` | Update/delete a medical record |
| GET | `/api/prescriptions?patientId=&doctorId=&appointmentId=` | List/filter prescriptions |
| GET/POST | `/api/prescriptions[/{id}]` | Read/create a prescription |
| PUT/DELETE | `/api/prescriptions/{id}` | Update/delete a prescription |

Record and prescription patient/doctor IDs must match the referenced appointment.

## Billing

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/billing?patientId=&appointmentId=` | List/filter bills |
| GET/POST | `/api/billing[/{id}]` | Read/create a bill |
| PUT/DELETE | `/api/billing/{id}` | Update/delete a bill |

The patient must match the billed appointment. Charge values use decimal currency amounts to two fractional digits; the server calculates `totalAmount` from the three charge fields and ignores any client-supplied total.

## Responses

Create operations return `201 Created` and a `Location` header. Reads and updates return `200 OK`; successful deletes return `204 No Content`. Missing records return `404`, invalid input or scheduling conflicts return `400`, and deletes blocked by linked data return `409`. Error responses include a timestamp, status, message, and field details when validation fails.

## Local test database

`test-local.ps1` initializes a local PostgreSQL 18 test cluster on `127.0.0.1:55432` if needed, creates `medisium_test`, and runs the suite against that database. Integration test datasource properties are fixed to the test database name; never configure them to point at the `medisium` demo or another database with user data.

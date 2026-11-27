# MediSium appointment confirmation workflow

The workflow in `workflows/medisium-appointment-confirmation.json` accepts appointment-created events from the Spring backend, validates the payload, sends a confirmation email, and returns a JSON response. The export intentionally contains no secrets or n8n credential IDs. It is inactive until the receiving n8n instance is configured.

## Import and configure

1. Import the JSON file into the intended n8n instance.
2. In the Webhook node, create/select a **Header Auth** credential with header name `X-Medisium-Signature` and a value matching the local `MEDISIUM_N8N_SECRET` used by the backend. Attach that credential to the node.
3. In **Send Confirmation Email**, create/select an SMTP credential approved for this environment. Set `MEDISIUM_OTP_FROM` to a valid sender address accepted by that SMTP account.
4. Save and activate the workflow. Copy the node's **Production URL** into the local `MEDISIUM_N8N_URL`, set local `MEDISIUM_N8N_ENABLED=true`, and restart MediSium.
5. Test with synthetic patient data and an address you control. Check n8n's execution history and the HTTP response before using any real records.

Do not commit `.env`, n8n credentials, or export files that contain credential values. The workflow receives patient name, email, appointment date/time, doctor details, and reason, then passes email content to the configured SMTP provider. Use only an approved, appropriately secured n8n/SMTP environment for real patient data; do not send real records through an unreviewed external service.

## Current verification

The JSON structure and embedded Code-node JavaScript syntax have been checked locally. The repository environment has no local n8n executable or listener, and no n8n Header Auth or SMTP credential was available, so importing, activating, webhook authentication, and actual email delivery have not been end-to-end tested. Do not mark this integration operational until those steps succeed in the target n8n instance.

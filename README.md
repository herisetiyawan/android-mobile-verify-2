# SMS & Call Gateway for Android (`Smscallgateway`)

`Smscallgateway` is a powerful Android application designed to act as a bridge between your Android device and your backend systems. It enables **webhook forwarding** for incoming SMS messages and phone calls, and provides a built-in **Local REST API Server** (powered by Ktor CIO) allowing you to send outgoing SMS messages programmatically via HTTP requests.

---

## Key Features

1. **Webhook Forwarding**:
   - **Incoming SMS**: Forwards received SMS messages (`sms.received`) to your configured webhook URL.
   - **Incoming Calls**: Forwards call state changes (`call.state_changed`: RINGING, OFFHOOK, IDLE, MISSED, ENDED) to your webhook URL.
   - **Offline Queue & Retries**: Automatically queues failed webhook deliveries in a local Room database and retries them with exponential backoff using WorkManager.

2. **Local REST API Server**:
   - Embedded Ktor CIO HTTP server running directly on your Android device.
   - Secure API Key authentication (`Bearer <API_KEY>`).
   - **Send SMS Endpoint**: Send text messages through specific SIM slots (`sim_slot`).

3. **Activity Logs & Health Monitoring**:
   - Real-time logging of webhook deliveries, SMS sends, and call events with status tracking (`SUCCESS`, `PENDING`, `QUEUED`, `FAILED`).
   - Health check endpoint and dashboard statistics.

---

## App Configuration

Launch the app and navigate to the **Config** screen to configure:

* **Webhook URL**: The destination endpoint URL (must start with `http://` or `https://`) where incoming SMS and call payloads are posted.
* **Webhook Secret / Auth Header**: Optional secret token header (default: `X-Webhook-Secret`) included in webhook requests.
* **Local REST API Server**: Enable/disable the local HTTP server, configure the server port (e.g., `8080`), and generate or view your secure Bearer **API Key**.

---

## Webhook Payload Formats

### 1. Incoming SMS Payload (`sms.received`)
```json
{
  "event": "sms.received",
  "message_id": "uuid-string",
  "from": "+1234567890",
  "body": "Hello from SMS!",
  "sim_slot": 0,
  "subscription_id": 1,
  "timestamp": "2026-12-27T12:34:56.789Z",
  "device_model": "Google Pixel 8"
}
```

### 2. Incoming Call Payload (`call.state_changed`)
```json
{
  "event": "call.state_changed",
  "call_id": "uuid-string",
  "from": "+1234567890",
  "state": "RINGING",
  "duration_seconds": null,
  "sim_slot": 0,
  "timestamp": "2026-12-27T12:34:56.789Z",
  "device_model": "Google Pixel 8"
}
```

---

## Outgoing SMS API

To send an SMS from an external client or script via the app's local API server:

### Endpoint
```http
POST /api/send-sms
```

### Headers
* `Content-Type`: `application/json`
* `Authorization`: `Bearer <YOUR_APP_API_KEY>`

### Request Body (`SendSmsRequest`)
```json
{
  "to": "+1234567890",
  "message": "Hello from local API client!",
  "sim_slot": 0
}
```
* `to` *(String, Required)*: Recipient phone number.
* `message` *(String, Required)*: SMS body text.
* `sim_slot` *(Integer, Optional)*: SIM card slot index (`0` for SIM 1, `1` for SIM 2). Omit to use default SIM.

### Response (`SendSmsResponse`)
```json
{
  "success": true,
  "message_id": "uuid-string",
  "parts": 1,
  "sim_slot": 0,
  "error": null,
  "timestamp": "2026-12-27T12:34:56.789Z"
}
```

---

## Health Check Endpoints

To check if the local REST API server is up and running:

### Endpoints
* `GET /health`
* `GET /healthcheck`

### Response (`HealthResponse`)
```json
{
  "status": "healthy",
  "service": "sms-call-gateway",
  "uptime_seconds": 120,
  "local_ip": "192.168.1.50",
  "outgoing_api_enabled": true,
  "battery_level_pct": 85,
  "signal_strength_dbm": -65,
  "timestamp": "2026-12-27T12:34:56.789Z"
}
```

---

## Required Android Permissions

The app requests the following runtime permissions to function correctly:
* `SEND_SMS`: Required to send outgoing SMS messages via API.
* `RECEIVE_SMS` / `READ_SMS`: Required to detect and forward incoming SMS.
* `READ_PHONE_STATE` / `READ_CALL_LOG`: Required to monitor incoming calls and phone state changes.

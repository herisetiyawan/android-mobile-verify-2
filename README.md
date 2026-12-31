# SMS & Call Gateway for Android (`Smscallgateway`)

`Smscallgateway` is a powerful Android application designed to act as a bridge between your Android device and backend systems. It enables **webhook forwarding** for incoming SMS messages and phone calls, features an offline-first **background SMS send queue with task polling**, and provides a built-in **Local REST API Server** (powered by Ktor CIO) to send outgoing SMS messages programmatically via HTTP requests.

---

## Key Features

1. **Background Task Polling & Offline SMS Queue**:
   - **Absolute Pull URL**: Periodically fetches pending tasks (`GET`) from a custom absolute URL endpoint.
   - **Optional Auth Header**: Supports an optional custom header name and secret key for external API authentication on all polling requests (`GET` and `PATCH`).
   - **Endpoint Validation**: Automatically tests the pull URL with an HTTP request before saving; settings are only saved if the server responds with **HTTP 200 OK**.
   - **Local Room Database Queue**: Enqueues fetched SMS tasks into a local Room database (`sms_queue`) with deduplication by task ID.
   - **Asynchronous Background Processor**: Sends queued SMS messages sequentially in the background, updates local queue state, and reports execution status (`PATCH`) back to the remote server upon completion or max retry failure.

2. **Webhook Forwarding**:
   - **Incoming SMS**: Forwards received SMS messages (`sms.received`) to your configured webhook URL.
   - **Incoming Calls**: Forwards call state changes (`call.state_changed`: RINGING, OFFHOOK, IDLE, MISSED, ENDED) to your webhook URL.
   - **Offline Queue & Retries**: Automatically queues failed webhook deliveries in a local Room database and retries them with exponential backoff using WorkManager.

3. **Local REST API Server**:
   - Embedded Ktor CIO HTTP server running directly on your Android device.
   - Secure API Key authentication (`Bearer <API_KEY>`).
   - **Send SMS Endpoint**: Send text messages programmatically through specific SIM slots (`sim_slot`).

4. **Activity Logs & Health Monitoring**:
   - Real-time logging of webhook deliveries, SMS sends, and call events with status tracking (`SUCCESS`, `PENDING`, `QUEUED`, `FAILED`).
   - Health check endpoint (`/health` and `/healthcheck`) and dashboard statistics.

---

## App Configuration & How to Use

Launch the app and navigate to the **Config** tab:

### 1. Webhook Forwarding Configuration
* **Webhook URL**: Destination endpoint (e.g. `https://example.com/webhooks/gateway`) where incoming SMS and call payloads are posted.
* **Auth Header Name**: Optional secret header name (default: `X-Webhook-Secret`).
* **Webhook Secret / Token**: Secret token sent in the configured header.
* **Test Webhook**: Click to send a test ping payload (`gateway.ping`) and verify your server response.

### 2. Local REST API Server Configuration
* **Server Port**: Port number (e.g. `8080`) for the local CIO HTTP server.
* **Bearer API Key**: View, copy, or regenerate the secure Bearer token required for local API calls.

### 3. Background Task Polling Configuration
* **Enable Polling Worker**: Toggle to enable or disable background task polling.
* **Absolute Pull URL**: Full absolute URL endpoint (e.g. `https://example.com/api/v1/messages`) to poll for pending SMS/Call tasks.
* **Auth Header Name**: Optional custom header name for polling requests (default: `X-Polling-Secret`).
* **Polling Auth Key / Secret (optional)**: Optional secret key/token sent in the configured header for all polling requests.
* **Interval (seconds)**: Delay between polling cycles (minimum 3 seconds).
* **Save / Validation Rule**: Clicking **Save** or enabling polling triggers an automatic validation HTTP `GET` request. The app will **only save settings** if the endpoint responds with **HTTP 200 OK**. If the server returns any non-200 code or network error, changes are discarded and an error message is displayed.

---

## Background Task Polling API Specification

### 1. Fetching Pending Messages (`GET`)
The app periodically issues an HTTP `GET` request to the configured **Absolute Pull URL**:

```http
GET https://example.com/api/v1/messages
X-Polling-Secret: <YOUR_OPTIONAL_POLLING_SECRET>
```

#### Expected Server Response (`List<PendingMessageDto>`)
```json
[
  {
    "id": "task-uuid-101",
    "type": "SMS",
    "recipient": "+1234567890",
    "message_body": "Your verification code is 482910",
    "sim_slot": 0
  }
]
```
*Note: If the server returns HTTP 200 OK with an empty array `[]`, empty string, or `null`, the app handles it smoothly as 0 pending tasks without raising any errors.*

### 2. Status Callback (`PATCH`)
After an SMS task is processed in the background, the app reports status updates back to the Absolute Pull URL via `PATCH`:

```http
PATCH https://example.com/api/v1/messages
Content-Type: application/json
X-Polling-Secret: <YOUR_OPTIONAL_POLLING_SECRET>
```

#### Request Payload (`MessageStatusUpdateDto`)
```json
{
  "id": "task-uuid-101",
  "status": "SUCCESS",
  "details": null,
  "processed_at": "2026-12-27T12:34:56.789Z"
}
```
* `id`: Task ID string (e.g., `"task-uuid-101"`)
* `status`: `"SUCCESS"` or `"FAILED"`
* `details`: Error description if sending failed (`null` on success)
* `processed_at`: ISO 8601 UTC timestamp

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

## Outgoing SMS API (Local Ktor Server)

To send an SMS from a local client or script via the embedded API server:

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

The app requests the following runtime permissions:
* `SEND_SMS`: Required to send outgoing SMS messages via API and queue.
* `RECEIVE_SMS` / `READ_SMS`: Required to detect and forward incoming SMS.
* `READ_PHONE_STATE` / `READ_CALL_LOG`: Required to monitor incoming call events.

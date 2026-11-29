#!/usr/bin/env python3
"""Check the deployed admin session and authenticated STOMP without printing secrets."""
import http.cookiejar
import json
import subprocess
import urllib.request
import websocket

BASE = "https://bigbang.edder.studio"
raw = subprocess.run(["aws", "secretsmanager", "get-secret-value", "--region", "eu-west-3", "--secret-id", "bigbang-event/bootstrap-admin", "--query", "SecretString", "--output", "text"], capture_output=True, text=True, check=True).stdout
credentials = json.loads(raw)
del raw
jar = http.cookiejar.CookieJar()
opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))


def request(path, body=None, headers=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, headers=headers or {})
    with opener.open(req, timeout=15) as response:
        content = response.read()
        return json.loads(content) if content else None


csrf = request("/api/auth/csrf")
identity = request("/api/auth/admin/login", credentials, {"Content-Type": "application/json", csrf["headerName"]: csrf["token"]})
del credentials
if identity.get("role") != "ADMIN" or request("/api/auth/me").get("role") != "ADMIN":
    raise SystemExit("Administrator authentication verification failed")
print("Administrator login and session verified.", flush=True)
status = request("/api/admin/quiz/status")
print(f"Quiz status: {status['status']}" + (" (paused)" if status.get("pausedAt") else ""), flush=True)
csrf = request("/api/auth/csrf")
cookie_header = "; ".join(f"{cookie.name}={cookie.value}" for cookie in jar)
ws = websocket.create_connection("wss://bigbang.edder.studio/ws", origin=BASE, cookie=cookie_header, timeout=15)
try:
    ws.send(f"CONNECT\naccept-version:1.2\nheart-beat:0,0\n{csrf['headerName']}:{csrf['token']}\n\n\x00")
    frame = ws.recv()
    if not frame.startswith("CONNECTED\n"):
        raise SystemExit("Authenticated STOMP connection failed")
    print("Authenticated WebSocket/STOMP connection verified.", flush=True)
    ws.send("DISCONNECT\n\n\x00")
finally:
    ws.close()
csrf = request("/api/auth/csrf")
request("/api/auth/logout", {}, {"Content-Type": "application/json", csrf["headerName"]: csrf["token"]})
print("Test session logged out.")

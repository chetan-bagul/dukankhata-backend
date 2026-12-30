#!/usr/bin/env python3
"""Probe the local application only. Never log response bodies, cookies or headers."""
import http.client
import json
import sys
import time

def healthy(status, body):
    try:
        data = json.loads(body)
        return status == 200 and isinstance(data, dict) and data.get("status") == "UP"
    except (ValueError, TypeError):
        return False

def main():
    started = time.monotonic()
    conn = http.client.HTTPConnection("127.0.0.1", 8080, timeout=5)
    ok = False
    try:
        conn.request("GET", "/actuator/health")
        res = conn.getresponse()
        ok = healthy(res.status, res.read(16384))
    except (OSError, http.client.HTTPException):
        pass
    finally:
        conn.close()
    elapsed = round((time.monotonic()-started)*1000)
    print(f"health={'UP' if ok else 'FAILED'} elapsedMs={elapsed}")
    return 0 if ok else 1

if __name__ == "__main__":
    sys.exit(main())

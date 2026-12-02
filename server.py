"""Minimal example backend. Deploy behind HTTPS; never put the API key in the APK."""
import json, os
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.request import Request, urlopen
from urllib.error import HTTPError, URLError

class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path != "/chat":
            self.send_error(404); return
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if size < 1 or size > 16000:
                self.send_error(413); return
            data = json.loads(self.rfile.read(size))
            message = str(data.get("message", "")).strip()
            if not message:
                self.send_error(400, "message is required"); return
            key = os.environ["OPENAI_API_KEY"]
            payload = {
                "model": os.getenv("OPENAI_MODEL", "gpt-4o-mini"),
                "messages": [
                    {"role": "system", "content": "You are ULTRON. Reply in Bengali when the user writes Bengali."},
                    {"role": "user", "content": message}
                ]
            }
            req = Request(
                "https://api.openai.com/v1/chat/completions",
                data=json.dumps(payload).encode(),
                headers={"Authorization": "Bearer " + key, "Content-Type": "application/json"},
                method="POST"
            )
            with urlopen(req, timeout=35) as res:
                result = json.loads(res.read())
            body = json.dumps({"reply": result["choices"][0]["message"]["content"]},
                              ensure_ascii=False).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        except KeyError:
            self.send_error(500, "Server API key is not configured")
        except (ValueError, json.JSONDecodeError):
            self.send_error(400, "Invalid JSON")
        except (HTTPError, URLError, TimeoutError):
            self.send_error(502, "AI provider request failed")
        except Exception:
            self.send_error(500, "Internal server error")
    def log_message(self, fmt, *args):
        print(fmt % args)

if __name__ == "__main__":
    HTTPServer(("127.0.0.1", int(os.getenv("PORT", "8080"))), Handler).serve_forever()

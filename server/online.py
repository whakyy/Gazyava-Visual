"""Счётчик онлайна Gazyava Visual. Ничего не пишет на диск."""
import os, re, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from threading import Lock
from urllib.parse import urlparse, parse_qs

TTL, LIMIT = 150, 10000
seen, lock = {}, Lock()


class Handler(BaseHTTPRequestHandler):
    timeout = 10

    def do_GET(self):
        url = urlparse(self.path)
        sid = parse_qs(url.query).get("id", [""])[0]
        now = time.time()
        with lock:
            for key in [k for k, t in seen.items() if now - t > TTL]:
                del seen[key]
            if url.path == "/ping" and re.fullmatch(r"[0-9a-f-]{36}", sid) and (sid in seen or len(seen) < LIMIT):
                seen[sid] = now
            body = str(len(seen)).encode()
        self.send_response(200)
        self.send_header("Content-Type", "text/plain")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *args):
        pass


ThreadingHTTPServer(("0.0.0.0", int(os.environ.get("PORT", 8000))), Handler).serve_forever()

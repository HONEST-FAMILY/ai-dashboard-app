import http.server, json, os, sys, threading, time, urllib.parse
ROOT = os.path.dirname(os.path.abspath(__file__)) + "/web"
LOG = []


class H(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *a, **k):
        super().__init__(*a, directory=ROOT, **k)

    def do_GET(self):
        u = urllib.parse.urlparse(self.path)
        if u.path == "/said":
            LOG.append([time.time(), urllib.parse.unquote(u.query)])
            self.send_response(204); self.end_headers()
            return
        if u.path == "/heard":
            b = json.dumps(LOG, ensure_ascii=False).encode()
            self.send_response(200); self.send_header("content-length", str(len(b))); self.end_headers(); self.wfile.write(b)
            return
        if u.path == "/" and "guide" not in u.query and os.environ.get("MODE") == "guide":
            self.send_response(302); self.send_header("location", "/?guide"); self.end_headers()
            return
        if not os.path.exists(ROOT + u.path) or u.path == "/":
            self.path = "/index.html"
        super().do_GET()

    def log_message(self, *a):
        pass


http.server.ThreadingHTTPServer(("0.0.0.0", 3919), H).serve_forever()

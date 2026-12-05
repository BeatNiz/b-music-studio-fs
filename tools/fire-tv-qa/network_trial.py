from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from threading import Thread
import io,json,zipfile,subprocess
import os,uuid
adb=[str(Path(os.environ["LOCALAPPDATA"])/"Android/Sdk/platform-tools/adb.exe"),"-P","5047","-s","emulator-5574"]
list_name="PruebaPC-"+uuid.uuid4().hex[:12]
data=io.BytesIO()
with zipfile.ZipFile(data,"w") as z:
    z.writestr("biblioteca.json",json.dumps({"bmsBackup":1,"tracks":[],"lists":{list_name:[]}}))
class Peer(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path!="/biblioteca" or self.rfile.read(int(self.headers["Content-Length"]))!=b"clave=82736145":
            return self.send_error(403)
        self.send_response(200)
        self.send_header("Content-Length",str(len(data.getvalue())))
        self.end_headers()
        self.wfile.write(data.getvalue())
with HTTPServer(("127.0.0.1",0),Peer) as server:
    worker=Thread(target=server.serve_forever)
    worker.start()
    try:
        reply=subprocess.check_output([*adb,"shell","am","instrument","-w","-e","port",str(server.server_port),"-e","list",list_name,
                            "com.beatdocs.qa.firetv/com.beatdocs.bmusic.TvControlsTrial"],timeout=180,encoding="utf-8")
    finally:
        server.shutdown()
        worker.join()
    print(reply)
    Path(".build/tv-qa/controls.txt").write_text(reply,encoding="utf-8")
    if "INSTRUMENTATION_CODE: -1" not in reply:raise SystemExit(1)

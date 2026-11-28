// Tiny LAN download server for the PhoneKB APK (handy when a device has no adb).
// Usage: node tools/serve-apk.js   then open http://<PC-IP>:8000 on the device
const http = require("http");
const fs = require("fs");
const path = require("path");
const BUILD = path.join(__dirname, "..", "build");
const PORT = 8000;

const files = {
  "/PhoneKB.apk": "PhoneKB.apk",
  "/SimplePKB.apk": "SimplePKB.apk",
  "/SimplePKB-Bridge.apk": "SimplePKB-Bridge.apk",
  "/PhoneKB-Pad-iPad-test.apk": "PhoneKB-Pad-iPad-test.apk",
};

http.createServer((req, res) => {
  const url = (req.url || "/").split("?")[0];
  console.log(new Date().toISOString(), req.socket.remoteAddress, url);
  if (files[url]) {
    const p = path.join(BUILD, files[url]);
    if (!fs.existsSync(p)) { res.writeHead(404); res.end("not built yet"); return; }
    const stat = fs.statSync(p);
    res.writeHead(200, {
      "Content-Type": "application/vnd.android.package-archive",
      "Content-Disposition": 'attachment; filename="' + files[url] + '"',
      "Content-Length": stat.size,
    });
    fs.createReadStream(p).pipe(res);
    return;
  }
  res.writeHead(200, { "Content-Type": "text/html; charset=utf-8" });
  res.end('<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1">' +
    '<body style="font-family:sans-serif;background:#0f1115;color:#e9ecf2;padding:24px">' +
    '<h2>PhoneKB 下载</h2>' +
    '<p><a style="color:#4c8dff;font-size:18px" href="/PhoneKB.apk">下载 PhoneKB（手机用）</a></p>' +
    '<p><a style="color:#4c8dff;font-size:18px" href="/PhoneKB-Pad-iPad-test.apk">下载 PhoneKB Pad iPad 测试包</a></p>' +
    '<p><a style="color:#4c8dff;font-size:18px" href="/SimplePKB.apk">下载 SimplePKB（极简版 · 装手机）</a></p>' +
    '<p><a style="color:#4c8dff;font-size:18px" href="/SimplePKB-Bridge.apk">下载 SimplePKB 桥接（装平板）</a></p>' +
    '<p style="color:#98a1b3">安装时系统可能提示「未知来源」，允许即可。</p>' +
    '</body>');
}).listen(PORT, "0.0.0.0", () => console.log("PhoneKB apk server on http://0.0.0.0:" + PORT));
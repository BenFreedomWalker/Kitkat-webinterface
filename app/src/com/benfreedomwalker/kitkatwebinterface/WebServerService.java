package com.benfreedomwalker.kitkatwebinterface;

import android.app.Service;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.IBinder;
import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicReference;

public class WebServerService extends Service {
    public static final int PORT = 27183;
    private volatile boolean running;
    private ServerSocket server;
    private Thread worker;
    private final AtomicReference<byte[]> frame = new AtomicReference<byte[]>();

    public void onCreate() {
        super.onCreate();
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(this)
            .setContentTitle("Kitkat Web Interface")
            .setContentText("Screen server active on port " + PORT)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(pi).build();
        startForeground(27183, n);
        startServer();
    }

    private void startServer() {
        if (running) return;
        running = true;
        worker = new Thread(new Runnable() {
            public void run() {
                try {
                    server = new ServerSocket(PORT, 8, InetAddress.getByName("0.0.0.0"));
                    while (running) {
                        final Socket client = server.accept();
                        new Thread(new Runnable() {
                            public void run() { handle(client); }
                        }).start();
                    }
                } catch (IOException e) {
                    running = false;
                }
            }
        }, "web-interface");
        worker.start();
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(5000);
            InputStream in = s.getInputStream();
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int state = 0, c;
            while ((c = in.read()) != -1) {
                head.write(c);
                if ((state == 0 && c == 13) || (state == 2 && c == 13)) state++;
                else if ((state == 1 && c == 10) || (state == 3 && c == 10)) state++;
                else state = (c == 13 ? 1 : 0);
                if (state == 4) break;
                if (head.size() > 8192) throw new IOException("headers too large");
            }
            String headers = new String(head.toByteArray(), "ISO-8859-1");
            String[] lines = headers.split("\\r\\n");
            if (lines.length == 0) return;
            String[] request = lines[0].split(" ");
            String method = request[0], path = request.length > 1 ? request[1] : "/";
            int query = path.indexOf('?');
            if (query >= 0) path = path.substring(0, query);
            int length = 0;
            for (int i=1;i<lines.length;i++) {
                String line = lines[i].toLowerCase();
                if (line.startsWith("content-length:")) length = Integer.parseInt(line.substring(15).trim());
            }
            if ("POST".equals(method) && "/frame".equals(path)) {
                if (length < 1 || length > 4000000) { respond(s, 413, "text/plain", "bad frame".getBytes("UTF-8")); return; }
                byte[] data = new byte[length];
                int off = 0;
                while (off < length) {
                    int n = in.read(data, off, length-off);
                    if (n < 0) throw new EOFException();
                    off += n;
                }
                frame.set(data);
                respond(s, 200, "text/plain", "OK".getBytes("UTF-8"));
            } else if ("GET".equals(method) && "/frame.jpg".equals(path)) {
                byte[] data = frame.get();
                if (data == null) respond(s, 404, "text/plain", "Waiting for ADB capture bridge".getBytes("UTF-8"));
                else respond(s, 200, "image/png", data);
            } else if ("GET".equals(method)) {
                respond(s, 200, "text/html; charset=utf-8", page().getBytes("UTF-8"));
            } else {
                respond(s, 405, "text/plain", "Method not allowed".getBytes("UTF-8"));
            }
        } catch (Exception ignored) {
        } finally { try { s.close(); } catch (Exception ignored) {} }
    }

    private String page() {
        return "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'><title>Kitkat Screen</title><style>body{margin:0;background:#111;color:#eee;font:16px sans-serif;text-align:center}header{padding:12px;background:#222}img{display:block;width:100%;height:auto;max-height:calc(100vh - 55px);object-fit:contain}</style></head><body><header>Kitkat Web Interface · Live screen</header><img id='screen' src='/frame.jpg'><script>setInterval(function(){document.getElementById('screen').src='/frame.jpg?t='+Date.now()},500)</script></body></html>";
    }

    private void respond(Socket s, int code, String type, byte[] body) throws IOException {
        String status = code == 200 ? "OK" : code == 404 ? "Not Found" : code == 413 ? "Payload Too Large" : "Method Not Allowed";
        OutputStream out = s.getOutputStream();
        String h = "HTTP/1.1 "+code+" "+status+"\r\nContent-Type: "+type+"\r\nContent-Length: "+body.length+"\r\nConnection: close\r\nCache-Control: no-store\r\nAccess-Control-Allow-Origin: *\r\n\r\n";
        out.write(h.getBytes("UTF-8")); out.write(body); out.flush();
    }

    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!running) startServer();
        return START_STICKY;
    }
    public IBinder onBind(Intent intent) { return null; }
    public void onDestroy() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) {}
        stopForeground(true);
        super.onDestroy();
    }
}
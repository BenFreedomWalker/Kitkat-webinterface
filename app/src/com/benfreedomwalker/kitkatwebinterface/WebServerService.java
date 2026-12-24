package com.benfreedomwalker.kitkatwebinterface;

import android.app.Service;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.IBinder;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.util.*;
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
            .setContentTitle("MSM8916 Desktop")
            .setContentText("Desktop server active on port " + PORT)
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
            String rawPath = path;
            int query = path.indexOf('?');
            if (query >= 0) path = path.substring(0, query);
            int length = 0;
            for (int i=1;i<lines.length;i++) {
                String line = lines[i].toLowerCase(Locale.US);
                if (line.startsWith("content-length:")) length = Integer.parseInt(line.substring(15).trim());
            }
            if (length < 0 || length > 4000000) { respond(s, 413, "text/plain", "request too large".getBytes("UTF-8")); return; }
            byte[] body = new byte[length];
            int off = 0;
            while (off < length) {
                int n = in.read(body, off, length-off);
                if (n < 0) throw new EOFException();
                off += n;
            }
            if ("POST".equals(method) && "/frame".equals(path)) {
                if (length < 1) { respond(s, 400, "text/plain", "empty frame".getBytes("UTF-8")); return; }
                frame.set(body);
                respond(s, 200, "text/plain", "OK".getBytes("UTF-8"));
            } else if ("GET".equals(method) && "/api/apps".equals(path)) {
                respond(s, 200, "application/json; charset=utf-8", appsJson().getBytes("UTF-8"));
            } else if ("POST".equals(method) && "/api/launch".equals(path)) {
                String pkg = queryValue(rawPath, "package");
                if (pkg == null || !pkg.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")) {
                    respond(s, 400, "text/plain", "invalid package".getBytes("UTF-8")); return;
                }
                Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch == null) { respond(s, 404, "text/plain", "no launchable activity".getBytes("UTF-8")); return; }
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
                respond(s, 200, "text/plain", "launch accepted".getBytes("UTF-8"));
            } else if ("POST".equals(method) && "/api/terminal".equals(path)) {
                String command = new String(body, "UTF-8").trim();
                respond(s, 200, "text/plain; charset=utf-8", terminal(command).getBytes("UTF-8"));
            } else if ("GET".equals(method) && "/frame.jpg".equals(path)) {
                byte[] data = frame.get();
                if (data == null) respond(s, 404, "text/plain", "No capture frame available".getBytes("UTF-8"));
                else respond(s, 200, "image/png", data);
            } else if ("GET".equals(method)) {
                respond(s, 200, "text/html; charset=utf-8", DesktopPage.html().getBytes("UTF-8"));
            } else {
                respond(s, 405, "text/plain", "Method not allowed".getBytes("UTF-8"));
            }
        } catch (Exception e) {
            try { respond(s, 500, "text/plain", ("server error: " + e.getMessage()).getBytes("UTF-8")); } catch (Exception ignored) {}
        } finally { try { s.close(); } catch (Exception ignored) {} }
    }

    private String appsJson() throws Exception {
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> list = pm.getInstalledApplications(PackageManager.GET_META_DATA);
        Collections.sort(list, new Comparator<ApplicationInfo>() {
            public int compare(ApplicationInfo a, ApplicationInfo b) {
                return pm.getApplicationLabel(a).toString().compareToIgnoreCase(pm.getApplicationLabel(b).toString());
            }
        });
        StringBuilder out = new StringBuilder("[");
        boolean first = true;
        for (ApplicationInfo app : list) {
            if (pm.getLaunchIntentForPackage(app.packageName) == null) continue;
            if (!first) out.append(',');
            first = false;
            String label = pm.getApplicationLabel(app).toString();
            out.append("{\"label\":\"").append(jsonEscape(label))
                .append("\",\"package\":\"").append(jsonEscape(app.packageName))
                .append("\",\"icon\":\"");
            try { out.append(iconData(pm.getApplicationIcon(app))); } catch (Exception e) {}
            out.append("\"}");
        }
        return out.append(']').toString();
    }

    private String iconData(Drawable drawable) throws Exception {
        int w = Math.max(1, Math.min(96, drawable.getIntrinsicWidth()));
        int h = Math.max(1, Math.min(96, drawable.getIntrinsicHeight()));
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, w, h);
        drawable.draw(canvas);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 90, bytes);
        bitmap.recycle();
        return "data:image/png;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
    }

    private String jsonEscape(String value) {
        return value.replace("\\\\", "\\\\\\\\").replace("\"", "\\\\\"")
            .replace("\\n", "\\\\n").replace("\\r", "\\\\r");
    }

    private String queryValue(String url, String key) throws Exception {
        int q = url.indexOf('?');
        if (q < 0) return null;
        String[] parts = url.substring(q + 1).split("&");
        for (String part : parts) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2 && key.equals(URLDecoder.decode(kv[0], "UTF-8")))
                return URLDecoder.decode(kv[1], "UTF-8");
        }
        return null;
    }

    private String terminal(String command) {
        if (command.length() == 0) return "";
        if ("help".equals(command)) return "Allowed: help, pwd, id, uptime, date, df, ps, getprop, netcfg, ls [path]\n";
        String[] parts = command.split("\\s+");
        String name = parts[0];
        String executable;
        if ("pwd".equals(name)) executable = "/system/bin/pwd";
        else if ("id".equals(name)) executable = "/system/bin/id";
        else if ("uptime".equals(name)) executable = "/system/bin/uptime";
        else if ("date".equals(name)) executable = "/system/bin/date";
        else if ("df".equals(name)) executable = "/system/bin/df";
        else if ("ps".equals(name)) executable = "/system/bin/ps";
        else if ("getprop".equals(name)) executable = "/system/bin/getprop";
        else if ("netcfg".equals(name)) executable = "/system/bin/netcfg";
        else if ("ls".equals(name)) executable = "/system/bin/ls";
        else return "Command not allowed. Type help.\n";
        List<String> args = new ArrayList<String>();
        args.add(executable);
        for (int i=1;i<parts.length;i++) {
            if (!parts[i].matches("[A-Za-z0-9_./:=+-]+")) return "Invalid argument.\n";
            args.add(parts[i]);
        }
        try {
            Process p = Runtime.getRuntime().exec(args.toArray(new String[args.size()]));
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            InputStream stream = p.getInputStream();
            byte[] buffer = new byte[2048];
            int n, total = 0;
            while ((n = stream.read(buffer)) != -1 && total < 32768) {
                int take = Math.min(n, 32768-total);
                output.write(buffer, 0, take);
                total += take;
            }
            p.waitFor();
            return new String(output.toByteArray(), "UTF-8") + (total >= 32768 ? "\n[output truncated]\n" : "");
        } catch (Exception e) { return "Command failed: " + e.getMessage() + "\n"; }
    }

    private void respond(Socket s, int code, String type, byte[] body) throws IOException {
        String status = code == 200 ? "OK" : code == 400 ? "Bad Request" : code == 404 ? "Not Found" : code == 413 ? "Payload Too Large" : code == 500 ? "Internal Server Error" : "Method Not Allowed";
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
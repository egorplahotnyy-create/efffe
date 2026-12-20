package com.pasha.hnmenu;

import java.io.*;
import java.net.*;
import java.util.concurrent.CopyOnWriteArrayList;

/** Локальный TCP-сервер 127.0.0.1:38400. Frida-скрипт внутри игры подключается сюда.
 *  Меню -> игра: "esp=1;god=0;noclip=1;speed=6\n"
 *  игра -> меню: "N x y visible\n" (экранные координаты соседа) */
public class Bridge {
    public interface Listener { void onNeighbor(float x, float y, boolean visible); void onConnection(boolean c); }
    public volatile boolean esp, god, noclip; public volatile float speed = 6f;
    private final Listener l; private volatile PrintWriter out; private ServerSocket ss;
    public Bridge(Listener l) { this.l = l; }

    public void start() {
        new Thread(() -> {
            try {
                ss = new ServerSocket(38400, 1, InetAddress.getByName("127.0.0.1"));
                while (!ss.isClosed()) {
                    Socket s = ss.accept();
                    out = new PrintWriter(new OutputStreamWriter(s.getOutputStream()), true);
                    l.onConnection(true); push();
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream()))) {
                        String line;
                        while ((line = r.readLine()) != null) {
                            String[] p = line.split(" ");
                            if (p.length == 4 && p[0].equals("N"))
                                l.onNeighbor(Float.parseFloat(p[1]), Float.parseFloat(p[2]), p[3].equals("1"));
                        }
                    } catch (Exception ignored) {}
                    out = null; l.onConnection(false);
                }
            } catch (Exception ignored) {}
        }, "bridge").start();
    }
    public void push() {
        PrintWriter o = out; if (o == null) return;
        final String m = "esp=" + (esp?1:0) + ";god=" + (god?1:0) + ";noclip=" + (noclip?1:0) + ";speed=" + speed;
        new Thread(() -> o.println(m)).start();
    }
    public void stop() { try { if (ss != null) ss.close(); } catch (Exception ignored) {} }
}

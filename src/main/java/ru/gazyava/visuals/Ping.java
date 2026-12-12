package ru.gazyava.visuals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Свой пинг сервера по протоколу списка серверов: онлайн, пинг, версия и описание. */
final class Ping implements Runnable {
    volatile boolean done, ok;
    volatile int ms = -1, online, max;
    volatile String motd = "", version = "";
    private final String ip;

    private Ping(String ip) { this.ip = ip; }

    static Ping start(String ip) {
        Ping p = new Ping(ip);
        Thread t = new Thread(p, "gazyava-ping");
        t.setDaemon(true);
        t.start();
        return p;
    }

    @Override
    public void run() {
        try {
            String host = ip.trim();
            int port = 25565;
            int colon = host.lastIndexOf(':');
            boolean explicit = false;
            if (colon > 0 && host.indexOf(':') == colon) {
                try {
                    port = Integer.parseInt(host.substring(colon + 1));
                    explicit = true;
                    host = host.substring(0, colon);
                } catch (NumberFormatException ignored) {
                    // не порт
                }
            }
            String target = host;
            if (!explicit) {
                try {
                    var env = new java.util.Hashtable<String, String>();
                    env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
                    var attr = new javax.naming.directory.InitialDirContext(env)
                        .getAttributes("_minecraft._tcp." + host, new String[] {"SRV"}).get("srv");
                    if (attr != null) {
                        String[] parts = attr.get().toString().split(" ");
                        port = Integer.parseInt(parts[2]);
                        target = parts[3].endsWith(".") ? parts[3].substring(0, parts[3].length() - 1) : parts[3];
                    }
                } catch (Throwable ignored) {
                    // нет SRV-записи или нет JNDI
                }
            }
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(target, port), 3500);
                s.setSoTimeout(4000);
                var out = new DataOutputStream(s.getOutputStream());
                InputStream in = s.getInputStream();
                ByteArrayOutputStream hs = new ByteArrayOutputStream();
                varInt(hs, 0);
                varInt(hs, -1);
                byte[] hb = host.getBytes(StandardCharsets.UTF_8);
                varInt(hs, hb.length);
                hs.write(hb);
                hs.writeBytes(new byte[] {(byte) (port >> 8), (byte) port});
                varInt(hs, 1);
                packet(out, hs.toByteArray());
                packet(out, new byte[] {0});
                out.flush();
                readVarInt(in);
                readVarInt(in);
                int len = readVarInt(in);
                byte[] data = new byte[len];
                new DataInputStream(in).readFully(data);
                parse(new String(data, StandardCharsets.UTF_8));
                ok = true;
                try {
                    ByteArrayOutputStream pg = new ByteArrayOutputStream();
                    varInt(pg, 1);
                    pg.writeBytes(new byte[8]);
                    long t0 = System.nanoTime();
                    packet(out, pg.toByteArray());
                    out.flush();
                    readVarInt(in);
                    readVarInt(in);
                    new DataInputStream(in).readFully(new byte[8]);
                    ms = (int) ((System.nanoTime() - t0) / 1_000_000L);
                } catch (IOException e) {
                    ms = 999;
                }
            }
        } catch (Throwable e) {
            ok = false;
        } finally {
            done = true;
        }
    }

    private void parse(String json) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        if (o.has("players")) {
            JsonObject p = o.getAsJsonObject("players");
            online = p.has("online") ? p.get("online").getAsInt() : 0;
            max = p.has("max") ? p.get("max").getAsInt() : 0;
        }
        if (o.has("version")) version = o.getAsJsonObject("version").get("name").getAsString().replaceAll("§.", "");
        if (o.has("description")) {
            StringBuilder sb = new StringBuilder();
            flatten(o.get("description"), sb);
            motd = sb.toString().replaceAll("§.", "").replace('\n', ' ').replaceAll("\\s+", " ").trim();
        }
    }

    private static void flatten(JsonElement e, StringBuilder sb) {
        if (e == null || e.isJsonNull()) return;
        if (e.isJsonPrimitive()) {
            sb.append(e.getAsString());
        } else if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) flatten(x, sb);
        } else {
            JsonObject o = e.getAsJsonObject();
            if (o.has("text")) sb.append(o.get("text").getAsString());
            if (o.has("extra")) flatten(o.get("extra"), sb);
        }
    }

    private static void packet(DataOutputStream out, byte[] body) throws IOException {
        ByteArrayOutputStream len = new ByteArrayOutputStream();
        varInt(len, body.length);
        out.write(len.toByteArray());
        out.write(body);
    }

    private static void varInt(ByteArrayOutputStream o, int v) {
        while ((v & ~0x7F) != 0) {
            o.write((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        o.write(v);
    }

    private static int readVarInt(InputStream in) throws IOException {
        int v = 0, shift = 0, b;
        do {
            b = in.read();
            if (b < 0) throw new IOException("eof");
            v |= (b & 0x7F) << shift;
            shift += 7;
        } while ((b & 0x80) != 0 && shift < 35);
        return v;
    }
}

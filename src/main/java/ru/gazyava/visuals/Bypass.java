package ru.gazyava.visuals;

import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Обход блокировки без VPN: локальный CONNECT-прокси внутри игры. Адреса берёт через DNS-over-HTTPS,
 * а первый пакет TLS (с именем сайта) режет на части, чтобы фильтр провайдера его не узнал.
 * Само соединение остаётся зашифрованным от игры до YouTube.
 */
final class Bypass {
    /** Способ нарезки; меняется после неудачного соединения. */
    static volatile int strategy;
    private static final HttpClient DNS = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
        .proxy(HttpClient.Builder.NO_PROXY).build();
    private static final String[] RESOLVERS = {"https://8.8.8.8/resolve", "https://1.1.1.1/dns-query", "https://9.9.9.9:5053/dns-query"};
    private static final Map<String, List<InetAddress>> IPS = new ConcurrentHashMap<>();
    private static ProxySelector selector;

    static void next() { strategy = (strategy + 1) % 4; }

    static synchronized ProxySelector proxy() {
        if (selector != null) return selector;
        try {
            var server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
            thread(() -> {
                while (true) {
                    try {
                        Socket client = server.accept();
                        thread(() -> serve(client));
                    } catch (IOException e) {
                        return;
                    }
                }
            });
            selector = ProxySelector.of(new InetSocketAddress(InetAddress.getLoopbackAddress(), server.getLocalPort()));
        } catch (IOException e) {
            selector = HttpClient.Builder.NO_PROXY;
        }
        return selector;
    }

    private static void thread(Runnable r) {
        Thread t = new Thread(r, "misery-bypass");
        t.setDaemon(true);
        t.start();
    }

    private static void serve(Socket client) {
        try (client) {
            InputStream in = client.getInputStream();
            var head = new StringBuilder();
            while (head.indexOf("\r\n\r\n") < 0 && head.length() < 8192) {
                int b = in.read();
                if (b < 0) return;
                head.append((char) b);
            }
            String[] target = head.toString().split(" ")[1].split(":");
            try (Socket server = connect(target[0], Integer.parseInt(target[1]))) {
                client.getOutputStream().write("HTTP/1.1 200 Connection established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                byte[] record = in.readNBytes(5);
                byte[] hello = in.readNBytes((record[3] & 255) << 8 | record[4] & 255);
                split(server.getOutputStream(), record, hello, target[0]);
                thread(() -> {
                    try (client; server) {
                        server.setSoTimeout(8000); // молчит на первый пакет — значит, режут
                        InputStream from = server.getInputStream();
                        byte[] first = new byte[16384];
                        int n;
                        try {
                            n = from.read(first);
                        } catch (IOException e) {
                            next();
                            return;
                        }
                        if (n < 0) {
                            next();
                            return;
                        }
                        server.setSoTimeout(0);
                        client.getOutputStream().write(first, 0, n);
                        from.transferTo(client.getOutputStream());
                    } catch (IOException ignored) {
                        // соединение закрылось
                    }
                });
                in.transferTo(server.getOutputStream());
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[MiseryClient] bypass: " + e);
        }
    }

    /** 0 — две TLS-записи с разрывом внутри имени, 1 — много мелких, 2 — разрыв только TCP, 3 — как есть. */
    private static void split(OutputStream out, byte[] record, byte[] hello, String host) throws IOException {
        int mode = strategy, name = new String(hello, StandardCharsets.ISO_8859_1).indexOf(host);
        int middle = name < 0 ? Math.min(40, hello.length / 2) : name + host.length() / 2;
        var cuts = new ArrayList<Integer>();
        if (mode == 0) cuts.addAll(List.of(1, middle));
        else if (mode == 1) for (int i = 16; i < Math.min(hello.length, middle + host.length()); i += 16) cuts.add(i);
        cuts.add(hello.length);
        if (mode == 2) { // одна запись, но двумя пакетами
            var all = new ByteArrayOutputStream();
            all.writeBytes(record);
            all.writeBytes(hello);
            byte[] bytes = all.toByteArray();
            out.write(bytes, 0, 5 + middle);
            out.flush();
            pause();
            out.write(bytes, 5 + middle, bytes.length - 5 - middle);
            return;
        }
        int from = 0;
        for (int to : cuts) {
            var piece = new ByteArrayOutputStream();
            piece.writeBytes(new byte[] {record[0], record[1], record[2], (byte) ((to - from) >> 8), (byte) (to - from)});
            piece.write(hello, from, to - from);
            out.write(piece.toByteArray());
            out.flush();
            pause();
            from = to;
        }
    }

    private static void pause() {
        try { Thread.sleep(5); } catch (InterruptedException ignored) {}
    }

    private static Socket connect(String host, int port) throws IOException {
        IOException last = new IOException("нет адреса для " + host);
        for (InetAddress ip : resolve(host)) {
            Socket s = new Socket();
            try {
                s.setTcpNoDelay(true);
                s.connect(new InetSocketAddress(ip, port), 5000);
                return s;
            } catch (IOException e) {
                s.close();
                last = e;
            }
        }
        IPS.remove(host);
        throw last;
    }

    /** Провайдерский DNS может не знать youtube, поэтому сначала спрашиваем по HTTPS. */
    private static List<InetAddress> resolve(String host) throws IOException {
        var cached = IPS.get(host);
        if (cached != null) return cached;
        var found = new ArrayList<InetAddress>();
        if (host.endsWith(".com"))
            for (String resolver : RESOLVERS) {
                try {
                    var request = HttpRequest.newBuilder(URI.create(resolver + "?type=A&name=" + host))
                        .timeout(Duration.ofSeconds(4)).header("Accept", "application/dns-json").build();
                    var answer = JsonParser.parseString(DNS.send(request, HttpResponse.BodyHandlers.ofString()).body())
                        .getAsJsonObject().getAsJsonArray("Answer");
                    for (var e : answer)
                        if (e.getAsJsonObject().get("type").getAsInt() == 1)
                            found.add(InetAddress.getByName(e.getAsJsonObject().get("data").getAsString()));
                } catch (Exception ignored) {
                    // следующий сервер
                }
                if (!found.isEmpty()) break;
            }
        if (found.isEmpty()) found.addAll(List.of(InetAddress.getAllByName(host)));
        IPS.put(host, found);
        return found;
    }
}

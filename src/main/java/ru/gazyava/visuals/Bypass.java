package ru.gazyava.visuals;

import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Обход блокировки без VPN: локальный CONNECT-прокси внутри игры. Адреса берёт через DNS-over-HTTPS,
 * а первый пакет TLS (с именем сайта) режет на части, чтобы фильтр провайдера его не узнал.
 * Само соединение остаётся зашифрованным от игры до YouTube.
 */
final class Bypass {
    private static final HttpClient DNS = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
        .proxy(HttpClient.Builder.NO_PROXY).build();
    static String[] RESOLVERS = {"https://dns.google/resolve", "https://8.8.8.8/resolve", "https://1.1.1.1/dns-query", "https://9.9.9.9:5053/dns-query"};
    private static final Map<String, CompletableFuture<List<InetAddress>>> IPS = new ConcurrentHashMap<>();
    private static final ExecutorService POOL = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "misery-dns");
        t.setDaemon(true);
        return t;
    });
    private static InetSocketAddress local;

    /** Адрес локального прокси; поднимается при первом обращении. */
    static synchronized InetSocketAddress address() throws IOException {
        if (local != null) return local;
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
        return local = new InetSocketAddress(InetAddress.getLoopbackAddress(), server.getLocalPort());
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
            String[] words = head.toString().split("\\s+"), target = words[1].split(":");
            Socket upstream;
            try {
                upstream = connect(words[3], Integer.parseInt(target[1]));
            } catch (IOException e) { // причину отказа передаём игре
                client.getOutputStream().write(("HTTP/1.1 502 " + e.getClass().getSimpleName() + "\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
                return;
            }
            try (Socket server = upstream) {
                client.getOutputStream().write("HTTP/1.1 200 Connection established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                byte[] record = in.readNBytes(5);
                byte[] hello = in.readNBytes((record[3] & 255) << 8 | record[4] & 255);
                split(server.getOutputStream(), record, hello, target[0], Integer.parseInt(words[2]));
                thread(() -> {
                    try (client; server) {
                        server.getInputStream().transferTo(client.getOutputStream());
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
    private static void split(OutputStream out, byte[] record, byte[] hello, String host, int mode) throws IOException {
        String text = new String(hello, StandardCharsets.ISO_8859_1);
        if (!text.contains(host)) host = "www.google.com";
        int name = text.indexOf(host);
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

    private static Socket connect(String ip, int port) throws IOException {
        Socket s = new Socket();
        try {
            s.setTcpNoDelay(true);
            s.connect(new InetSocketAddress(ip, port), 4000);
            return s;
        } catch (IOException e) {
            s.close();
            throw e;
        }
    }

    /** Что ответили DNS по каждому имени — показываем в проверке связи. */
    static final Map<String, String> answers = new ConcurrentHashMap<>();

    /** Спросить DNS заново (например, после смены сети). */
    static void forget() {
        IPS.clear();
        answers.clear();
    }

    static List<InetAddress> resolve(String host) throws IOException {
        var future = IPS.computeIfAbsent(host, h -> CompletableFuture.supplyAsync(() -> lookup(h), POOL));
        try {
            var found = future.get(10, TimeUnit.SECONDS);
            if (!found.isEmpty()) return found;
        } catch (Exception ignored) {
            // ниже сообщим, что адреса нет
        }
        IPS.remove(host, future);
        throw new java.net.UnknownHostException("DNS не дал адрес " + host);
    }

    /**
     * Защищённые DNS спрашиваем все сразу и ждём не дольше трёх секунд: у многих провайдеров они
     * просто молчат, и по очереди это съедало всё время на соединение.
     */
    private static List<InetAddress> lookup(String host) {
        var secure = new CompletableFuture<List<InetAddress>>();
        if (host.endsWith(".com"))
            for (String resolver : RESOLVERS) {
                var request = HttpRequest.newBuilder(URI.create(resolver + "?type=A&name=" + host))
                    .timeout(Duration.ofSeconds(3)).header("Accept", "application/dns-json").build();
                DNS.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
                    var list = new ArrayList<InetAddress>();
                    try {
                        for (var e : JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("Answer"))
                            if (e.getAsJsonObject().get("type").getAsInt() == 1)
                                list.add(InetAddress.getByName(e.getAsJsonObject().get("data").getAsString()));
                    } catch (Exception ignored) {
                        // не тот ответ
                    }
                    if (!list.isEmpty()) secure.complete(list);
                });
            }
        else secure.complete(List.of());
        var system = system(host);
        // у youtube и googleapis общий фронт с google: его адреса — запасные
        var front = host.endsWith("youtube.com") || host.endsWith("googleapis.com") ? system("www.google.com")
            : CompletableFuture.completedFuture(List.<InetAddress>of());
        var found = new LinkedHashSet<InetAddress>();
        var first = await(secure, 3);
        var plain = await(system, first.isEmpty() ? 4 : 1);
        found.addAll(first.subList(0, Math.min(2, first.size())));
        found.addAll(await(front, first.isEmpty() ? 2 : 1).stream().limit(1).toList());
        found.addAll(plain.subList(0, Math.min(2, plain.size())));
        answers.put(host, "защищ. " + text(first) + " | обычн. " + text(plain));
        return List.copyOf(found);
    }

    private static String text(List<InetAddress> ips) {
        return ips.isEmpty() ? "—" : String.join(" ", ips.stream().limit(2).map(InetAddress::getHostAddress).toList());
    }

    private static CompletableFuture<List<InetAddress>> system(String host) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return Arrays.stream(InetAddress.getAllByName(host)).filter(a -> a instanceof Inet4Address).toList();
            } catch (IOException e) {
                return List.of();
            }
        }, POOL);
    }

    private static List<InetAddress> await(CompletableFuture<List<InetAddress>> future, int seconds) {
        try {
            return future.get(seconds, TimeUnit.SECONDS);
        } catch (Exception e) {
            return List.of();
        }
    }
}

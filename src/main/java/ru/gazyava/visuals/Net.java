package ru.gazyava.visuals;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * HTTPS для YouTube без VPN. Перебирает способы: настоящее имя сайта, чужое разрешённое имя (www.google.com),
 * без имени вовсе, плюс разные нарезки первого пакета. Что сработало — запоминает.
 * Сертификат всегда проверяется: цепочка системой, имя — вручную.
 */
final class Net {
    record Reply(int status, Map<String, String> headers, byte[] body) {}
    /** sni: null — настоящее имя, "" — без имени, иначе подставное. */
    record Mode(String sni, int split, String label) {}

    /** Первыми — те, что проходят у провайдера: перебор начинается с них. «Напрямую» остаётся последним. */
    static final Mode[] MODES = {
        new Mode("www.google.com", 3, "имя google"), new Mode("www.google.com", 0, "google+нарезка"), new Mode(null, 0, "нарезка"),
        new Mode("", 3, "без имени"), new Mode("", 0, "без имени+нарезка"), new Mode(null, 1, "мелкая нарезка"),
        new Mode(null, 2, "два пакета"), new Mode(null, 3, "напрямую")};

    static SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
    static volatile String lastError = "";
    private static final Map<String, Integer> good = new ConcurrentHashMap<>();
    private static final Map<String, InetAddress> goodIp = new ConcurrentHashMap<>();
    private static final Map<String, ConcurrentLinkedDeque<Conn>> pool = new ConcurrentHashMap<>();

    private record Conn(SSLSocket socket, InputStream in) {
        void close() {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    static Reply fetch(String url, String method, Map<String, String> headers, byte[] body) throws IOException {
        for (int hop = 0; ; hop++) {
            URI uri = URI.create(url);
            Reply r = send(uri, method, headers, body);
            String to = r.headers.get("location");
            if (r.status / 100 != 3 || to == null || hop >= 3) return r;
            url = uri.resolve(to).toString();
        }
    }

    private static Reply send(URI uri, String method, Map<String, String> headers, byte[] body) throws IOException {
        String host = uri.getHost(), group = host.endsWith(".googlevideo.com") ? "video" : "api";
        String key = host + ":" + (uri.getPort() < 0 ? 443 : uri.getPort());
        var idle = pool.computeIfAbsent(key, k -> new ConcurrentLinkedDeque<>());
        for (Conn c; (c = idle.poll()) != null; ) {
            try {
                return exchange(c, idle, uri, method, headers, body);
            } catch (IOException e) {
                c.close(); // простаивало и закрылось
            }
        }
        IOException last = new IOException("нет связи");
        int start = good.getOrDefault(group, 0);
        long deadline = System.nanoTime() + 40_000_000_000L;
        for (int i = 0; i < MODES.length; i++) {
            int n = (start + i) % MODES.length;
            try {
                Reply r = once(uri, n, method, headers, body, idle);
                good.put(group, n);
                return r;
            } catch (IOException e) {
                last = e;
                lastError = MODES[n].label + ": " + e.getMessage();
                // адрес не находится или не отвечает вовсе — перебор нарезок не поможет
                if (e instanceof java.net.UnknownHostException || System.nanoTime() > deadline) break;
            }
        }
        throw last;
    }

    /** Одна попытка заданным способом, без перебора (для проверки связи). */
    static Reply once(URI uri, int n, String method, Map<String, String> headers, byte[] body,
                      ConcurrentLinkedDeque<Conn> idle) throws IOException {
        Mode mode = MODES[n];
        int port = uri.getPort() < 0 ? 443 : uri.getPort();
        Conn c = open(uri.getHost(), port, mode);
        try {
            Reply r = exchange(c, idle, uri, method, headers, body);
            // с подставным именем отказ сервера значит, что так он нас не обслуживает
            if (mode.sni != null && r.status >= 400) throw new IOException("HTTP " + r.status);
            return r;
        } catch (IOException e) {
            c.close();
            throw e;
        }
    }

    static int check(String url, int mode) throws IOException {
        var idle = new ConcurrentLinkedDeque<Conn>();
        try {
            return once(URI.create(url), mode, "GET", Map.of(), null, idle).status;
        } finally {
            idle.forEach(Conn::close);
        }
    }

    /** Пробует адреса по очереди: первым может оказаться заглушка провайдера или закрытый адрес. */
    private static Conn open(String host, int port, Mode mode) throws IOException {
        var ips = new java.util.ArrayList<>(Bypass.resolve(host));
        InetAddress known = goodIp.get(host);
        if (known != null && ips.remove(known)) ips.add(0, known);
        IOException last = new IOException("нет адреса");
        for (InetAddress ip : ips) {
            try {
                Conn c = open(host, port, mode, ip);
                goodIp.put(host, ip);
                return c;
            } catch (IOException e) {
                last = new IOException(e.getMessage() + " @" + ip.getHostAddress(), e);
            }
        }
        throw last;
    }

    private static Conn open(String host, int port, Mode mode, InetAddress ip) throws IOException {
        Socket plain = new Socket(Proxy.NO_PROXY);
        try {
            plain.connect(Bypass.address(), 2000);
            plain.setTcpNoDelay(true);
            plain.setSoTimeout(30000);
            plain.getOutputStream().write(("CONNECT " + host + ":" + port + " " + mode.split + " " + ip.getHostAddress() + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            String answer = line(plain.getInputStream());
            if (!answer.contains("200")) throw new IOException("нет соединения " + answer.substring(answer.indexOf(' ') + 1));
            while (!line(plain.getInputStream()).isEmpty()) {}
            plain.setSoTimeout(5000);
            SSLSocket tls = (SSLSocket) factory.createSocket(plain, host, port, true);
            var params = tls.getSSLParameters();
            if (mode.sni != null) {
                params.setServerNames(mode.sni.isEmpty() ? List.of() : List.of(new SNIHostName(mode.sni)));
                // без имени Google по TLS 1.3 отдаёт заглушку вместо сертификата
                if (mode.sni.isEmpty()) params.setProtocols(new String[] {"TLSv1.2"});
            }
            tls.setSSLParameters(params);
            tls.startHandshake();
            verify(tls, host, mode.sni);
            plain.setSoTimeout(8000);
            return new Conn(tls, new BufferedInputStream(tls.getInputStream(), 1 << 16));
        } catch (IOException e) {
            plain.close();
            throw e;
        }
    }

    private static void verify(SSLSocket tls, String host, String sni) throws IOException {
        String seen = "без имён";
        try {
            var cert = (X509Certificate) tls.getSession().getPeerCertificates()[0];
            var names = cert.getSubjectAlternativeNames();
            if (names != null)
                for (var entry : names) {
                    if ((Integer) entry.get(0) != 2) continue;
                    String name = ((String) entry.get(1)).toLowerCase(Locale.ROOT);
                    if (seen.equals("без имён")) seen = name;
                    if (name.equals(host) || name.startsWith("*.") && host.endsWith(name.substring(1))
                            && host.indexOf('.') == host.length() - name.length() + 1) return;
                    // под чужим именем годится только настоящий сертификат Google
                    // у www.google.com свой сертификат — только с этим именем, его и принимаем
                    if (sni != null && (name.equals(sni) || name.equals("*.google.com") || name.equals("*.googlevideo.com") || name.equals("*.youtube.com"))) return;
                }
        } catch (java.security.cert.CertificateException e) {
            throw new IOException(e);
        }
        throw new IOException("чужой сертификат " + seen);
    }

    private static Reply exchange(Conn c, ConcurrentLinkedDeque<Conn> idle, URI uri, String method,
                                  Map<String, String> headers, byte[] body) throws IOException {
        String path = uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        var head = new StringBuilder(method).append(' ').append(path);
        if (uri.getRawQuery() != null) head.append('?').append(uri.getRawQuery());
        head.append(" HTTP/1.1\r\nHost: ").append(uri.getHost()).append("\r\n");
        headers.forEach((k, v) -> head.append(k).append(": ").append(v).append("\r\n"));
        if (body != null) head.append("Content-Length: ").append(body.length).append("\r\n");
        var out = new ByteArrayOutputStream();
        out.writeBytes(head.append("\r\n").toString().getBytes(StandardCharsets.UTF_8));
        if (body != null) out.writeBytes(body);
        c.socket.getOutputStream().write(out.toByteArray());

        String[] first = line(c.in).split(" ");
        if (first.length < 2) throw new IOException("обрыв соединения");
        int status = Integer.parseInt(first[1]);
        var got = new TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
        for (String l; !(l = line(c.in)).isEmpty(); ) {
            int colon = l.indexOf(':');
            if (colon > 0) got.put(l.substring(0, colon).trim(), l.substring(colon + 1).trim());
        }
        byte[] data;
        boolean reuse = !"close".equalsIgnoreCase(got.get("connection"));
        if ("chunked".equalsIgnoreCase(got.get("transfer-encoding"))) {
            var all = new ByteArrayOutputStream();
            for (int size; (size = Integer.parseInt(line(c.in).split(";")[0].trim(), 16)) > 0; line(c.in))
                all.writeBytes(exactly(c.in, size));
            while (!line(c.in).isEmpty()) {}
            data = all.toByteArray();
        } else if (got.containsKey("content-length")) data = exactly(c.in, Integer.parseInt(got.get("content-length")));
        else if (status == 204 || status == 304) data = new byte[0];
        else {
            data = c.in.readAllBytes();
            reuse = false;
        }
        if (reuse && idle.size() < 6) idle.push(c);
        else c.close();
        return new Reply(status, got, data);
    }

    private static byte[] exactly(InputStream in, int size) throws IOException {
        byte[] data = in.readNBytes(size);
        if (data.length != size) throw new IOException("обрыв соединения");
        return data;
    }

    private static String line(InputStream in) throws IOException {
        var s = new StringBuilder();
        for (int b; (b = in.read()) != '\n'; ) {
            if (b < 0) throw new IOException("обрыв соединения");
            if (b != '\r') s.append((char) b);
            if (s.length() > 16384) throw new IOException("странный ответ");
        }
        return s.toString();
    }
}

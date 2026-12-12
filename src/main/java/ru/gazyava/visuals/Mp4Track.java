package ru.gazyava.visuals;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/** Одна дорожка mp4: обычного или фрагментированного (DASH). */
final class Mp4Track {
    record Sample(long offset, int size, double time, boolean key) {}

    private final YouTube.Remote file;
    private final List<Sample> samples = new ArrayList<>();
    private int index, id, scale = 1, defDuration, defSize;
    private long firstMoof = -1, nextBox;
    /** avcC для видео, AudioSpecificConfig для звука. */
    byte[] config;

    Mp4Track(YouTube.Remote file, boolean video) throws Exception {
        this.file = file;
        for (long at = 0; at < file.length; ) {
            byte[] h = file.read(at, 16);
            ByteBuffer b = ByteBuffer.wrap(h);
            long size = b.getInt() & 0xFFFFFFFFL;
            int type = b.getInt();
            if (size == 1) size = b.getLong();
            if (type == type("moov")) {
                moov(ByteBuffer.wrap(file.read(at + 8, (int) size - 8)), video);
                nextBox = at + size;
                if (samples.isEmpty()) firstMoof = nextBox;
                break;
            }
            if (size < 8) break;
            at += size;
        }
        if (config == null) throw new IllegalStateException("в файле нет нужной дорожки");
    }

    private static int type(String s) { return ByteBuffer.wrap(s.getBytes()).getInt(); }

    /** Все вложенные боксы: тип → содержимое. */
    private static List<java.util.Map.Entry<Integer, ByteBuffer>> boxes(ByteBuffer in) {
        var out = new ArrayList<java.util.Map.Entry<Integer, ByteBuffer>>();
        ByteBuffer b = in.duplicate();
        while (b.remaining() >= 8) {
            int size = b.getInt(), type = b.getInt();
            if (size < 8 || size - 8 > b.remaining()) break;
            out.add(java.util.Map.entry(type, b.slice(b.position(), size - 8)));
            b.position(b.position() + size - 8);
        }
        return out;
    }

    private static ByteBuffer box(ByteBuffer in, String... path) {
        for (String name : path) {
            ByteBuffer found = null;
            for (var e : boxes(in)) if (e.getKey() == type(name)) { found = e.getValue(); break; }
            if (found == null) return null;
            in = found;
        }
        return in;
    }

    private void moov(ByteBuffer moov, boolean video) {
        for (var e : boxes(moov)) {
            if (e.getKey() != type("trak")) continue;
            ByteBuffer trak = e.getValue(), mdia = box(trak, "mdia");
            if (box(mdia, "hdlr").getInt(8) != type(video ? "vide" : "soun")) continue;
            ByteBuffer tkhd = box(trak, "tkhd"), mdhd = box(mdia, "mdhd"), stbl = box(mdia, "minf", "stbl");
            id = tkhd.getInt(tkhd.get(0) == 1 ? 20 : 12);
            scale = mdhd.getInt(mdhd.get(0) == 1 ? 20 : 12);
            ByteBuffer stsd = box(stbl, "stsd");
            ByteBuffer entry = stsd.slice(16, stsd.getInt(8) - 8);
            if (video) config = bytes(box(entry.slice(78, entry.limit() - 78), "avcC"));
            else config = specific(box(entry.slice(28, entry.limit() - 28), "esds"));
            table(stbl);
        }
        ByteBuffer mvex = box(moov, "mvex");
        if (mvex != null)
            for (var e : boxes(mvex))
                if (e.getKey() == type("trex") && e.getValue().getInt(4) == id) {
                    defDuration = e.getValue().getInt(12);
                    defSize = e.getValue().getInt(16);
                }
    }

    private static byte[] bytes(ByteBuffer b) {
        byte[] out = new byte[b.remaining()];
        b.duplicate().get(out);
        return out;
    }

    private static byte[] specific(ByteBuffer esds) {
        ByteBuffer b = esds.duplicate();
        b.position(4);
        while (b.remaining() > 2) {
            int tag = b.get() & 255, len = 0, x;
            do {
                x = b.get() & 255;
                len = len << 7 | x & 127;
            } while (x > 127);
            if (tag == 3) b.position(b.position() + 3);
            else if (tag == 4) b.position(b.position() + 13);
            else if (tag == 5) return bytes(b.slice(b.position(), len));
            else b.position(b.position() + len);
        }
        return null;
    }

    private void table(ByteBuffer stbl) {
        ByteBuffer stsz = box(stbl, "stsz"), stco = box(stbl, "stco"), co64 = box(stbl, "co64"), stsc = box(stbl, "stsc"),
            stts = box(stbl, "stts"), ctts = box(stbl, "ctts"), stss = box(stbl, "stss");
        int count = stsz == null ? 0 : stsz.getInt(8);
        if (count == 0) return; // фрагментированный файл
        var keys = new java.util.HashSet<Integer>();
        if (stss != null) for (int i = 0; i < stss.getInt(4); i++) keys.add(stss.getInt(8 + i * 4) - 1);
        int chunks = stco != null ? stco.getInt(4) : co64.getInt(4), run = 0, tt = 0, ttLeft = 0, delta = 0, ct = 0, ctLeft = 0, shift = 0;
        long dts = 0;
        for (int chunk = 0, s = 0; chunk < chunks && s < count; chunk++) {
            while (run + 1 < stsc.getInt(4) && stsc.getInt(8 + (run + 1) * 12) - 1 <= chunk) run++;
            long offset = stco != null ? stco.getInt(8 + chunk * 4) & 0xFFFFFFFFL : co64.getLong(8 + chunk * 8);
            for (int k = 0; k < stsc.getInt(12 + run * 12) && s < count; k++, s++) {
                if (ttLeft == 0) {
                    ttLeft = stts.getInt(8 + tt * 8);
                    delta = stts.getInt(12 + tt++ * 8);
                }
                if (ctts != null && ctLeft == 0) {
                    ctLeft = ctts.getInt(8 + ct * 8);
                    shift = ctts.getInt(12 + ct++ * 8);
                }
                int size = stsz.getInt(4) != 0 ? stsz.getInt(4) : stsz.getInt(12 + s * 4);
                samples.add(new Sample(offset, size, (dts + shift) / (double) scale, stss == null || keys.contains(s)));
                offset += size;
                dts += delta;
                ttLeft--;
                ctLeft--;
            }
        }
    }

    /** Читает следующий moof; false — фрагменты кончились. */
    private boolean fragment() throws Exception {
        while (nextBox + 16 <= file.length) {
            long at = nextBox;
            ByteBuffer h = ByteBuffer.wrap(file.read(at, 16));
            long size = h.getInt() & 0xFFFFFFFFL;
            int kind = h.getInt();
            if (size < 8) return false;
            nextBox = at + size;
            if (kind != type("moof")) continue;
            samples.clear();
            index = 0;
            for (var e : boxes(ByteBuffer.wrap(file.read(at + 8, (int) size - 8)))) {
                if (e.getKey() != type("traf")) continue;
                ByteBuffer tfhd = box(e.getValue(), "tfhd"), tfdt = box(e.getValue(), "tfdt");
                int flags = tfhd.getInt(0) & 0xFFFFFF, p = 8, duration = defDuration, length = defSize;
                if (tfhd.getInt(4) != id) continue;
                long base = at;
                if ((flags & 1) != 0) { base = tfhd.getLong(p); p += 8; }
                if ((flags & 2) != 0) p += 4;
                if ((flags & 8) != 0) { duration = tfhd.getInt(p); p += 4; }
                if ((flags & 16) != 0) length = tfhd.getInt(p);
                long dts = tfdt == null ? 0 : tfdt.get(0) == 1 ? tfdt.getLong(4) : tfdt.getInt(4) & 0xFFFFFFFFL, offset = base;
                for (var t : boxes(e.getValue())) {
                    if (t.getKey() != type("trun")) continue;
                    ByteBuffer r = t.getValue().duplicate();
                    int f = r.getInt() & 0xFFFFFF, n = r.getInt();
                    if ((f & 1) != 0) offset = base + r.getInt();
                    if ((f & 4) != 0) r.getInt();
                    for (int i = 0; i < n; i++) {
                        int d = (f & 0x100) != 0 ? r.getInt() : duration, z = (f & 0x200) != 0 ? r.getInt() : length;
                        if ((f & 0x400) != 0) r.getInt();
                        int c = (f & 0x800) != 0 ? r.getInt() : 0;
                        samples.add(new Sample(offset, z, (dts + c) / (double) scale, samples.isEmpty()));
                        offset += z;
                        dts += d;
                    }
                }
            }
            if (!samples.isEmpty()) return true;
        }
        return false;
    }

    Sample next() throws Exception {
        if (index >= samples.size() && (firstMoof < 0 || !fragment())) return null;
        return samples.get(index++);
    }

    byte[] data(Sample s) throws Exception { return file.read(s.offset, s.size); }

    /** Встаёт на ближайший ключевой кадр не позже time и возвращает его время. */
    double seek(double time) throws Exception {
        if (firstMoof >= 0) {
            nextBox = firstMoof;
            samples.clear();
            index = 0;
            while (fragment() && samples.get(samples.size() - 1).time < time) {}
            index = 0;
        } else {
            index = 0;
            for (int i = 0; i < samples.size() && samples.get(i).time <= time; i++)
                if (samples.get(i).key) index = i;
        }
        return index < samples.size() ? samples.get(index).time : time;
    }
}

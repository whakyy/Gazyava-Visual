package ru.gazyava.visuals;

import net.sourceforge.jaad.aac.Decoder;
import net.sourceforge.jaad.aac.SampleBuffer;
import org.jcodec.codecs.h264.H264Decoder;
import org.jcodec.common.model.ColorSpace;
import org.jcodec.common.model.Picture;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.PriorityQueue;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Проигрывание одного ролика: кадры и звук в своих потоках, часы идут по звуку. */
final class Video {
    record Frame(int[] argb, int width, int height, double time) {}

    static volatile Video current;
    static volatile float volume = 0.7f;

    final ArrayBlockingQueue<Frame> frames = new ArrayBlockingQueue<>(4);
    volatile boolean stop, paused;
    volatile String status = "Загрузка…", title = "YouTube";
    volatile double clock;
    private volatile double decoded;
    private volatile boolean hold, ready, silent;
    final boolean music;
    /** Песня доиграла до конца — пора включать следующую. */
    volatile boolean ended;
    volatile int length;
    private final String id;
    private final double from;

    private Video(String id, double from, boolean music) {
        this.music = music;
        this.id = id;
        this.from = from;
    }

    static void play(String id, double from) { play(id, from, false); }

    static void play(String id, double from, boolean music) {
        close();
        current = new Video(id, Math.max(0, from), music);
        thread("video", current::video);
    }

    static void close() {
        if (current != null) current.stop = true;
        current = null;
    }

    void seek(double delta) { play(id, clock + delta, music); }

    private static void thread(String name, Runnable r) {
        Thread t = new Thread(r, "misery-" + name);
        t.setDaemon(true);
        if (name.equals("video")) t.setPriority(Thread.NORM_PRIORITY - 1); // кадры игры важнее
        t.start();
    }

    private void video() {
        try {
            long began = System.nanoTime();
            YouTube.Media media = YouTube.open(id, music);
            long got = YouTube.linked, opened = System.nanoTime();
            title = media.title();
            length = media.seconds();
            if (music) { // только звук: ничего не декодируем, кроме него
                clock = from;
                decoded = Double.MAX_VALUE;
                ready = true;
                status = "";
                sound(media, from);
                return;
            }
            Mp4Track track = new Mp4Track(media.video(), true);
            double start = track.seek(from);
            clock = decoded = start;
            thread("sound", () -> sound(media, start));

            // SPS и PPS из avcC в формате с разделителями
            var head = new ByteArrayOutputStream();
            ByteBuffer c = ByteBuffer.wrap(track.config);
            int nalSize = (c.get(4) & 3) + 1;
            c.position(5);
            for (int set = 0; set < 2; set++)
                for (int i = c.get() & (set == 0 ? 31 : 255); i > 0; i--) {
                    byte[] nal = new byte[c.getShort()];
                    c.get(nal);
                    head.writeBytes(new byte[] {0, 0, 0, 1});
                    head.writeBytes(nal);
                }
            H264Decoder decoder = new H264Decoder();
            Picture buffer = Picture.create(1920, 1088, ColorSpace.YUV420J);
            var queue = new PriorityQueue<Frame>((a, b) -> Double.compare(a.time(), b.time()));
            double kept = -1;
            Mp4Track.Sample s;
            while (!stop && (s = track.next()) != null) {
                var out = new ByteArrayOutputStream();
                if (s.key()) out.writeBytes(head.toByteArray());
                ByteBuffer in = ByteBuffer.wrap(track.data(s));
                while (in.remaining() > nalSize) {
                    int len = 0;
                    for (int i = 0; i < nalSize; i++) len = len << 8 | in.get() & 255;
                    byte[] nal = new byte[len];
                    in.get(nal);
                    out.writeBytes(new byte[] {0, 0, 0, 1});
                    out.writeBytes(nal);
                }
                Picture p = decoder.decodeFrame(ByteBuffer.wrap(out.toByteArray()), buffer.getData());
                decoded = s.time();
                if (p == null) continue;
                if (!ready) // сколько заняли: ссылка, открытие файла, разбор и первый кадр
                    title += String.format(" · старт: %d+%d+%d с", (got - began) / 1_000_000_000L,
                        (opened - got) / 1_000_000_000L, (System.nanoTime() - opened) / 1_000_000_000L);
                ready = true;
                status = "";
                // отставший кадр не красим, но хотя бы 8 в секунду показываем
                if (s.time() < clock - 0.1 && s.time() - kept < 0.12) continue;
                kept = s.time();
                queue.add(convert(p, s.time()));
                if (queue.size() > 4) offer(queue.poll());
            }
            while (!stop && !queue.isEmpty()) offer(queue.poll());
        } catch (Throwable e) {
            System.err.println("[MiseryClient] video: " + e);
            if (!stop) status = "Не вышло: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    private void offer(Frame f) throws InterruptedException {
        while (!stop && !frames.offer(f, 100, TimeUnit.MILLISECONDS)) {}
    }

    private static Frame convert(Picture p, double time) {
        int sw = p.getCroppedWidth(), sh = p.getCroppedHeight();
        int w = Math.min(426, sw), h = Math.max(1, sh * w / sw);
        byte[] ys = p.getPlaneData(0), us = p.getPlaneData(1), vs = p.getPlaneData(2);
        int yStride = p.getPlaneWidth(0), cStride = p.getPlaneWidth(1);
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            int sy = y * sh / h, row = sy * yStride, c = (sy >> 1) * cStride;
            for (int x = 0; x < w; x++) {
                int sx = x * sw / w;
                // JCodec хранит значения со сдвигом -128
                int l = 298 * (ys[row + sx] + 128 - 16) + 128, d = us[c + (sx >> 1)], e = vs[c + (sx >> 1)];
                out[y * w + x] = 0xFF000000 | clamp((l + 409 * e) >> 8) << 16
                    | clamp((l - 100 * d - 208 * e) >> 8) << 8 | clamp((l + 516 * d) >> 8);
            }
        }
        return new Frame(out, w, h, time);
    }

    private static int clamp(int v) { return v < 0 ? 0 : v > 255 ? 255 : v; }

    /** Звук ведёт часы; если декодер видео сильно отстал, звук ждёт его. */
    private void sound(YouTube.Media media, double start) {
        int src = 0;
        int[] buffers = new int[8];
        try {
            Mp4Track track = new Mp4Track(media.audio(), false);
            track.seek(start);
            Decoder decoder = new Decoder(track.config);
            SampleBuffer pcm = new SampleBuffer();
            pcm.setBigEndian(false);
            src = AL10.alGenSources();
            var free = new ArrayDeque<Integer>();
            for (int i = 0; i < buffers.length; i++) free.add(buffers[i] = AL10.alGenBuffers());
            var lengths = new ArrayDeque<Double>();
            double played = start;
            boolean end = false;
            var chunk = new ByteArrayOutputStream();
            while (!stop) {
                for (int n = AL10.alGetSourcei(src, AL10.AL_BUFFERS_PROCESSED); n > 0; n--) {
                    free.add(AL10.alSourceUnqueueBuffers(src));
                    played += lengths.poll();
                }
                while (!end && !free.isEmpty() && !stop) {
                    Mp4Track.Sample s = track.next();
                    if (s == null) { end = true; break; }
                    if (s.time() < start - 0.05) continue;
                    decoder.decodeFrame(track.data(s), pcm);
                    chunk.writeBytes(pcm.getData());
                    if (chunk.size() < 16384) continue;
                    ByteBuffer direct = BufferUtils.createByteBuffer(chunk.size());
                    direct.put(chunk.toByteArray()).flip();
                    int b = free.poll(), channels = pcm.getChannels();
                    AL10.alBufferData(b, channels == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16, direct, pcm.getSampleRate());
                    AL10.alSourceQueueBuffers(src, b);
                    lengths.add(chunk.size() / (2.0 * channels * pcm.getSampleRate()));
                    chunk.reset();
                }
                AL10.alSourcef(src, AL10.AL_GAIN, volume);
                if (decoded < clock - 1.5) hold = true;
                else if (decoded > clock) hold = false;
                int state = AL10.alGetSourcei(src, AL10.AL_SOURCE_STATE);
                if (paused || hold || !ready) {
                    if (state == AL10.AL_PLAYING) AL10.alSourcePause(src);
                } else {
                    if (state != AL10.AL_PLAYING && !lengths.isEmpty()) AL10.alSourcePlay(src);
                    clock = played + AL10.alGetSourcef(src, AL11.AL_SEC_OFFSET);
                }
                if (end && lengths.isEmpty()) break;
                Thread.sleep(15);
            }
        } catch (Throwable e) {
            System.err.println("[MiseryClient] sound: " + e);
            silent = true;
            if (music) status = "Не вышло: звук не открылся";
        } finally {
            if (src != 0) {
                AL10.alSourceStop(src);
                AL10.alDeleteSources(src);
                for (int b : buffers) if (b != 0) AL10.alDeleteBuffers(b);
            }
        }
        if (music) {
            if (!stop && !silent) ended = true;
            return;
        }
        // без звука (или после его конца) часы идут сами
        long last = System.nanoTime();
        while (!stop && (silent || clock > start)) {
            long now = System.nanoTime();
            if (!paused && ready && decoded >= clock - 0.2) clock += (now - last) / 1e9;
            last = now;
            try { Thread.sleep(15); } catch (InterruptedException e) { return; }
        }
    }
}

package ru.gazyava.visuals;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import org.lwjgl.openal.AL10;
import org.lwjgl.system.MemoryUtil;

import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Проигрыватель: качает mp3, декодирует и играет через OpenAL игры, чтобы работало и на телефоне. */
public final class MusicPlayer {
    public static final List<YandexMusic.Track> queue = new ArrayList<>();
    public static volatile int index = -1;
    public static volatile boolean paused;
    public static volatile String status = "";
    public static volatile float volume = 0.6f;
    private static volatile int generation;
    private static volatile int source;

    private MusicPlayer() {}

    public static YandexMusic.Track current() {
        return index >= 0 && index < queue.size() ? queue.get(index) : null;
    }

    public static void play(List<YandexMusic.Track> list, int i) {
        queue.clear();
        queue.addAll(list);
        start(i);
    }

    public static void next() { if (!queue.isEmpty()) start((index + 1) % queue.size()); }
    public static void prev() { if (!queue.isEmpty()) start((index - 1 + queue.size()) % queue.size()); }

    public static void togglePause() {
        paused = !paused;
        int s = source;
        if (s != 0) try {
            if (paused) AL10.alSourcePause(s); else AL10.alSourcePlay(s);
        } catch (Throwable ignored) {}
    }

    public static void setVolume(float v) {
        volume = Math.max(0f, Math.min(1f, v));
        int s = source;
        if (s != 0) try { AL10.alSourcef(s, AL10.AL_GAIN, volume); } catch (Throwable ignored) {}
    }

    private static void start(int i) {
        index = i;
        paused = false;
        int gen = ++generation;
        YandexMusic.Track t = queue.get(i);
        status = "Загрузка: " + t.title();
        Thread th = new Thread(() -> run(gen, t), "gazyava-music");
        th.setDaemon(true);
        th.start();
    }

    private static void run(int gen, YandexMusic.Track t) {
        int src = 0;
        int[] bufs = new int[4];
        boolean ok = false;
        try {
            byte[] mp3 = YandexMusic.download(t.id());
            if (gen != generation) return;
            Bitstream bits = new Bitstream(YandexMusic.stream(mp3));
            Decoder dec = new Decoder();
            src = AL10.alGenSources();
            source = src;
            AL10.alSourcef(src, AL10.AL_GAIN, volume);
            for (int i = 0; i < bufs.length; i++) bufs[i] = AL10.alGenBuffers();
            ArrayDeque<Integer> free = new ArrayDeque<>();
            for (int b : bufs) free.add(b);
            ok = true;
            status = "";
            Hud.notify("♪ " + t.artist() + " — " + t.title());
            boolean done = false;
            while (gen == generation) {
                while (!free.isEmpty() && !done) {
                    short[] chunk = new short[0];
                    int len = 0, rate = 44100, ch = 2;
                    for (int f = 0; f < 24; f++) {
                        Header h = bits.readFrame();
                        if (h == null) { done = true; break; }
                        SampleBuffer sb = (SampleBuffer) dec.decodeFrame(h, bits);
                        rate = sb.getSampleFrequency();
                        ch = sb.getChannelCount();
                        if (chunk.length < len + sb.getBufferLength()) chunk = java.util.Arrays.copyOf(chunk, Math.max(chunk.length * 2, len + sb.getBufferLength()));
                        System.arraycopy(sb.getBuffer(), 0, chunk, len, sb.getBufferLength());
                        len += sb.getBufferLength();
                        bits.closeFrame();
                    }
                    if (len == 0) break;
                    ShortBuffer sbuf = MemoryUtil.memAllocShort(len);
                    sbuf.put(chunk, 0, len).flip();
                    int b = free.poll();
                    AL10.alBufferData(b, ch == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16, sbuf, rate);
                    MemoryUtil.memFree(sbuf);
                    AL10.alSourceQueueBuffers(src, b);
                }
                int processed = AL10.alGetSourcei(src, AL10.AL_BUFFERS_PROCESSED);
                while (processed-- > 0) free.add(AL10.alSourceUnqueueBuffers(src));
                int queued = AL10.alGetSourcei(src, AL10.AL_BUFFERS_QUEUED);
                if (!paused && queued > 0 && AL10.alGetSourcei(src, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) AL10.alSourcePlay(src);
                if (done && queued == 0) break;
                Thread.sleep(25);
            }
            if (gen == generation) { ++generation; next(); }
        } catch (Throwable e) {
            if (gen == generation) status = "Ошибка: " + e.getClass().getSimpleName();
            System.err.println("[GazyavaVisual] music: " + e);
        } finally {
            try {
                if (src != 0) {
                    AL10.alSourceStop(src);
                    AL10.alSourcei(src, AL10.AL_BUFFER, 0);
                    AL10.alDeleteSources(src);
                    for (int b : bufs) if (b != 0) AL10.alDeleteBuffers(b);
                    if (source == src) source = 0;
                }
            } catch (Throwable ignored) {}
        }
    }
}

package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.sounds.JOrbisAudioStream;
import org.lwjgl.openal.AL10;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.sound.sampled.AudioFormat;

/** Плеер музыки игры и своих .ogg и островок с анимированным названием. */
public final class Music {
    private interface Source { InputStream open() throws java.io.IOException; }
    private record Track(String name, Source source) {}
    private record Pcm(ByteBuffer data, AudioFormat format) {}

    private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-music");
    private static List<Track> tracks = List.of();
    private static int index, source, buffer;
    private static volatile Pcm ready;
    private static volatile int request;
    private static boolean loading, paused;
    private static String title = "";
    private static float open;

    /** Сначала свои .ogg из папки, потом пластинки и фоновая музыка самой игры. */
    private static void scan() {
        var list = new ArrayList<Track>();
        try (var files = Files.list(Files.createDirectories(DIR))) {
            files.filter(p -> p.toString().toLowerCase().endsWith(".ogg")).sorted().forEach(p -> {
                String file = p.getFileName().toString();
                list.add(new Track(file.substring(0, file.length() - 4), () -> Files.newInputStream(p)));
            });
        } catch (Exception ignored) {}
        var resources = Minecraft.getInstance().getResourceManager();
        for (String folder : new String[] {"sounds/records", "sounds/music/game"})
            resources.listResources(folder, id -> id.getPath().endsWith(".ogg")).entrySet().stream()
                .sorted(Comparator.comparing(e -> e.getKey().toString()))
                .forEach(e -> {
                    String path = e.getKey().getPath();
                    String name = path.substring(path.lastIndexOf('/') + 1, path.length() - 4).replace('_', ' ');
                    list.add(new Track("Minecraft: " + name, () -> e.getValue().open()));
                });
        tracks = list;
    }

    static void toggle() {
        if (source == 0) {
            if (!loading) play(index);
            return;
        }
        paused = !paused;
        if (paused) AL10.alSourcePause(source);
        else AL10.alSourcePlay(source);
    }

    static void next() {
        play(index + 1);
    }

    private static void play(int i) {
        scan();
        stop();
        if (tracks.isEmpty()) {
            title = "";
            return;
        }
        index = Math.floorMod(i, tracks.size());
        Track track = tracks.get(index);
        title = track.name();
        loading = true;
        int id = ++request;
        Thread thread = new Thread(() -> {
            Pcm pcm;
            try (InputStream in = track.source().open(); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
                pcm = new Pcm(ogg.readAll(), ogg.getFormat());
            } catch (Exception e) {
                pcm = new Pcm(null, null);
            }
            if (id == request) ready = pcm;
        }, "gazyava-music");
        thread.setDaemon(true);
        thread.start();
    }

    private static void stop() {
        request++;
        ready = null;
        loading = paused = false;
        if (source != 0) {
            AL10.alSourceStop(source);
            AL10.alDeleteSources(source);
            AL10.alDeleteBuffers(buffer);
            source = buffer = 0;
        }
    }

    static void tick() {
        if (!Module.MUSIC.enabled) {
            if (source != 0 || loading) stop();
            return;
        }
        Pcm pcm = ready;
        if (pcm != null) {
            ready = null;
            loading = false;
            if (pcm.data() == null) {
                title = "Не открылся: " + title;
                return;
            }
            buffer = AL10.alGenBuffers();
            AL10.alBufferData(buffer, pcm.format().getChannels() == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16,
                pcm.data(), (int) pcm.format().getSampleRate());
            source = AL10.alGenSources();
            AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
            AL10.alSourcef(source, AL10.AL_GAIN, new float[] {0.5f, 1f, 0.2f}[Math.floorMod(Module.MUSIC.mode, 3)]);
            AL10.alSourcePlay(source);
        } else if (source != 0) {
            AL10.alSourcef(source, AL10.AL_GAIN, new float[] {0.5f, 1f, 0.2f}[Math.floorMod(Module.MUSIC.mode, 3)]);
            if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_STOPPED) next();
        }
    }

    static void render(GuiGraphicsExtractor g, Minecraft mc) {
        long now = System.currentTimeMillis();
        boolean playing = source != 0 && !paused;
        String text = loading ? "Загрузка: " + title : title.isEmpty() ? "[ — пауза/старт   ] — дальше" : title;
        open += ((playing || loading ? 1f : 0f) - open) * 0.08f;
        int width = 120 + Math.round(60 * open);
        int[] at = Layout.ISLAND.place(g, 180, 22);
        int x = at[0] + (180 - width) / 2, y = at[1];
        Hud.panel(g, x, y, width, 22);
        // прыгающий эквалайзер
        for (int i = 0; i < 4; i++) {
            int bar = playing ? 3 + (int) (9 * Math.abs(Math.sin(now / (130.0 + i * 37) + i))) : 3;
            g.fill(x + 8 + i * 4, y + 17 - bar, x + 10 + i * 4, y + 17, Config.accent(255));
        }
        // бегущая строка с волной
        int left = x + 28, room = width - 36;
        int full = mc.font.width(Hud.t(text));
        float shift = full > room ? (now / 35) % (full + 30) : -(room - full) / 2f;
        g.enableScissor(left, y, left + room, y + 22);
        for (int copy = 0; copy < (full > room ? 2 : 1); copy++) {
            float cx = left - shift + copy * (full + 30);
            for (int i = 0; i < text.length(); i++) {
                var letter = Hud.t(String.valueOf(text.charAt(i)));
                int dy = playing ? (int) Math.round(Math.sin(now / 180.0 - i * 0.55) * 1.6) : 0;
                boolean glow = playing && Math.floorMod(i - (int) (now / 70), 24) < 4;
                g.text(mc.font, letter, Math.round(cx), y + 7 + dy, glow ? Config.accent(255) : Hud.TEXT, false);
                cx += mc.font.width(letter);
            }
        }
        g.disableScissor();
        if (source != 0) {
            float seconds = AL10.alGetSourcef(source, 0x1024); // AL_SEC_OFFSET
            int bytes = AL10.alGetBufferi(buffer, AL10.AL_SIZE);
            int perSecond = AL10.alGetBufferi(buffer, AL10.AL_FREQUENCY) * AL10.alGetBufferi(buffer, AL10.AL_CHANNELS) * 2;
            float part = perSecond == 0 ? 0 : Math.min(1f, seconds * perSecond / bytes);
            g.fill(x + 8, y + 20, x + 8 + Math.round((width - 16) * part), y + 21, Config.accent(255));
        }
    }
}

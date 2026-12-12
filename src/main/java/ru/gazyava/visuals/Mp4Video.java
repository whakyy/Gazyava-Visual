package ru.gazyava.visuals;

import org.jcodec.api.FrameGrab;
import org.jcodec.api.PictureWithMetadata;
import org.jcodec.common.io.ByteBufferSeekableByteChannel;
import org.jcodec.common.model.Picture;

import java.nio.ByteBuffer;
import java.util.PriorityQueue;

/** Декодер H.264 из mp4 на чистой Java (JCodec): работает и на телефоне. Без классов игры — проверяется отдельно. */
final class Mp4Video {
    record Frame(int[] argb, int width, int height, double time) {}

    private static final int REORDER = 4; // B-кадры приходят не по порядку

    private final FrameGrab grab;
    private final int maxWidth;
    private final PriorityQueue<Frame> queue = new PriorityQueue<>((a, b) -> Double.compare(a.time(), b.time()));
    private boolean ended;
    private double kept = -1;
    /** Время конца последнего декодированного кадра. */
    double duration;

    Mp4Video(byte[] mp4, int maxWidth) throws Exception {
        this.grab = FrameGrab.createFrameGrab(ByteBufferSeekableByteChannel.readFromByteBuffer(ByteBuffer.wrap(mp4)));
        this.maxWidth = maxWidth;
    }

    /** Следующий кадр по порядку; кадры раньше late не переводятся в цвет (догоняем время). null — конец. */
    Frame next(double late) throws Exception {
        while (!ended && queue.size() <= REORDER) {
            PictureWithMetadata p = grab.getNativeFrameWithMetadata();
            if (p == null) { ended = true; break; }
            double time = p.getTimestamp();
            duration = Math.max(duration, time + p.getDuration());
            // отставший кадр пропускаем, но хотя бы 8 в секунду показываем
            if (time < late && time - kept < 0.12) continue;
            kept = time;
            queue.add(convert(p.getPicture(), time)); // буфер декодера переиспользуется
        }
        return queue.poll();
    }

    private Frame convert(Picture p, double time) {
        int sw = p.getCroppedWidth(), sh = p.getCroppedHeight();
        int w = Math.min(maxWidth, sw), h = Math.max(1, sh * w / sw);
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
}

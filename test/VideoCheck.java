import java.nio.file.*;

/** Проверка декодера в CI: порядок кадров, цвет и скорость. */
public class VideoCheck {
    public static void main(String[] args) throws Exception {
        var type = Class.forName("ru.gazyava.visuals.Mp4Video");
        var make = type.getDeclaredConstructor(byte[].class, int.class);
        make.setAccessible(true);
        var next = type.getDeclaredMethod("next", double.class);
        next.setAccessible(true);
        Object video = make.newInstance(Files.readAllBytes(Path.of("test/sample.mp4")), 288);
        int count = 0, disorder = 0;
        double last = -1, light = -1;
        int[] mean = new int[3];
        long start = System.nanoTime();
        for (Object f; (f = next.invoke(video, -1.0)) != null; count++) {
            var argb = f.getClass().getDeclaredMethod("argb");
            var time = f.getClass().getDeclaredMethod("time");
            argb.setAccessible(true);
            time.setAccessible(true);
            int[] px = (int[]) argb.invoke(f);
            double t = (double) time.invoke(f);
            long r = 0, g = 0, b = 0;
            for (int p : px) { r += p >> 16 & 255; g += p >> 8 & 255; b += p & 255; }
            mean = new int[] {(int) (r / px.length), (int) (g / px.length), (int) (b / px.length)};
            double l = (r + g + b) / (3.0 * px.length);
            if (t <= last || l < light - 4) disorder++;
            last = t;
            light = l;
        }
        double fps = count / ((System.nanoTime() - start) / 1e9);
        System.out.printf("CHECK frames=%d disorder=%d lastRGB=%d,%d,%d fps=%.1f%n", count, disorder, mean[0], mean[1], mean[2], fps);
        // ffmpeg даёт для последнего кадра 121,129,123
        if (count != 90 || disorder != 0 || Math.abs(mean[0] - 121) > 8 || Math.abs(mean[1] - 129) > 8 || Math.abs(mean[2] - 123) > 8)
            throw new AssertionError("decoder mismatch");
    }
}

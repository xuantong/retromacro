import android.graphics.Bitmap;
import android.os.SystemClock;
import java.io.DataInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Shell-only QA helper. Stream reduced PNGs to the host without storing media on Android. */
public final class GuardianFrames {
    public static void main(String[] args) throws Exception {
        int count = Integer.parseInt(args[0]);
        if (count < 1 || count > 32) throw new IllegalArgumentException();
        byte[] raw = new byte[2400 * 1080 * 4];
        Bitmap full = Bitmap.createBitmap(2400, 1080, Bitmap.Config.ARGB_8888);
        long start = SystemClock.elapsedRealtime();
        for (int i = 0; i < count; i++) {
            Process process = new ProcessBuilder("/system/bin/screencap").start();
            try (DataInputStream input = new DataInputStream(process.getInputStream())) {
                byte[] header = new byte[16];
                input.readFully(header);
                ByteBuffer info = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
                if (info.getInt() != 2400 || info.getInt() != 1080 || info.getInt() != 1)
                    throw new IllegalStateException("Expected 2400x1080 RGBA");
                input.readFully(raw);
                full.copyPixelsFromBuffer(ByteBuffer.wrap(raw));
            } finally {
                process.destroy();
            }
            Bitmap small = Bitmap.createScaledBitmap(full, 800, 360, false);
            small.compress(Bitmap.CompressFormat.PNG, 100, System.out);
            small.recycle();
            long delay = start + 145L * (i + 1) - SystemClock.elapsedRealtime();
            if (delay > 0) SystemClock.sleep(delay);
        }
        System.out.flush();
    }
}

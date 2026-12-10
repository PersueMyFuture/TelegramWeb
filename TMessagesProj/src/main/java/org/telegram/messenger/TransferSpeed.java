package org.telegram.messenger;

import android.os.SystemClock;

import java.util.HashMap;
import java.util.Locale;

// Per-transfer speed measurement shared by bubbles, downloads list and player.
public class TransferSpeed {

    private static final HashMap<String, double[]> samples = new HashMap<>();

    public static String format(long dialogId, int messageId, long bytes) {
        return formatKey("m" + dialogId + "_" + messageId, bytes);
    }

    public static synchronized String formatKey(String key, long bytes) {
        if (!OtherFeatures.isShowSpeed()) {
            return null;
        }
        long now = SystemClock.elapsedRealtime();
        double[] entry = samples.get(key);
        if (entry == null) {
            samples.put(key, new double[]{bytes, now, 0});
            return null;
        }
        long dt = now - (long) entry[1];
        if (dt >= 500) {
            double speed = (bytes - entry[0]) * 1000.0 / dt;
            if (speed < 0) {
                speed = 0;
            }
            entry[2] = entry[2] == 0 ? speed : entry[2] * 0.6 + speed * 0.4;
            entry[0] = bytes;
            entry[1] = now;
            if (bytes <= 0) {
                entry[2] = 0;
            }
        }
        if (now - (long) entry[1] > 8000) {
            entry[2] = 0;
        }
        return format((long) entry[2]);
    }

    public static String format(long bitsPerSecond) {
        if (bitsPerSecond <= 0) {
            return null;
        }
        if (bitsPerSecond >= 1024 * 1024) {
            return String.format(Locale.US, "%.1f MB/s", bitsPerSecond / 1048576.0);
        }
        if (bitsPerSecond >= 1024) {
            return String.format(Locale.US, "%.0f KB/s", bitsPerSecond / 1024.0);
        }
        return String.format(Locale.US, "%d B/s", bitsPerSecond);
    }
}

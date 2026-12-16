package com.rp5.powerondemand;

import android.os.IBinder;
import android.os.Parcel;

import java.nio.charset.StandardCharsets;

/**
 * Bridge to Retroid/AYN's stock "PServerBinder" system service, which runs a shell command with
 * elevated rights. This is how the app writes the vendor performance/fan settings and CPU/GPU
 * clock limits without Magisk or root.
 *
 * Wire format (as used by the firmware): a string array {command, "1"}, transaction code 0;
 * the reply is a byte array holding the command's stdout. Known firmware quirks:
 *  - only about the first 256 bytes of a command are executed, so commands are kept short;
 *  - on some builds only the first line of stdout comes back, so reads are single-line.
 */
final class PServer {
    private static final int MAX_COMMAND_BYTES = 250;
    private static IBinder binder;

    private PServer() {}

    private static synchronized IBinder binder() {
        if (binder != null && binder.isBinderAlive()) return binder;
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            binder = (IBinder) sm.getMethod("getService", String.class).invoke(null, "PServerBinder");
        } catch (Throwable t) {
            binder = null;
        }
        return binder;
    }

    static boolean available() {
        return binder() != null;
    }

    /** Runs one shell line. Returns trimmed stdout ("" when none) or null if the call failed. */
    static synchronized String exec(String command) {
        if (command.getBytes(StandardCharsets.UTF_8).length > MAX_COMMAND_BYTES) {
            throw new IllegalArgumentException("command too long for PServer: " + command);
        }
        IBinder b = binder();
        if (b == null) return null;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeStringArray(new String[]{command, "1"});
            if (!b.transact(0, data, reply, 0)) return null;
            byte[] out = reply.createByteArray();
            return out == null ? "" : new String(out, StandardCharsets.UTF_8).trim();
        } catch (Throwable t) {
            binder = null;
            return null;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }
}

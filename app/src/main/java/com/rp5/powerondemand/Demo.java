package com.rp5.powerondemand;

/**
 * Screenshot mode for README pictures taken on an emulator (no Retroid firmware there).
 * Debug builds only, and only with `adb shell setprop debug.rp5pod.demo 1`.
 * In release builds BuildConfig.DEBUG is false, so R8 removes all of this.
 */
final class Demo {
    private Demo() {}

    static boolean on() {
        if (!BuildConfig.DEBUG) return false;
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            return "1".equals(sp.getMethod("get", String.class).invoke(null, "debug.rp5pod.demo"));
        } catch (Throwable t) {
            return false;
        }
    }

    /** Retroid Pocket 5 (Snapdragon 865) clock tables. */
    static Device sd865() {
        Device d = new Device();
        d.clusters.add(cluster("policy0", "Little cores (CPU 0-3)",
                300000, 403200, 518400, 614400, 691200, 787200, 883200, 979200, 1075200, 1171200, 1248000,
                1344000, 1420800, 1516800, 1612800, 1708800, 1804800));
        d.clusters.add(cluster("policy4", "Big cores (CPU 4-6)",
                710400, 825600, 940800, 1056000, 1171200, 1286400, 1382400, 1478400, 1574400, 1670400,
                1766400, 1862400, 1958400, 2054400, 2150400, 2246400, 2342400, 2419200));
        d.clusters.add(cluster("policy7", "Prime core (CPU 7)",
                844800, 960000, 1075200, 1190400, 1305600, 1401600, 1516800, 1632000, 1747200, 1862400,
                1977600, 2073600, 2169600, 2265600, 2361600, 2457600, 2553600, 2649600, 2745600, 2841600));
        d.gpuFreqsHz = new int[]{587000000, 525000000, 490000000, 441600000, 400000000, 305000000};
        return d;
    }

    private static Device.Cluster cluster(String policy, String label, int... khz) {
        Device.Cluster c = new Device.Cluster();
        c.policy = policy;
        c.label = label;
        c.freqsKhz = khz;
        return c;
    }
}

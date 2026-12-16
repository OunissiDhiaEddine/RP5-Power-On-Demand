package com.rp5.powerondemand;

import java.util.ArrayList;
import java.util.List;

/** CPU clusters and GPU levels of this device, discovered once from sysfs (UI use only). */
final class Device {
    static final String CPUFREQ = "/sys/devices/system/cpu/cpufreq";
    static final String KGSL = "/sys/class/kgsl/kgsl-3d0";

    static final class Cluster {
        String policy;   // e.g. "policy4"
        String label;    // e.g. "Big cores (CPU 4-6)"
        int[] freqsKhz;  // ascending
    }

    final List<Cluster> clusters = new ArrayList<>();
    /** GPU frequencies in Hz, in kgsl power-level order (index 0 = fastest). Empty if unavailable. */
    int[] gpuFreqsHz = new int[0];

    private static volatile Device cached;

    /** Blocking (may call PServer); call off the main thread. */
    static Device get() {
        Device d = cached;
        if (d == null) {
            d = Demo.on() ? Demo.sd865() : discover();
            if (!d.clusters.isEmpty() || d.gpuFreqsHz.length > 0) cached = d;
        }
        return d;
    }

    private static Device discover() {
        Device d = new Device();
        List<String> policies = new ArrayList<>();
        for (String n : Sys.list(CPUFREQ)) if (n.startsWith("policy")) policies.add(n);
        policies.sort((a, b) -> Integer.compare(Sys.parseInt(a.substring(6)), Sys.parseInt(b.substring(6))));
        String[] names = policies.size() == 3
                ? new String[]{"Little cores", "Big cores", "Prime core"}
                : policies.size() == 2 ? new String[]{"Little cores", "Big cores"} : null;
        for (int i = 0; i < policies.size(); i++) {
            String p = policies.get(i);
            Cluster c = new Cluster();
            c.policy = p;
            c.freqsKhz = parseList(Sys.read(CPUFREQ + "/" + p + "/scaling_available_frequencies"));
            if (c.freqsKhz.length == 0) continue;
            java.util.Arrays.sort(c.freqsKhz);
            String cpus = Sys.read(CPUFREQ + "/" + p + "/related_cpus");
            String name = names != null ? names[i] : "Cluster " + (i + 1);
            c.label = cpus == null ? name : name + " (CPU " + cpuRange(cpus) + ")";
            d.clusters.add(c);
        }
        d.gpuFreqsHz = parseList(Sys.read(KGSL + "/gpu_available_frequencies"));
        return d;
    }

    private static String cpuRange(String cpus) {
        String[] p = cpus.trim().split("\\s+");
        return p.length == 1 ? p[0] : p[0] + "-" + p[p.length - 1];
    }

    static int[] parseList(String s) {
        if (s == null || s.trim().isEmpty()) return new int[0];
        String[] p = s.trim().split("\\s+");
        int[] out = new int[p.length];
        int n = 0;
        for (String x : p) {
            int v = Sys.parseInt(x);
            if (v > 0) out[n++] = v;
        }
        return java.util.Arrays.copyOf(out, n);
    }
}

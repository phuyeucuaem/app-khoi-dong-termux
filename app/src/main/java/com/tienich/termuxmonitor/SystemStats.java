package com.tienich.termuxmonitor;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;

/**
 * Doc % CPU. Cach 1: /proc/stat (chinh xac, nhung Android 8+ thuong chan).
 * Cach 2: uoc luong theo xung nhip cac nhan CPU (hien dau ~).
 */
final class SystemStats {

    static final class Cpu {
        final int percent;       // -1 = khong doc duoc
        final boolean estimated;

        Cpu(int percent, boolean estimated) {
            this.percent = percent;
            this.estimated = estimated;
        }
    }

    private final File procStat;
    private final File cpuRoot;
    private boolean procStatBlocked;
    private long lastTotal = -1;
    private long lastIdle = -1;

    SystemStats(File procStat, File cpuRoot) {
        this.procStat = procStat;
        this.cpuRoot = cpuRoot;
    }

    Cpu readCpu() {
        if (!procStatBlocked) {
            long[] now = parseStat(readLine(procStat));
            if (now == null) {
                procStatBlocked = true;
            } else {
                boolean first = lastTotal < 0;
                long total = now[0] - lastTotal;
                long idle = now[1] - lastIdle;
                lastTotal = now[0];
                lastIdle = now[1];
                if (first || total <= 0) {
                    return new Cpu(-1, false);
                }
                return new Cpu(percent(total - idle, total), false);
            }
        }
        return new Cpu(estimateFromFrequency(), true);
    }

    static int percent(long part, long whole) {
        if (whole <= 0) {
            return 0;
        }
        long value = Math.round(part * 100.0 / whole);
        return (int) Math.max(0, Math.min(100, value));
    }

    /** Tra ve {tong, ranh} tu dong "cpu ..." cua /proc/stat, hoac null. */
    private static long[] parseStat(String line) {
        if (line == null || !line.startsWith("cpu ")) {
            return null;
        }
        String[] f = line.trim().split("\\s+");
        if (f.length < 5) {
            return null;
        }
        try {
            long total = 0;
            for (int i = 1; i < f.length && i <= 8; i++) {
                total += Long.parseLong(f[i]);
            }
            long idle = Long.parseLong(f[4]) + (f.length > 5 ? Long.parseLong(f[5]) : 0);
            return new long[]{total, idle};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private int estimateFromFrequency() {
        long used = 0;
        long range = 0;
        for (int i = 0; new File(cpuRoot, "cpu" + i).exists(); i++) {
            File dir = new File(cpuRoot, "cpu" + i + "/cpufreq");
            long cur = readLong(new File(dir, "scaling_cur_freq"));
            long min = readLong(new File(dir, "cpuinfo_min_freq"));
            long max = readLong(new File(dir, "cpuinfo_max_freq"));
            if (cur < 0 || min < 0 || max <= min) {
                continue;
            }
            used += Math.max(0, Math.min(cur, max) - min);
            range += max - min;
        }
        return range == 0 ? -1 : percent(used, range);
    }

    private static long readLong(File file) {
        String line = readLine(file);
        if (line == null) {
            return -1;
        }
        try {
            return Long.parseLong(line.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String readLine(File file) {
        if (!file.canRead()) {
            return null;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            return reader.readLine();
        } catch (IOException | SecurityException e) {
            return null;
        }
    }
}

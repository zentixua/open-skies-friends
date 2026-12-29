package ua.zentix.osdiag;

import java.util.Arrays;

final class Stats {
    private Stats() {
    }

    /** Nearest-rank percentile of a sorted array; 0 when empty. */
    static double pct(double[] sorted, double p) {
        if (sorted.length == 0) {
            return 0;
        }
        int i = (int) Math.ceil(p * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(sorted.length - 1, i))];
    }

    static double[] sorted(double[] values, int count) {
        double[] s = Arrays.copyOf(values, count);
        Arrays.sort(s);
        return s;
    }

    /** One CSV line: numbers with a point and at most two decimals in every locale, null as nothing, no commas. */
    static String csv(Object... values) {
        StringBuilder b = new StringBuilder(128);
        for (int i = 0; i < values.length; i++) {
            Object v = values[i];
            if (i > 0) {
                b.append(',');
            }
            if (v instanceof Double || v instanceof Float) {
                double d = Math.round(((Number) v).doubleValue() * 100) / 100.0;
                if (d == Math.rint(d) && Math.abs(d) < 1e15) {
                    b.append((long) d);
                } else {
                    b.append(d);
                }
            } else if (v instanceof String s) {
                b.append(s.replace(',', ';').replace('\n', ' '));
            } else if (v != null) {
                b.append(v);
            }
        }
        return b.toString();
    }
}

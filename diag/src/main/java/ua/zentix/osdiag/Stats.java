package ua.zentix.osdiag;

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
}

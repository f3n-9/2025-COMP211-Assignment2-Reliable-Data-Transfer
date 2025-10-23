import java.util.ArrayList;
import java.util.List;

public class StatsRunner {
    private static class Params {
        int nsim = 100;
        double loss = 0.1;
        double corrupt = 0.1;
        double delay = 5.0;
        int trace = 0;
        int increment = 32;     // sender timer increment
        int windowSize = 3;     // sender window size
        List<Long> seeds = new ArrayList<>();
    }

    public static void main(String[] args) {
        Params p = parseArgs(args);

        // Propagate sender config via system properties so Sender.Init() can pick them up
        System.setProperty("sender.increment", Integer.toString(p.increment));
        System.setProperty("sender.windowSize", Integer.toString(p.windowSize));

        if (p.seeds.isEmpty()) {
            // default: test 10 seeds starting at 5000
            long start = 0;
            for (int i = 0; i < 10000; i++) p.seeds.add(start + i);
        }

        double sum = 0.0;
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        List<Double> times = new ArrayList<>(p.seeds.size());

        for (long seed : p.seeds) {
            NetworkSimulator simulator = new NetworkSimulator(p.nsim, p.loss, p.corrupt, p.delay, p.trace, seed);
            simulator.runSimulator();
            double last = simulator.getLastEventTime();
            times.add(last);
            sum += last;
            if (last < min) min = last;
            if (last > max) max = last;
        }

        int n = times.size();
        double mean = sum / n;
        double var = 0.0;
        for (double t : times) {
            double d = t - mean;
            var += d * d;
        }
        var /= n; // population variance

        // Report
        System.out.println("==== StatsRunner Report ====");
        System.out.println("nsim=" + p.nsim + ", loss=" + p.loss + ", corrupt=" + p.corrupt + ", delay=" + p.delay + ", trace=" + p.trace);
        System.out.println("sender.increment=" + p.increment + ", sender.windowSize=" + p.windowSize);
        System.out.println("seeds=" + p.seeds);
        System.out.printf("count=%d, mean=%.3f, min=%.3f, max=%.3f, variance=%.3f%n", n, mean, min, max, var);
    }

    private static Params parseArgs(String[] args) {
        Params p = new Params();
        for (String arg : args) {
            if (!arg.startsWith("--")) continue;
            int eq = arg.indexOf('=');
            String key = eq > 2 ? arg.substring(2, eq) : arg.substring(2);
            String val = eq > 2 ? arg.substring(eq + 1) : "";
            switch (key) {
                case "nsim": p.nsim = parseIntOr(val, p.nsim); break;
                case "loss": p.loss = parseDoubleOr(val, p.loss); break;
                case "corrupt": p.corrupt = parseDoubleOr(val, p.corrupt); break;
                case "delay": p.delay = parseDoubleOr(val, p.delay); break;
                case "trace": p.trace = parseIntOr(val, p.trace); break;
                case "increment": p.increment = parseIntOr(val, p.increment); break;
                case "window":
                case "windowSize": p.windowSize = parseIntOr(val, p.windowSize); break;
                case "seeds": p.seeds = parseSeeds(val); break;
                case "seedRange": p.seeds = parseRange(val); break; // alt alias: a..b
                default: // ignore unknown
            }
        }
        return p;
    }

    private static int parseIntOr(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private static double parseDoubleOr(String s, double def) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return def; }
    }

    private static List<Long> parseSeeds(String s) {
        if (s == null || s.isEmpty()) return new ArrayList<>();
        // support comma-separated values and range like a..b
        if (s.contains("..")) return parseRange(s);
        List<Long> list = new ArrayList<>();
        for (String part : s.split(",")) {
            part = part.trim();
            if (part.isEmpty()) continue;
            try { list.add(Long.parseLong(part)); } catch (Exception ignored) {}
        }
        return list;
    }

    private static List<Long> parseRange(String s) {
        List<Long> list = new ArrayList<>();
        if (s == null) return list;
        String[] ab = s.split("\\.\\.");
        if (ab.length != 2) return list;
        try {
            long a = Long.parseLong(ab[0].trim());
            long b = Long.parseLong(ab[1].trim());
            if (b < a) { long t = a; a = b; b = t; }
            for (long v = a; v <= b; v++) list.add(v);
        } catch (Exception ignored) {}
        return list;
    }
}

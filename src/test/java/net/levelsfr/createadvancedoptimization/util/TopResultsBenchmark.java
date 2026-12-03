package net.levelsfr.createadvancedoptimization.util;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

public final class TopResultsBenchmark {

    private static final Comparator<Candidate> BEST_FIRST = Comparator.comparingInt(Candidate::score).reversed()
        .thenComparingInt(Candidate::index);
    private static final int RUNS = 21;
    private static volatile List<Candidate> result;

    public static void main(String[] args) {
        System.out.printf("%s, Java %s, median of %d runs after warmup%n",
            System.getProperty("os.arch"), Runtime.version(), RUNS);
        for (int size : new int[]{1_000, 10_000, 100_000}) {
            benchmark(size, 10);
            benchmark(size, 50);
        }
    }

    private static void benchmark(int size, int limit) {
        Random random = new Random(71);
        List<Candidate> input = new ArrayList<>(size);
        for (int index = 0; index < size; index++) {
            input.add(new Candidate(index, random.nextInt(size / 10)));
        }
        Supplier<List<Candidate>> full = () -> {
            List<Candidate> sorted = new ArrayList<>(input);
            sorted.sort(BEST_FIRST);
            return List.copyOf(sorted.subList(0, limit));
        };
        Supplier<List<Candidate>> bounded = () -> {
            TopResults<Candidate> top = new TopResults<>(limit, BEST_FIRST);
            input.forEach(top::add);
            return top.sorted();
        };
        if (!full.get().equals(bounded.get())) {
            throw new AssertionError("Ranking mismatch");
        }
        for (int i = 0; i < 30; i++) {
            result = full.get();
            result = bounded.get();
        }

        ThreadMXBean bean = ManagementFactory.getPlatformMXBean(ThreadMXBean.class);
        long thread = Thread.currentThread().threadId();
        Measurement fullRun = new Measurement();
        Measurement boundedRun = new Measurement();
        for (int i = 0; i < RUNS; i++) {
            if ((i & 1) == 0) {
                fullRun.record(i, full, bean, thread);
                boundedRun.record(i, bounded, bean, thread);
            } else {
                boundedRun.record(i, bounded, bean, thread);
                fullRun.record(i, full, bean, thread);
            }
        }
        System.out.printf(java.util.Locale.ROOT,
            "N=%6d K=%2d  sort %.3f ms / %d bytes   bounded %.3f ms / %d bytes%n",
            size, limit, median(fullRun.nanos) / 1e6, median(fullRun.bytes),
            median(boundedRun.nanos) / 1e6, median(boundedRun.bytes));
    }

    private static long median(long[] values) {
        Arrays.sort(values);
        return values[values.length / 2];
    }

    private static final class Measurement {
        private final long[] nanos = new long[RUNS];
        private final long[] bytes = new long[RUNS];

        private void record(int run, Supplier<List<Candidate>> operation, ThreadMXBean bean, long thread) {
            long before = bean == null ? -1L : bean.getThreadAllocatedBytes(thread);
            long start = System.nanoTime();
            result = operation.get();
            nanos[run] = System.nanoTime() - start;
            bytes[run] = before < 0 ? -1L : bean.getThreadAllocatedBytes(thread) - before;
        }
    }

    private record Candidate(int index, int score) {
    }
}

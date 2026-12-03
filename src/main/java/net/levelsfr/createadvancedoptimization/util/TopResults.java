package net.levelsfr.createadvancedoptimization.util;

import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

public final class TopResults<T> {

    private final int limit;
    private final Comparator<? super T> bestFirst;
    private final PriorityQueue<T> entries;

    public TopResults(int limit, Comparator<? super T> bestFirst) {
        this.limit = limit;
        this.bestFirst = bestFirst;
        this.entries = new PriorityQueue<>(Math.max(1, limit), bestFirst.reversed());
    }

    public void add(T entry) {
        if (entries.size() < limit) {
            entries.add(entry);
        } else if (limit > 0 && bestFirst.compare(entry, entries.element()) < 0) {
            entries.remove();
            entries.add(entry);
        }
    }

    public List<T> sorted() {
        return entries.stream().sorted(bestFirst).toList();
    }
}

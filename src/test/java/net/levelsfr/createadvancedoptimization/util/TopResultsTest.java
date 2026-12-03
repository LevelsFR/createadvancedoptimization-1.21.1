package net.levelsfr.createadvancedoptimization.util;

import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TopResultsTest {

    @Test
    void sameSelectionAndOrderAsFullSort() {
        Comparator<Integer> bestFirst = Comparator.reverseOrder();
        List<Integer> input = new Random(71).ints(10_000, -100, 100).boxed().toList();
        for (int limit : new int[]{0, 1, 10, 50, 11_000}) {
            TopResults<Integer> ranking = new TopResults<>(limit, bestFirst);
            input.forEach(ranking::add);
            assertEquals(input.stream().sorted(bestFirst).limit(limit).toList(), ranking.sorted());
        }
    }
}

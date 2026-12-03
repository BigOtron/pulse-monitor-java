package com.pulsemonitor.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DropOldestQueueTest {

    @Test
    void dropsTheOldestWhenFull() {
        DropOldestQueue<Integer> queue = new DropOldestQueue<>(2);
        assertEquals(0, queue.add(1));
        assertEquals(0, queue.add(2));
        assertEquals(1, queue.add(3));
        List<Integer> left = new ArrayList<>();
        queue.drainTo(left, 10);
        assertEquals(List.of(2, 3), left);
    }
}

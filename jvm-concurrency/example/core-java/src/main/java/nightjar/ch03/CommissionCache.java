package nightjar.ch03;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/** 50 threads ask for the same supplier's commission rate at the same moment. */
public final class CommissionCache {
    private final ConcurrentHashMap<String, Integer> rates = new ConcurrentHashMap<>();
    final AtomicInteger loads = new AtomicInteger();

    /** Wrong on purpose: each call is atomic, the pair is not. */
    int getThenPut(String supplier) {
        Integer rate = rates.get(supplier);
        if (rate == null) {
            rate = loadRate(supplier);
            rates.put(supplier, rate);
        }
        return rate;
    }

    int computeIfAbsent(String supplier) {
        return rates.computeIfAbsent(supplier, this::loadRate);
    }

    private int loadRate(String supplier) {
        loads.incrementAndGet();
        try {
            Thread.sleep(20);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return 15; // percent
    }

    static int loadsWith(CommissionCache cache, Function<String, Integer> lookup) throws Exception {
        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(50)) {
            for (int i = 0; i < 50; i++) {
                pool.submit(() -> {
                    go.await();
                    return lookup.apply("cobalt");
                });
            }
            go.countDown();
        }
        return cache.loads.get();
    }

    public static void main(String[] args) throws Exception {
        CommissionCache a = new CommissionCache();
        System.out.println("get then put:    " + loadsWith(a, a::getThenPut) + " loads");
        CommissionCache b = new CommissionCache();
        System.out.println("computeIfAbsent: " + loadsWith(b, b::computeIfAbsent) + " load");
    }
}

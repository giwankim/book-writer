package nightjar.ch04;

import java.util.concurrent.*;

/** 16 stuck tasks meet two pools with core 2 and max 8. */
public final class PoolGrowth {
    static void fill(String label, BlockingQueue<Runnable> queue) throws InterruptedException {
        CountDownLatch release = new CountDownLatch(1);
        ThreadPoolExecutor pool = new ThreadPoolExecutor(2, 8, 30, TimeUnit.SECONDS, queue);
        int rejected = 0;
        for (int i = 0; i < 16; i++) {
            try {
                pool.execute(() -> {
                    try {
                        release.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            } catch (RejectedExecutionException e) {
                rejected++;
            }
        }
        System.out.printf("%-16s threads=%d queued=%d rejected=%d%n",
                label, pool.getPoolSize(), pool.getQueue().size(), rejected);
        release.countDown();
        pool.close();
    }

    public static void main(String[] args) throws InterruptedException {
        fill("unbounded queue:", new LinkedBlockingQueue<>());
        fill("queue of 4:", new ArrayBlockingQueue<>(4));
    }
}

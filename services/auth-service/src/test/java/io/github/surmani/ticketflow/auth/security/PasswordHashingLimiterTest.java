package io.github.surmani.ticketflow.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.surmani.ticketflow.auth.security.PasswordHashingLimiter.HashingCapacityExceededException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class PasswordHashingLimiterTest {

    @Test
    void runsTheOperationAndReturnsItsResult() {
        PasswordHashingLimiter limiter = new PasswordHashingLimiter(1, Duration.ofMillis(100));

        assertThat(limiter.run(() -> "hash")).isEqualTo("hash");
        assertThat(limiter.run(() -> "again")).isEqualTo("again");
    }

    @Test
    void rejectsWhenAllSlotsStayBusy() throws Exception {
        PasswordHashingLimiter limiter = new PasswordHashingLimiter(1, Duration.ofMillis(100));
        CountDownLatch slotTaken = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<String> busy = executor.submit(() -> limiter.run(() -> {
                slotTaken.countDown();
                await(release);
                return "first";
            }));
            assertThat(slotTaken.await(5, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() -> limiter.run(() -> "second")).isInstanceOf(HashingCapacityExceededException.class);

            release.countDown();
            assertThat(busy.get(5, TimeUnit.SECONDS)).isEqualTo("first");
            assertThat(limiter.run(() -> "third")).isEqualTo("third");
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void releasesTheSlotWhenTheOperationFails() {
        PasswordHashingLimiter limiter = new PasswordHashingLimiter(1, Duration.ofMillis(100));

        assertThatThrownBy(() -> limiter.run(() -> {
                    throw new IllegalStateException("boom");
                }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(limiter.run(() -> "ok")).isEqualTo("ok");
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThatThrownBy(() -> new PasswordHashingLimiter(0, Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

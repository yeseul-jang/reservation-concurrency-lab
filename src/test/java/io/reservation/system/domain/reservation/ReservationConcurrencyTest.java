package io.reservation.system.domain.reservation;

import io.reservation.system.domain.slot.Slot;
import io.reservation.system.domain.slot.SlotRepository;
import io.reservation.system.infra.redis.RedisStockService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ReservationConcurrencyTest {

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private SlotRepository slotRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private RedisStockService redisStockService;

    @AfterEach
    void tearDown() {
        reservationRepository.deleteAllInBatch();
        slotRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("Optimistic Lock은 version 충돌을 감지하여 오버부킹을 방지한다")
    void reserve_concurrently_with_optimistic_lock() throws InterruptedException {
        Slot slot = createSlot("Optimistic Lock Test Slot", 50);

        TestResult result = runConcurrentReservation(
                100,
                userId -> reservationService.reserveWithOptimisticLock(slot.getId(), userId)
        );

        long reservationCount = reservationRepository.countBySlotId(slot.getId());
        Slot foundSlot = slotRepository.findById(slot.getId()).orElseThrow();

        System.out.println("=========== Optimistic ============");
        System.out.println("successCount = " + result.successCount());
        System.out.println("failCount = " + result.failCount());
        System.out.println("remainingCapacity = " + foundSlot.getRemainingCapacity());
        System.out.println("reservationCount = " + reservationCount);
        System.out.println("elapsedMillis = " + result.elapsedMillis());

        //assertThat(reservationCount).isEqualTo(50);
        //assertThat(foundSlot.getRemainingCapacity()).isEqualTo(0);
        assertThat(reservationCount).isLessThanOrEqualTo(50);
        assertThat(foundSlot.getRemainingCapacity()).isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("Pessimistic Lock은 row lock을 통해 오버부킹을 방지한다")
    void reserve_concurrently_with_pessimistic_lock() throws InterruptedException {
        Slot slot = createSlot("Pessimistic Lock Test Slot", 50);

        TestResult result = runConcurrentReservation(
                100,
                userId -> reservationService.reserveWithPessimisticLock(slot.getId(), userId)
        );

        long reservationCount = reservationRepository.countBySlotId(slot.getId());
        Slot foundSlot = slotRepository.findById(slot.getId()).orElseThrow();

        System.out.println("=========== Pessimistic ============");
        System.out.println("successCount = " + result.successCount());
        System.out.println("failCount = " + result.failCount());
        System.out.println("remainingCapacity = " + foundSlot.getRemainingCapacity());
        System.out.println("reservationCount = " + reservationCount);
        System.out.println("elapsedMillis = " + result.elapsedMillis());

        assertThat(reservationCount).isEqualTo(50);
        assertThat(foundSlot.getRemainingCapacity()).isEqualTo(0);
    }

    @Test
    @DisplayName("Redis Atomic Counter는 재고를 선차감하여 오버부킹을 방지한다")
    void reserve_concurrently_with_redis_atomic_counter() throws InterruptedException {
        Slot slot = createSlot("Redis Atomic Stock Test Slot", 50);
        redisStockService.initializeStock(slot.getId(), slot.getTotalCapacity());

        TestResult result = runConcurrentReservation(
                100,
                userId -> reservationService.reserveWithRedis(slot.getId(), userId)
        );

        long reservationCount = reservationRepository.countBySlotId(slot.getId());
        Long redisStock = redisStockService.getStock(slot.getId());

        System.out.println("=========== Redis ============");
        System.out.println("successCount = " + result.successCount());
        System.out.println("failCount = " + result.failCount());
        System.out.println("redisStock = " + redisStock);
        System.out.println("reservationCount = " + reservationCount);
        System.out.println("elapsedMillis = " + result.elapsedMillis());

        assertThat(reservationCount).isEqualTo(50);
        assertThat(redisStock).isEqualTo(0);
    }

    private Slot createSlot(String name, int capacity) {
        return slotRepository.save(
                Slot.create(
                        name,
                        capacity,
                        LocalDateTime.now().plusDays(1),
                        LocalDateTime.now().plusDays(1).plusHours(2)
                )
        );
    }

    private TestResult runConcurrentReservation(
            int threadCount,
            ReservationTask task
    ) throws InterruptedException {
        ExecutorService executorService = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failCount = new AtomicInteger();

        long startMillis = System.currentTimeMillis();

        for (int i = 0; i < threadCount; i++) {
            long userId = i + 1;

            executorService.submit(() -> {
                try {
                    startLatch.await();
                    task.reserve(userId);
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failCount.incrementAndGet();
                    System.out.println("failed: " + e.getClass().getSimpleName() + " - " + e.getMessage());
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();

        boolean completed = doneLatch.await(10, TimeUnit.SECONDS);
        executorService.shutdown();

        if (!completed) {
            throw new IllegalStateException("Test did not finish within timeout");
        }

        long elapsedMillis = System.currentTimeMillis() - startMillis;

        return new TestResult(
                successCount.get(),
                failCount.get(),
                elapsedMillis
        );
    }

    @FunctionalInterface
    private interface ReservationTask {
        void reserve(Long userId);
    }

    private record TestResult(
            int successCount,
            int failCount,
            long elapsedMillis
    ) {
    }
}
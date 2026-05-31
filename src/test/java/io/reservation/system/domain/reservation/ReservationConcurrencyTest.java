package io.reservation.system.domain.reservation;

import io.reservation.system.domain.slot.Slot;
import io.reservation.system.domain.slot.SlotRepository;
import io.reservation.system.infra.redis.RedisLuaStockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
    private RedisLuaStockService redisLuaStockService;

    private static final int CAPACITY = 10;
    private static final int THREAD_COUNT = 100;
    private static final int NO_LOCK_THREAD_COUNT = 1000;

    @BeforeEach
    void setUp() {
        reservationRepository.deleteAll();
        slotRepository.deleteAll();
    }

    @Test
    @DisplayName("NoLock - 동시 요청 시 오버부킹 발생")
    void noLock_concurrency_test() throws InterruptedException {
        Slot slot = slotRepository.save(Slot.create(
                "NoLock 테스트 슬롯",
                CAPACITY,
                LocalDateTime.now().plusDays(1),
                LocalDateTime.now().plusDays(2)
        ));

        TestResult result = runConcurrent(slot.getId(), "noLock", NO_LOCK_THREAD_COUNT);

        Slot foundSlot = slotRepository.findById(slot.getId()).orElseThrow();
        long reservationCount = reservationRepository.countBySlotId(slot.getId());

        printResult("NoLock", result, foundSlot.getRemainingCapacity(), reservationCount);

        // 오버부킹 발생 확인 (의도적)
        assertThat(reservationCount).isGreaterThan(CAPACITY);
        assertThat(foundSlot.getRemainingCapacity()).isLessThan(0);
    }

    @Test
    @DisplayName("Optimistic Lock - 동시 요청 시 오버부킹 방지")
    void optimisticLock_concurrency_test() throws InterruptedException {
        Slot slot = slotRepository.save(Slot.create(
                "Optimistic 테스트 슬롯",
                CAPACITY,
                LocalDateTime.now().plusDays(1),
                LocalDateTime.now().plusDays(2)
        ));

        TestResult result = runConcurrent(slot.getId(), "optimistic", THREAD_COUNT);

        Slot foundSlot = slotRepository.findById(slot.getId()).orElseThrow();
        long reservationCount = reservationRepository.countBySlotId(slot.getId());

        printResult("Optimistic", result, foundSlot.getRemainingCapacity(), reservationCount);

        assertThat(reservationCount).isEqualTo(CAPACITY);
        assertThat(foundSlot.getRemainingCapacity()).isEqualTo(0);
    }

    @Test
    @DisplayName("Pessimistic Lock - 동시 요청 시 오버부킹 방지")
    void pessimisticLock_concurrency_test() throws InterruptedException {
        Slot slot = slotRepository.save(Slot.create(
                "Pessimistic 테스트 슬롯",
                CAPACITY,
                LocalDateTime.now().plusDays(1),
                LocalDateTime.now().plusDays(2)
        ));

        TestResult result = runConcurrent(slot.getId(), "pessimistic", THREAD_COUNT);

        Slot foundSlot = slotRepository.findById(slot.getId()).orElseThrow();
        long reservationCount = reservationRepository.countBySlotId(slot.getId());

        printResult("Pessimistic", result, foundSlot.getRemainingCapacity(), reservationCount);

        assertThat(result.successCount()).isEqualTo(CAPACITY);
        assertThat(result.failCount()).isEqualTo(THREAD_COUNT - CAPACITY);
        assertThat(reservationCount).isEqualTo(CAPACITY);
        assertThat(foundSlot.getRemainingCapacity()).isEqualTo(0);
    }

    @Test
    @DisplayName("Redis Lua - 동시 요청 시 오버부킹 방지")
    void redisLua_concurrency_test() throws InterruptedException {
        Slot slot = slotRepository.save(Slot.create(
                "RedisLua 테스트 슬롯",
                CAPACITY,
                LocalDateTime.now().plusDays(1),
                LocalDateTime.now().plusDays(2)
        ));
        redisLuaStockService.initializeStock(slot.getId(), CAPACITY);

        TestResult result = runConcurrent(slot.getId(), "redisLua", THREAD_COUNT);

        long reservationCount = reservationRepository.countBySlotId(slot.getId());
        Long redisStock = redisLuaStockService.getStock(slot.getId());

        System.out.println("=========== RedisLua ============");
        System.out.println("requestCount = " + result.requestCount());
        System.out.println("successCount = " + result.successCount());
        System.out.println("failCount = " + result.failCount());
        System.out.println("redisStock = " + redisStock);
        System.out.println("reservationCount = " + reservationCount);
        System.out.println("elapsedMillis = " + result.elapsedMillis());
        System.out.println("throughput = " + result.throughputPerSecond() + " requests/sec");

        assertThat(result.successCount()).isEqualTo(CAPACITY);
        assertThat(result.failCount()).isEqualTo(THREAD_COUNT - CAPACITY);
        assertThat(reservationCount).isEqualTo(CAPACITY);
        assertThat(redisStock).isEqualTo(0);
    }

    private TestResult runConcurrent(Long slotId, String strategy, int threadCount) throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            final long userId = i + 1L;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    reservationService.reserve(slotId, userId, strategy);
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        long startMillis = System.currentTimeMillis();
        startLatch.countDown();
        doneLatch.await(30, TimeUnit.SECONDS);
        executor.shutdown();
        long elapsedMillis = System.currentTimeMillis() - startMillis;

        return new TestResult(
                threadCount,
                successCount.get(),
                failCount.get(),
                elapsedMillis
        );
    }

    private void printResult(
            String name,
            TestResult result,
            int remainingCapacity,
            long reservationCount
    ) {
        System.out.println("=========== " + name + " ============");
        System.out.println("requestCount = " + result.requestCount());
        System.out.println("successCount = " + result.successCount());
        System.out.println("failCount = " + result.failCount());
        System.out.println("remainingCapacity = " + remainingCapacity);
        System.out.println("reservationCount = " + reservationCount);
        System.out.println("elapsedMillis = " + result.elapsedMillis());
        System.out.println("throughput = " + result.throughputPerSecond() + " requests/sec");
    }

    private record TestResult(
            int requestCount,
            int successCount,
            int failCount,
            long elapsedMillis
    ) {
        double throughputPerSecond() {
            if (elapsedMillis == 0) {
                return requestCount;
            }
            return requestCount * 1000.0 / elapsedMillis;
        }
    }
}

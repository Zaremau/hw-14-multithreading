package com.minibank;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TransferServiceDeadlockTest {

    private final  TransferService transferService = new TransferService();


    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    @DisplayName("ДО: Встречные переводы A->B и B->A приводят к взаимной блокировке (Deadlock)")
    void transferWithDeadlock_shouldCauseDeadlock() throws InterruptedException{
        Account account1 = new Account(1L, new BigDecimal("1000.00"));
        Account account2 = new Account(2L, new BigDecimal("1000.00"));

        CountDownLatch countDownLatch = new CountDownLatch(1);
        ExecutorService executorService = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });

            executorService.submit(() -> {
                await(countDownLatch);
                transferService.transferWithDeadlock(account1, account2, new BigDecimal("100.00"));
            });

            executorService.submit(() -> {
                await(countDownLatch);
                transferService.transferWithDeadlock(account2, account1, new BigDecimal("100.00"));
            });

            countDownLatch.countDown();

            boolean finished = executorService.awaitTermination(500, TimeUnit.MILLISECONDS);
            assertFalse(finished, "Потоки не должны были завершиться из-за дедлока");

            ThreadMXBean threadMXBean = ManagementFactory.getThreadMXBean();
            long[] deadlockedThreadIds = threadMXBean.findDeadlockedThreads();

            assertNotNull(deadlockedThreadIds);
            assertEquals(2, deadlockedThreadIds.length);

            for (ThreadInfo info : threadMXBean.getThreadInfo(deadlockedThreadIds)) {
                System.out.printf("Поток '%s' заблокирован на мониторе %s, который удерживает '%s'%n",
                        info.getThreadName(), info.getLockName(), info.getLockOwnerName());
            }
            executorService.shutdownNow();
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    @DisplayName("ПОСЛЕ: Упорядочивание блокировок по ID полностью предотвращает дедлок при встречных переводах")
    void transferSafe_shouldCompleteWithoutDeadlockAndKeepConsistentBalances() throws InterruptedException {
        Account account1 = new Account(1L, new BigDecimal("1000.00"));
        Account account2 = new Account(2L, new BigDecimal("1000.00"));

        int pairsCount = 10;
        CountDownLatch countDownLatch = new CountDownLatch(1);
        try (ExecutorService executorService = Executors.newFixedThreadPool(4)) {
            for(int i = 0; i < pairsCount; i++){
               executorService.submit(() -> {
                   await(countDownLatch);
                   transferService.transferSafe(account1, account2, new BigDecimal("10.00"));
               });

                executorService.submit(() -> {
                    await(countDownLatch);
                    transferService.transferSafe(account2, account1, new BigDecimal("20.00"));
                });
            }
            countDownLatch.countDown();
            executorService.shutdown();

            boolean finished = executorService.awaitTermination(3, TimeUnit.SECONDS);
            assertTrue(finished, "Все потоки должны успешно завершиться без дедлока");

            assertEquals(0, new BigDecimal("1100.00").compareTo(account1.getBalance()));
            assertEquals(0, new BigDecimal("900.00").compareTo(account2.getBalance()));
        }


    }

    private void await(CountDownLatch latch){
        try {
            latch.await();
        }catch (InterruptedException e){
            Thread.currentThread().interrupt();
        }
    }
}

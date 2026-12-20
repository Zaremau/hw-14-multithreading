package com.minibank;

import java.math.BigDecimal;

public class TransferService {

    /**
     * ДО ИСПРАВЛЕНИЯ: При встречном переводе A -> B и B -> A гарантированно приводит к взаимной блокировке (Deadlock).
     */
    public void transferWithDeadlock(Account from, Account to, BigDecimal amount) {
        synchronized (from) {
            // имитация задержки
            sleep(50);

            synchronized (to) {
                from.withdraw(amount);
                to.deposit(amount);
            }
        }
    }

    /**
     * ПОСЛЕ ИСПРАВЛЕНИЯ: упорядочивание захвата блокировок.
     * Всегда блокируем сначала счёт с меньшим ID, затем с большим — независимо от направления перевода.
     */
    public void transferSafe(Account from, Account to, BigDecimal amount) {
        if (from.getId().equals(to.getId())) {
            throw new IllegalArgumentException("Нельзя перевести средства на тот же самый счёт");
        }

        Account firstLock = from.getId() < to.getId() ? from : to;
        Account secondLock = from.getId() < to.getId() ? to : from;

        synchronized (firstLock) {
            sleep(50);

            synchronized (secondLock) {
                from.withdraw(amount);
                to.deposit(amount);
            }
        }
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

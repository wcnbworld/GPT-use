package com.requiem.pet;

import java.net.Socket;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Maintains lightweight RFC 2177 IMAP IDLE connections for near-instant mail arrival alerts. */
final class MailIdleWatcher {
    private static final int IDLE_HEARTBEAT_MS = 240_000;
    private final MailReminders reminders;
    private final Runnable onMailArrived;
    private final Map<MailReminders.Provider, Worker> workers = new EnumMap<>(MailReminders.Provider.class);
    private boolean disposed;

    MailIdleWatcher(MailReminders reminders, Runnable onMailArrived) {
        this.reminders = reminders;
        this.onMailArrived = onMailArrived;
    }

    synchronized void sync() {
        if (disposed) return;
        boolean realtime = reminders.realtime();
        for (MailReminders.Provider provider : MailReminders.Provider.values()) {
            MailReminders.Account acc = reminders.account(provider);
            boolean shouldRun = realtime && acc.enabled() && !acc.address().isEmpty();
            Worker existing = workers.get(provider);
            if (!shouldRun) {
                if (existing != null) {
                    existing.stop();
                    workers.remove(provider);
                }
                continue;
            }
            if (existing != null && existing.revision.equals(acc.revision()) && existing.alive()) {
                continue;
            }
            if (existing != null) existing.stop();
            Worker next = new Worker(provider, acc.address(), acc.revision());
            workers.put(provider, next);
            next.start();
        }
    }

    synchronized void stopAll() {
        disposed = true;
        for (Worker w : workers.values()) w.stop();
        workers.clear();
    }

    private final class Worker implements Runnable {
        final MailReminders.Provider provider;
        final String address;
        final String revision;
        final AtomicBoolean stopFlag = new AtomicBoolean(false);
        final AtomicReference<Socket> activeSocket = new AtomicReference<>();
        private Thread thread;

        Worker(MailReminders.Provider provider, String address, String revision) {
            this.provider = provider;
            this.address = address;
            this.revision = revision;
        }

        void start() {
            thread = new Thread(this, "mail-idle-" + provider.name().toLowerCase(java.util.Locale.US));
            thread.setDaemon(true);
            thread.start();
        }

        boolean alive() {
            return !stopFlag.get() && thread != null && thread.isAlive();
        }

        void stop() {
            stopFlag.set(true);
            Socket s = activeSocket.getAndSet(null);
            if (s != null) {
                try { s.close(); } catch (Exception ignored) { }
            }
            if (thread != null) thread.interrupt();
        }

        @Override public void run() {
            long backoffMs = 5_000L;
            boolean idleUnsupported = false;
            boolean didInitialCheck = false;
            while (!stopFlag.get()) {
                MailReminders.Account acc = reminders.account(provider);
                if (!reminders.realtime() || !acc.enabled() || !revision.equals(acc.revision())) return;

                if (!didInitialCheck) {
                    didInitialCheck = true;
                    reminders.check(provider, true);
                    if (reminders.account(provider).pending() > 0) onMailArrived.run();
                }

                if (idleUnsupported) {
                    if (!sleepQuiet(60_000L)) return;
                    reminders.check(provider, true);
                    if (reminders.account(provider).pending() > 0) onMailArrived.run();
                    continue;
                }

                try {
                    String password = reminders.decryptPassword(provider);
                    MailInbox.IdleOutcome outcome = MailInbox.idleWait(
                        provider.host, address, password, IDLE_HEARTBEAT_MS, activeSocket, stopFlag);
                    if (stopFlag.get()) return;
                    if (outcome == MailInbox.IdleOutcome.NEW_MAIL) {
                        backoffMs = 5_000L;
                        reminders.check(provider, true);
                        onMailArrived.run();
                    } else if (outcome == MailInbox.IdleOutcome.TIMEOUT) {
                        backoffMs = 5_000L;
                        reminders.check(provider, true);
                        if (reminders.account(provider).pending() > 0) onMailArrived.run();
                    } else if (outcome == MailInbox.IdleOutcome.UNSUPPORTED) {
                        idleUnsupported = true;
                    } else {
                        if (!sleepQuiet(backoffMs)) return;
                        backoffMs = Math.min(60_000L, backoffMs * 2L);
                    }
                } catch (MailInbox.LoginRejected rejected) {
                    reminders.markLoginRejected(provider, revision);
                    if (!sleepQuiet(300_000L)) return;
                } catch (Exception ignored) {
                    if (stopFlag.get()) return;
                    if (!sleepQuiet(backoffMs)) return;
                    backoffMs = Math.min(60_000L, backoffMs * 2L);
                }
            }
        }

        private boolean sleepQuiet(long ms) {
            try {
                Thread.sleep(ms);
                return !stopFlag.get();
            } catch (InterruptedException ignored) {
                return false;
            }
        }
    }
}

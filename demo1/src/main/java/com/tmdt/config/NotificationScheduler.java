package com.tmdt.config;

import com.tmdt.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Bộ xử lý lịch gửi thông báo phía server.
 *
 * Chỉ những thông báo có status = 'SCHEDULED' và scheduled_at <= NOW() trong
 * bảng notifications mới được gửi. Không dùng JavaScript/localStorage để giả
 * lập việc gửi theo lịch.
 */
public final class NotificationScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(NotificationScheduler.class);
    private static ScheduledExecutorService executor;

    private NotificationScheduler() {
    }

    public static synchronized void start() {
        if (executor != null) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "notification-scheduler");
            t.setDaemon(true);
            return t;
        });
        executor.scheduleWithFixedDelay(() -> {
            try {
                new NotificationService().dispatchDue();
            } catch (Exception e) {
                LOG.error("Notification scheduler tick failed", e);
            }
        }, 30, 60, TimeUnit.SECONDS);
        LOG.info("Notification scheduler started (every 60s)");
    }

    public static synchronized void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
            LOG.info("Notification scheduler stopped");
        }
    }
}

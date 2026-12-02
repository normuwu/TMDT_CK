package com.tmdt.config;

import com.tmdt.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Hủy đơn thanh toán trực tuyến quá hạn và hoàn kho.
 *
 * VNPay đặt vnp_ExpireDate = 15 phút sau khi tạo URL, nên đơn ONLINE còn PENDING
 * quá 15 phút được coi là khách không quay lại thanh toán. Mỗi đơn được hủy trong
 * một transaction riêng (xem OrderService.expireUnpaidOnlineOrders).
 *
 * Vòng đời thread do AppContextListener quản lý (start/stop), giống
 * NotificationScheduler — không tạo thread không được dọn khi redeploy.
 */
public final class OrderExpiryScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(OrderExpiryScheduler.class);

    /**
     * VNPay hết hạn thanh toán sau 15 phút (vnp_ExpireDate), nhưng chờ thêm 5 phút
     * để callback/redirect về kịp trước khi hủy đơn — tránh trường hợp khách vừa
     * thanh toán xong mà đơn đã bị hệ thống hủy.
     */
    private static final int EXPIRE_MINUTES = 20;
    private static final long INITIAL_DELAY_SECONDS = 120;
    private static final long PERIOD_SECONDS = 300;

    private static ScheduledExecutorService executor;

    private OrderExpiryScheduler() {
    }

    public static synchronized void start() {
        if (executor != null) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "order-expiry-scheduler");
            t.setDaemon(true);
            return t;
        });
        executor.scheduleWithFixedDelay(() -> {
            try {
                new OrderService().expireUnpaidOnlineOrders(EXPIRE_MINUTES);
            } catch (Exception e) {
                LOG.error("Order expiry scheduler tick failed", e);
            }
        }, INITIAL_DELAY_SECONDS, PERIOD_SECONDS, TimeUnit.SECONDS);
        LOG.info("Order expiry scheduler started (every {}s, cancel unpaid after {} minutes)",
                PERIOD_SECONDS, EXPIRE_MINUTES);
    }

    public static synchronized void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
            LOG.info("Order expiry scheduler stopped");
        }
    }
}

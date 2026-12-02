package com.tmdt.config;

import com.tmdt.util.DBConnection;
import com.tmdt.util.EmailUtil;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Khởi động bộ lập lịch thông báo và đóng tài nguyên (HikariCP, mail executor,
 * scheduler) khi ứng dụng dừng (Tomcat shutdown / redeploy) để không rò rỉ
 * thread hoặc connection.
 */
@WebListener
public class AppContextListener implements ServletContextListener {

    private static final Logger LOG = LoggerFactory.getLogger(AppContextListener.class);

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        NotificationScheduler.start();
        OrderExpiryScheduler.start();
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        NotificationScheduler.stop();
        OrderExpiryScheduler.stop();
        EmailUtil.shutdown();
        DBConnection.close();
        LOG.info("Application resources closed (scheduler, mail executor, HikariCP)");
    }
}

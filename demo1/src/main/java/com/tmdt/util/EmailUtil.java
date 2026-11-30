package com.tmdt.util;

import com.tmdt.config.MailConfig;
import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Sends auth emails asynchronously (1 thread) so mail failures never block
 * or break registration / reset flows. When mail.enabled=false the links are
 * ONLY logged, prefixed with "DEV ONLY" — never send real SMTP in dev mode.
 * Call shutdown() from the ServletContextListener.
 */
public final class EmailUtil {

    private static final Logger LOG = LoggerFactory.getLogger(EmailUtil.class);

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "mail-sender");
        t.setDaemon(true);
        return t;
    });

    private EmailUtil() {
    }

    /** EMAIL_VERIFICATION: link valid 24h. */
    public static void sendVerificationEmail(String toEmail, String fullName, String verifyLink) {
        sendAsync("Xác minh email PrintKraft", toEmail, verifyLink, verificationModel(fullName));
    }

    /**
     * Gửi email xác minh ĐỒNG BỘ và trả về kết quả thật, để trang đăng ký
     * không báo "đã gửi email" khi SMTP thất bại.
     *
     * @return true nếu SMTP đã nhận gửi thành công, false nếu mail bị tắt
     *         hoặc gửi lỗi (người dùng có thể dùng chức năng gửi lại).
     */
    public static boolean sendVerificationEmailNow(String toEmail, String fullName,
                                                   String verifyLink) {
        try {
            MailConfig cfg = MailConfig.get();
            if (!cfg.mailEnabled) {
                LOG.warn("DEV ONLY - Mail disabled. Email verification NOT sent to {}", toEmail);
                return false;
            }
            send("Xác minh email PrintKraft", toEmail, verifyLink,
                    verificationModel(fullName), cfg);
            LOG.info("Verification mail sent to {}", toEmail);
            return true;
        } catch (Exception e) {
            LOG.error("Failed to send verification mail to {}", toEmail, e);
            return false;
        }
    }

    private static Map<String, String> verificationModel(String fullName) {
        Map<String, String> model = new LinkedHashMap<>();
        model.put("title", "Xác minh email PrintKraft");
        model.put("heading", "Xác minh email của bạn");
        model.put("intro", "Chào " + escape(fullName) + ", hãy xác minh email để kích hoạt tài khoản PrintKraft.");
        model.put("ctaText", "Xác minh ngay");
        model.put("expiry", "Liên kết có hiệu lực trong <b>24 giờ</b>. Nếu hết hạn, hãy đăng nhập và yêu cầu gửi lại email xác minh.");
        return model;
    }

    /** PASSWORD_RESET: link valid 30 minutes (matches the UI copy). */
    public static void sendPasswordResetEmail(String toEmail, String fullName, String resetLink) {
        Map<String, String> model = new LinkedHashMap<>();
        model.put("title", "Đặt lại mật khẩu PrintKraft");
        model.put("heading", "Đặt lại mật khẩu của bạn");
        model.put("intro", "Chào " + escape(fullName) + ", chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản này.");
        model.put("ctaText", "Đặt lại mật khẩu");
        model.put("expiry", "Liên kết có hiệu lực trong <b>30 phút</b>. Nếu bạn không yêu cầu, hãy bỏ qua email này.");
        sendAsync("Đặt lại mật khẩu PrintKraft", toEmail, resetLink, model);
    }

    /**
     * Gửi email thông báo (do ADMIN soạn) bất đồng bộ và báo lại kết quả THẬT
     * qua callback: SENT (SMTP thành công), FAILED, hoặc SKIPPED (SMTP chưa bật).
     * Nhờ vậy giao diện không bao giờ hiển thị "đã gửi email" khi email chưa đi.
     */
    public static void sendNotificationEmail(String toEmail, String fullName, String subject,
                                             String message, Consumer<String> onResult) {
        EXECUTOR.execute(() -> {
            String result;
            try {
                MailConfig cfg = MailConfig.get();
                if (!cfg.mailEnabled) {
                    LOG.warn("DEV ONLY - Mail disabled. Notification '{}' NOT emailed to {}", subject, toEmail);
                    result = "SKIPPED";
                } else {
                    String html = "<div style=\"font-family:Arial,sans-serif;max-width:560px;margin:0 auto\">"
                            + "<h2 style=\"color:#1E2430\">" + escape(subject) + "</h2>"
                            + "<p style=\"color:#333\">Chào " + escape(fullName) + ",</p>"
                            + "<p style=\"color:#333;line-height:1.6\">"
                            + escape(message).replace("\n", "<br>") + "</p>"
                            + "<p style=\"color:#666;font-size:13px\">"
                            + "<a href=\"" + escape(cfg.baseUrl) + "\">Mở PrintKraft</a></p>"
                            + "<p style=\"color:#999;font-size:12px\">PrintKraft — " + escape(cfg.fromName) + "</p>"
                            + "</div>";
                    sendHtml(cfg, toEmail, subject, message, html);
                    LOG.info("Notification mail sent: '{}' to {}", subject, toEmail);
                    result = "SENT";
                }
            } catch (Exception e) {
                LOG.error("Failed to send notification mail '{}' to {}", subject, toEmail, e);
                result = "FAILED";
            }
            if (onResult != null) {
                try {
                    onResult.accept(result);
                } catch (Exception ignored) {
                    // Callback chỉ cập nhật DB; lỗi ở đây không được làm hỏng luồng gửi.
                }
            }
        });
    }

    private static void sendHtml(MailConfig cfg, String toEmail, String subject,
                                 String text, String html) throws MessagingException {
        Properties props = new Properties();
        props.put("mail.smtp.host", cfg.smtpHost);
        props.put("mail.smtp.port", cfg.smtpPort);
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");

        Session session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(cfg.smtpUsername, cfg.smtpPassword);
            }
        });

        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(cfg.fromAddress, false));
        message.setRecipient(Message.RecipientType.TO, new InternetAddress(toEmail, false));
        message.setSubject(subject, "UTF-8");

        MimeBodyPart textPart = new MimeBodyPart();
        textPart.setText(text, "UTF-8");
        MimeBodyPart htmlPart = new MimeBodyPart();
        htmlPart.setContent(html, "text/html; charset=UTF-8");

        Multipart multipart = new MimeMultipart("alternative");
        multipart.addBodyPart(textPart);
        multipart.addBodyPart(htmlPart);
        message.setContent(multipart);
        Transport.send(message);
    }

    private static void sendAsync(String subject, String toEmail, String link, Map<String, String> model) {
        EXECUTOR.execute(() -> {
            try {
                MailConfig cfg = MailConfig.get();
                if (!cfg.mailEnabled) {
                    // The ONLY place allowed to log token-bearing links. Tagged DEV ONLY.
                    LOG.warn("DEV ONLY - Mail disabled. {} | to: {} | link: {}", subject, toEmail, link);
                    return;
                }
                send(subject, toEmail, link, model, cfg);
                LOG.info("Mail sent: '{}' to {}", subject, toEmail);
            } catch (Exception e) {
                // Registration/reset must not fail because of mail problems.
                LOG.error("Failed to send mail '{}' to {}", subject, toEmail, e);
            }
        });
    }

    private static void send(String subject, String toEmail, String link, Map<String, String> model, MailConfig cfg)
            throws MessagingException {
        Properties props = new Properties();
        props.put("mail.smtp.host", cfg.smtpHost);
        props.put("mail.smtp.port", cfg.smtpPort);
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");

        Session session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(cfg.smtpUsername, cfg.smtpPassword);
            }
        });

        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(cfg.fromAddress, false));
        message.setRecipient(Message.RecipientType.TO, new InternetAddress(toEmail, false));
        message.setSubject(subject, "UTF-8");

        String text = model.get("intro") + "\n\n" + link + "\n\nLiên kết có thời hạn như mô tả trong email HTML.";
        String html = buildHtml(model, link, cfg);

        MimeBodyPart textPart = new MimeBodyPart();
        textPart.setText(text, "UTF-8");
        MimeBodyPart htmlPart = new MimeBodyPart();
        htmlPart.setContent(html, "text/html; charset=UTF-8");

        Multipart multipart = new MimeMultipart("alternative");
        multipart.addBodyPart(textPart);
        multipart.addBodyPart(htmlPart);
        message.setContent(multipart);
        Transport.send(message);
    }

    private static String buildHtml(Map<String, String> model, String link, MailConfig cfg) {
        return "<div style=\"font-family:Arial,sans-serif;max-width:520px;margin:0 auto\">"
                + "<h2 style=\"color:#111\">" + model.get("heading") + "</h2>"
                + "<p style=\"color:#333\">" + model.get("intro") + "</p>"
                + "<p><a href=\"" + link + "\" style=\"display:inline-block;background:#111;color:#fff;"
                + "padding:12px 24px;border-radius:8px;text-decoration:none\">" + model.get("ctaText") + "</a></p>"
                + "<p style=\"color:#666;font-size:13px\">" + link.replace("&", "&amp;") + "</p>"
                + "<p style=\"color:#666;font-size:13px\">" + model.get("expiry") + "</p>"
                + "<p style=\"color:#999;font-size:12px\">PrintKraft — " + cfg.fromName + "</p>"
                + "</div>";
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** Graceful stop; called from AppContextListener.contextDestroyed. */
    public static void shutdown() {
        EXECUTOR.shutdown();
        try {
            EXECUTOR.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

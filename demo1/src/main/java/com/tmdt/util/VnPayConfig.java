package com.tmdt.util;

import jakarta.servlet.http.HttpServletRequest;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Cấu hình và tiện ích ký số HMAC-SHA512 cho cổng thanh toán VNPay (v2.1.0).
 *
 * KHÔNG có khóa bí mật nào trong source. Thứ tự ưu tiên cấu hình:
 *   1. Environment variables: VNP_TMN_CODE, VNP_HASH_SECRET, VNP_PAY_URL
 *   2. System properties    : vnp.tmnCode, vnp.hashSecret, vnp.payUrl
 *   3. File ngoài source     : đường dẫn trong VNP_CONFIG_FILE / -Dvnp.configFile
 *   4. File trên classpath   : vnpay.properties (không commit — xem .gitignore)
 *
 * Thiếu TMN Code hoặc Hash Secret thì isConfigured() = false và
 * buildPaymentUrl ném IllegalStateException với thông báo cấu hình rõ ràng.
 * Không log giá trị khóa.
 */
public final class VnPayConfig {

    /** URL sandbox công khai, chỉ dùng khi không cấu hình vnp.payUrl. */
    private static final String DEFAULT_PAY_URL =
            "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";

    public static final String VNP_VERSION = "2.1.0";
    public static final String VNP_COMMAND = "pay";
    public static final String VNP_ORDER_TYPE = "other";

    private static final String TMN_CODE;
    private static final String HASH_SECRET;
    private static final String PAY_URL;

    private static final DateTimeFormatter VNP_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    static {
        Properties props = loadProperties();
        TMN_CODE = firstNonBlank(
                System.getenv("VNP_TMN_CODE"),
                System.getProperty("vnp.tmnCode"),
                props.getProperty("vnp.tmnCode"));
        HASH_SECRET = firstNonBlank(
                System.getenv("VNP_HASH_SECRET"),
                System.getProperty("vnp.hashSecret"),
                props.getProperty("vnp.hashSecret"));
        PAY_URL = firstNonBlank(
                System.getenv("VNP_PAY_URL"),
                System.getProperty("vnp.payUrl"),
                props.getProperty("vnp.payUrl"),
                DEFAULT_PAY_URL);
    }

    private VnPayConfig() {
    }

    /** Đã có đủ TMN Code + Hash Secret để ký giao dịch hay chưa. */
    public static boolean isConfigured() {
        return TMN_CODE != null && HASH_SECRET != null;
    }

    /**
     * Tạo URL chuyển hướng sang cổng thanh toán VNPay Sandbox.
     *
     * @param request   HttpServletRequest để lấy IP và tạo ReturnUrl động theo contextPath
     * @param txnRef    Mã tham chiếu giao dịch duy nhất (chứa danh sách orderId)
     * @param amountVnd Số tiền thanh toán (VNĐ) — VNPay quy định nhân 100
     * @param orderInfo Nội dung thanh toán (không dấu)
     * @throws IllegalStateException khi chưa cấu hình TMN Code / Hash Secret
     * @throws IllegalArgumentException khi số tiền không dương
     */
    public static String buildPaymentUrl(HttpServletRequest request, String txnRef,
                                         long amountVnd, String orderInfo) {
        requireUsable(amountVnd);
        return buildPaymentUrl(request, txnRef, amountVnd, orderInfo, buildReturnUrl(request));
    }

    /**
     * Như trên nhưng cho phép chỉ định returnUrl (ví dụ đơn in 3D dùng servlet riêng).
     * ReturnUrl phải được đưa vào chuỗi ký TRƯỚC khi băm — không sửa URL sau khi ký.
     */
    public static String buildPaymentUrl(HttpServletRequest request, String txnRef,
                                         long amountVnd, String orderInfo, String returnUrl) {
        requireUsable(amountVnd);

        Map<String, String> vnpParams = new HashMap<>();
        vnpParams.put("vnp_Version", VNP_VERSION);
        vnpParams.put("vnp_Command", VNP_COMMAND);
        vnpParams.put("vnp_TmnCode", TMN_CODE);
        vnpParams.put("vnp_Amount", String.valueOf(amountVnd * 100L));
        vnpParams.put("vnp_CurrCode", "VND");
        vnpParams.put("vnp_TxnRef", txnRef);
        vnpParams.put("vnp_OrderInfo", orderInfo);
        vnpParams.put("vnp_OrderType", VNP_ORDER_TYPE);
        vnpParams.put("vnp_Locale", "vn");
        vnpParams.put("vnp_ReturnUrl",
                (returnUrl == null || returnUrl.isBlank()) ? buildReturnUrl(request) : returnUrl);
        vnpParams.put("vnp_IpAddr", getClientIp(request));

        LocalDateTime now = LocalDateTime.now(VN_ZONE);
        vnpParams.put("vnp_CreateDate", now.format(VNP_TIME_FMT));
        vnpParams.put("vnp_ExpireDate", now.plusMinutes(15).format(VNP_TIME_FMT));

        List<String> fieldNames = new ArrayList<>(vnpParams.keySet());
        Collections.sort(fieldNames);

        StringBuilder hashData = new StringBuilder();
        StringBuilder query = new StringBuilder();

        Iterator<String> itr = fieldNames.iterator();
        while (itr.hasNext()) {
            String fieldName = itr.next();
            String fieldValue = vnpParams.get(fieldName);
            if (fieldValue != null && !fieldValue.isEmpty()) {
                String encodedName = URLEncoder.encode(fieldName, StandardCharsets.US_ASCII);
                String encodedValue = URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII);

                hashData.append(fieldName).append('=').append(encodedValue);
                query.append(encodedName).append('=').append(encodedValue);

                if (itr.hasNext()) {
                    hashData.append('&');
                    query.append('&');
                }
            }
        }

        String vnpSecureHash = hmacSHA512(HASH_SECRET, hashData.toString());
        query.append("&vnp_SecureHash=").append(vnpSecureHash);
        return PAY_URL + "?" + query;
    }

    /**
     * Kiểm tra tính toàn vẹn chữ ký vnp_SecureHash khi VNPay redirect về.
     * So sánh bằng MessageDigest.isEqual (constant-time), không dùng equals chuỗi.
     */
    public static boolean verifyReturn(HttpServletRequest request) {
        if (!isConfigured()) {
            return false;
        }
        String receivedHash = request.getParameter("vnp_SecureHash");
        if (receivedHash == null || receivedHash.isBlank()) {
            return false;
        }
        String normalizedHash = receivedHash.trim().toLowerCase();
        if (normalizedHash.length() != 128 || !normalizedHash.matches("[0-9a-f]{128}")) {
            return false;
        }

        Map<String, String> fields = new HashMap<>();
        Enumeration<String> params = request.getParameterNames();
        while (params.hasMoreElements()) {
            String paramName = params.nextElement();
            if ("vnp_SecureHash".equals(paramName) || "vnp_SecureHashType".equals(paramName)) {
                continue;
            }
            if (paramName != null && paramName.startsWith("vnp_")) {
                String paramValue = request.getParameter(paramName);
                if (paramValue != null && !paramValue.isEmpty()) {
                    fields.put(paramName, URLEncoder.encode(paramValue, StandardCharsets.US_ASCII));
                }
            }
        }

        List<String> fieldNames = new ArrayList<>(fields.keySet());
        Collections.sort(fieldNames);

        StringBuilder hashData = new StringBuilder();
        for (int i = 0; i < fieldNames.size(); i++) {
            String key = fieldNames.get(i);
            String val = fields.get(key);
            if (val != null && !val.isEmpty()) {
                if (hashData.length() > 0) {
                    hashData.append('&');
                }
                hashData.append(key).append('=').append(val);
            }
        }

        String calculatedHash = hmacSHA512(HASH_SECRET, hashData.toString());
        return MessageDigest.isEqual(
                calculatedHash.getBytes(StandardCharsets.US_ASCII),
                normalizedHash.getBytes(StandardCharsets.US_ASCII));
    }

    /** Chặn sớm khi thiếu cấu hình hoặc số tiền không hợp lệ (trước khi dựng URL). */
    private static void requireUsable(long amountVnd) {
        if (!isConfigured()) {
            throw new IllegalStateException(
                    "Cổng thanh toán VNPay chưa được cấu hình (thiếu VNP_TMN_CODE hoặc "
                            + "VNP_HASH_SECRET). Vui lòng liên hệ quản trị viên.");
        }
        if (amountVnd <= 0) {
            throw new IllegalArgumentException("Số tiền thanh toán VNPay phải lớn hơn 0.");
        }
    }

    public static String hmacSHA512(String key, String data) {
        try {
            if (key == null || data == null) return "";
            Mac hmac512 = Mac.getInstance("HmacSHA512");
            SecretKeySpec secretKey = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512");
            hmac512.init(secretKey);
            byte[] result = hmac512.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(2 * result.length);
            for (byte b : result) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static Properties loadProperties() {
        Properties props = new Properties();

        String external = firstNonBlank(
                System.getenv("VNP_CONFIG_FILE"),
                System.getProperty("vnp.configFile"));
        if (external != null) {
            Path path = Path.of(external);
            if (Files.isReadable(path)) {
                try (InputStream in = Files.newInputStream(path)) {
                    props.load(in);
                } catch (Exception e) {
                    throw new IllegalStateException(
                            "Không đọc được file cấu hình VNPay: " + path, e);
                }
            }
        }

        try (InputStream in = VnPayConfig.class.getClassLoader()
                .getResourceAsStream("vnpay.properties")) {
            if (in != null) {
                Properties classpathProps = new Properties();
                classpathProps.load(in);
                for (String name : classpathProps.stringPropertyNames()) {
                    props.putIfAbsent(name, classpathProps.getProperty(name));
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Không đọc được vnpay.properties trên classpath", e);
        }
        return props;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private static String buildReturnUrl(HttpServletRequest request) {
        String scheme = request.getScheme();
        String serverName = request.getServerName();
        int serverPort = request.getServerPort();
        String contextPath = request.getContextPath();

        StringBuilder url = new StringBuilder();
        url.append(scheme).append("://").append(serverName);
        if (("http".equalsIgnoreCase(scheme) && serverPort != 80)
                || ("https".equalsIgnoreCase(scheme) && serverPort != 443)) {
            url.append(':').append(serverPort);
        }
        url.append(contextPath).append(Views.VNPAY_RETURN_URL);
        return url.toString();
    }

    private static String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isBlank()) {
            ip = ip.split(",")[0].trim();
        } else {
            ip = request.getRemoteAddr();
        }
        if (ip == null || ip.isBlank() || "0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip)) {
            return "127.0.0.1";
        }
        return ip;
    }
}
<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <title>Thông báo — PrintKraft</title>
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link href="https://fonts.googleapis.com/css2?family=Space+Grotesk:wght@400;500;600;700&family=IBM+Plex+Sans:wght@400;500;600&display=swap" rel="stylesheet">
    <link rel="stylesheet" href="${ctx}/assets/css/site.css">
    <style>
        .page-wrap{max-width:980px;margin:0 auto;padding:26px 28px 64px;min-height:60vh;}
        .head{display:flex;justify-content:space-between;align-items:flex-start;gap:16px;flex-wrap:wrap;margin-bottom:18px;}
        .head h1{font-size:30px;margin:0;font-family:'Space Grotesk';}
        .head .sub{color:var(--ink-soft);font-size:14px;margin-top:6px;}
        .alerts{margin-bottom:14px;}
        .alert{padding:11px 16px;border-radius:10px;font-size:13.5px;margin-bottom:8px;}
        .alert.ok{background:#E9F9F2;color:#0B6B4F;border:1px solid #B7EBD9;}
        .alert.err{background:#FFF0F0;color:#B02A2A;border:1px solid #FFC9C9;}
        .notif-list{display:flex;flex-direction:column;gap:10px;}
        .notif{background:var(--surface);border:1px solid var(--line);border-radius:12px;padding:14px 16px;display:flex;gap:12px;align-items:flex-start;}
        .notif.unread{border-left:4px solid var(--violet);background:#FBF9FF;}
        .notif-ic{width:38px;height:38px;border-radius:50%;background:#EFEBFF;color:var(--violet);display:flex;align-items:center;justify-content:center;flex-shrink:0;font-size:16px;}
        .notif-body{flex:1;min-width:0;}
        .notif-title{font-size:14.5px;font-weight:700;margin-bottom:3px;}
        .notif-meta{font-size:11.5px;color:var(--ink-soft);margin-bottom:6px;}
        .notif-msg{font-size:13.5px;color:var(--ink);line-height:1.55;white-space:pre-line;}
        .notif-actions{display:flex;gap:8px;flex-wrap:wrap;margin-top:8px;align-items:center;}
        .btn-xs{padding:6px 11px;font-size:12px;border-radius:8px;}
        .pill{font-size:10.5px;font-weight:700;text-transform:uppercase;letter-spacing:.04em;padding:3px 8px;border-radius:999px;background:#EFEBFF;color:var(--violet);}
        .pill.warn{background:#FFF4E0;color:#9A6200;}
        .empty-state{background:var(--surface);border:1px dashed var(--line-strong);border-radius:12px;padding:44px 20px;text-align:center;color:var(--ink-soft);}
        .empty-state h3{color:var(--ink);margin:8px 0 6px;}
    </style>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="active" value="donhang"/>
</jsp:include>

<main>
<div class="page-wrap">
    <div class="head">
        <div>
            <h1>Thông báo</h1>
            <div class="sub">
                <b>${unreadCount}</b> thông báo chưa đọc · cập nhật từ hệ thống và đơn in 3D của bạn
            </div>
        </div>
        <div style="display:flex;gap:8px;flex-wrap:wrap;">
            <a class="btn-secondary" style="padding:9px 14px;font-size:13px;" href="${ctx}/KhachHang/don-hang-3d">Đơn in 3D</a>
            <form method="post" action="${ctx}/KhachHang/thong-bao">
                <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                <input type="hidden" name="action" value="read-all">
                <button type="submit" class="btn-primary" style="padding:9px 14px;font-size:13px;">Đánh dấu tất cả đã đọc</button>
            </form>
        </div>
    </div>

    <c:if test="${not empty success or not empty error}">
        <div class="alerts">
            <c:if test="${not empty success}"><div class="alert ok"><c:out value="${success}"/></div></c:if>
            <c:if test="${not empty error}"><div class="alert err"><c:out value="${error}"/></div></c:if>
        </div>
    </c:if>

    <c:choose>
        <c:when test="${empty notifications}">
            <div class="empty-state">
                <div style="font-size:32px;">🔔</div>
                <h3>Chưa có thông báo</h3>
                <p>Thông báo về báo giá, thanh toán và tiến độ đơn in 3D sẽ xuất hiện tại đây.</p>
            </div>
        </c:when>
        <c:otherwise>
            <div class="notif-list">
                <c:forEach items="${notifications}" var="n">
                    <article class="notif ${n.read ? '' : 'unread'}">
                        <div class="notif-ic">${n.source eq 'ORDER' ? '🖨' : '📣'}</div>
                        <div class="notif-body">
                            <div class="notif-title"><c:out value="${n.title}"/></div>
                            <div class="notif-meta">
                                <c:out value="${n.createdAt}"/>
                                · ${n.source eq 'ORDER' ? 'Đơn in 3D' : 'Hệ thống'}
                                <c:if test="${n.level eq 'WARNING'}"><span class="pill warn">Cảnh báo</span></c:if>
                                <c:if test="${n.level eq 'URGENT'}"><span class="pill warn">Khẩn cấp</span></c:if>
                            </div>
                            <div class="notif-msg"><c:out value="${n.message}"/></div>
                            <div class="notif-actions">
                                <c:if test="${n.source eq 'ORDER'}">
                                    <a class="btn-primary btn-xs" href="${ctx}/KhachHang/chi-tiet-don-hang-3d?id=${n.orderId}">Xem đơn hàng</a>
                                </c:if>
                                <c:if test="${not n.read}">
                                    <form method="post" action="${ctx}/KhachHang/thong-bao">
                                        <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                                        <input type="hidden" name="action" value="read">
                                        <input type="hidden" name="id" value="${n.id}">
                                        <input type="hidden" name="source" value="${n.source}">
                                        <button type="submit" class="btn-secondary btn-xs">Đánh dấu đã đọc</button>
                                    </form>
                                </c:if>
                                <c:if test="${n.read}">
                                    <span class="pill">Đã đọc</span>
                                </c:if>
                            </div>
                        </div>
                    </article>
                </c:forEach>
            </div>
        </c:otherwise>
    </c:choose>
</div>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
<script src="${ctx}/assets/js/site.js"></script>
</body>
</html>

<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<c:set var="listUrl" value="${ctx}/KhachHang/nha-cung-cap"/>
<c:set var="shopUrl" value="${ctx}/KhachHang/gian-hang"/>
<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Nhà cung cấp — PrintKraft</title>
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link href="https://fonts.googleapis.com/css2?family=Space+Grotesk:wght@400;500;600;700&family=IBM+Plex+Sans:wght@400;500;600&display=swap" rel="stylesheet">
    <link rel="stylesheet" href="${ctx}/assets/css/site.css">
    <style>
        .sup-wrap{max-width:1280px;margin:0 auto;padding:44px 32px 70px}
        .sup-head{display:flex;justify-content:space-between;align-items:flex-end;gap:24px;flex-wrap:wrap;margin-bottom:26px}
        .sup-head h1{font-size:34px}
        .sup-head p{color:var(--ink-soft);font-size:14.5px;margin-top:8px;max-width:60ch}
        .sup-tools{display:flex;gap:12px;flex-wrap:wrap;margin-bottom:26px}
        .sup-search{flex:1;min-width:260px;display:flex;align-items:center;gap:10px;background:var(--surface);
            border:1.5px solid var(--line-strong);border-radius:999px;padding:0 18px;box-shadow:var(--shadow-xs)}
        .sup-search:focus-within{border-color:var(--violet);box-shadow:0 0 0 4px rgba(108,92,231,.13)}
        .sup-search input{border:none;outline:none;background:transparent;padding:13px 0;flex:1;font-size:14px;min-width:0}
        .sup-search button{background:var(--grad-primary);color:#fff;border-radius:999px;padding:9px 20px;font-weight:600;font-size:13.5px}
        .sup-filter{display:flex;align-items:center;gap:8px;background:var(--surface);border:1.5px solid var(--line-strong);
            border-radius:999px;padding:0 16px;font-size:13.5px}
        .sup-filter select{border:none;outline:none;background:transparent;padding:12px 0;font-size:13.5px;font-weight:600}
        .sup-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:22px}
        .sup-card{background:var(--surface);border:1px solid var(--line);border-radius:var(--r-lg);padding:22px;
            box-shadow:var(--shadow-xs);display:flex;flex-direction:column;gap:14px;transition:.2s}
        .sup-card:hover{transform:translateY(-4px);box-shadow:var(--shadow-md)}
        .sup-top{display:flex;gap:14px;align-items:center}
        .sup-logo{width:54px;height:54px;border-radius:15px;display:flex;align-items:center;justify-content:center;
            font-family:'Space Grotesk';font-weight:700;color:#fff;font-size:17px;flex-shrink:0;overflow:hidden;
            background:var(--grad-primary);box-shadow:var(--shadow-sm)}
        .sup-logo img{width:100%;height:100%;object-fit:cover}
        .sup-top h3{font-size:16px;line-height:1.3}
        .sup-loc{font-size:12.5px;color:var(--ink-soft);margin-top:3px}
        .sup-desc{font-size:13px;color:var(--ink-soft);display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}
        .sup-pills{display:flex;gap:6px;flex-wrap:wrap}
        .pill{font-size:11.5px;font-weight:600;padding:3px 10px;border-radius:999px;background:#F2EFFF;color:var(--violet)}
        .sup-stat{display:flex;justify-content:space-between;gap:10px;border-top:1px dashed var(--line);padding-top:12px;
            font-size:12.5px;color:var(--ink-soft)}
        .sup-stat b{color:var(--ink);font-family:'Space Grotesk'}
        .sup-stat .star{color:var(--amber)}
        .sup-actions{display:flex;gap:9px;margin-top:auto}
        .sup-actions .btn-primary{flex:1;text-align:center}
        .empty{grid-column:1/-1;text-align:center;padding:60px 20px;background:var(--surface);
            border:1.5px dashed var(--line-strong);border-radius:var(--r-lg);color:var(--ink-soft)}
        .empty strong{display:block;color:var(--ink);font-size:17px;margin-bottom:6px;font-family:'Space Grotesk'}
        .alert-error{background:#FFECEC;color:#C0392B;border-radius:var(--r-sm);padding:12px 16px;font-size:13.5px;margin-bottom:18px}
        .pager{display:flex;justify-content:center;align-items:center;gap:6px;margin:34px 0 10px;flex-wrap:wrap}
        .pager a,.pager span{min-width:40px;height:40px;padding:0 12px;border-radius:12px;display:flex;align-items:center;
            justify-content:center;font-size:14px;font-weight:600;border:1.5px solid var(--line-strong);
            background:var(--surface);color:var(--ink-soft)}
        .pager a:hover{border-color:var(--violet);color:var(--violet)}
        .pager .cur{background:var(--grad-primary);color:#fff;border-color:transparent}
        @media (max-width:1080px){.sup-grid{grid-template-columns:repeat(2,1fr)}}
        @media (max-width:640px){
            .sup-wrap{padding:30px 18px 60px}
            .sup-grid{grid-template-columns:1fr}
            .sup-head h1{font-size:27px}
        }
    </style>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="active" value="nhacungcap"/>
</jsp:include>

<main class="sup-wrap">
    <div class="sup-head">
        <div>
            <h1>Nhà cung cấp &amp; xưởng in</h1>
            <p>Các xưởng in 3D đang hoạt động trên PrintKraft. Tìm theo tên, địa chỉ hoặc vật liệu in.</p>
        </div>
        <a class="btn-secondary" href="${ctx}/KhachHang/san-pham">Xem tất cả sản phẩm →</a>
    </div>

    <c:if test="${not empty error}">
        <div class="alert-error" role="alert"><c:out value="${error}"/></div>
    </c:if>

    <form method="get" action="${listUrl}" class="sup-tools">
        <div class="sup-search">
            <span style="font-size:16px;">🔍</span>
            <input type="search" name="q" maxlength="100" aria-label="Tìm nhà cung cấp"
                   placeholder="Tìm theo tên xưởng hoặc địa chỉ..." value="<c:out value='${keyword}'/>">
            <button type="submit">Tìm</button>
        </div>
        <label class="sup-filter">
            Vật liệu
            <select name="material" onchange="this.form.submit()">
                <option value="">Tất cả</option>
                <c:forEach var="m" items="${materials}">
                    <option value="${m.id}" ${materialId == m.id ? 'selected' : ''}><c:out value="${m.name}"/></option>
                </c:forEach>
            </select>
        </label>
        <c:if test="${not empty keyword or materialId != null}">
            <a class="btn-secondary" href="${listUrl}">Xóa lọc</a>
        </c:if>
    </form>

    <div class="sup-grid">
        <c:choose>
            <c:when test="${empty result.items}">
                <div class="empty">
                    <strong>Không tìm thấy nhà cung cấp phù hợp</strong>
                    <c:choose>
                        <c:when test="${not empty keyword or materialId != null}">
                            Thử từ khóa khác hoặc bỏ bộ lọc vật liệu.
                            <div style="margin-top:16px"><a class="btn-primary" href="${listUrl}">Xóa bộ lọc</a></div>
                        </c:when>
                        <c:otherwise>Chưa có nhà cung cấp nào đang hoạt động.</c:otherwise>
                    </c:choose>
                </div>
            </c:when>
            <c:otherwise>
                <c:forEach var="s" items="${result.items}">
                    <article class="sup-card">
                        <div class="sup-top">
                            <div class="sup-logo">
                                <c:choose>
                                    <c:when test="${empty s.logoUrl}"><c:out value="${s.initials}"/></c:when>
                                    <c:when test="${fn:startsWith(s.logoUrl, 'http')}">
                                        <img src="<c:out value='${s.logoUrl}'/>" alt="<c:out value='${s.shopName}'/>" loading="lazy">
                                    </c:when>
                                    <c:when test="${fn:startsWith(s.logoUrl, '/')}">
                                        <img src="${ctx}<c:out value='${s.logoUrl}'/>" alt="<c:out value='${s.shopName}'/>" loading="lazy">
                                    </c:when>
                                    <c:otherwise>
                                        <img src="${ctx}/<c:out value='${s.logoUrl}'/>" alt="<c:out value='${s.shopName}'/>" loading="lazy">
                                    </c:otherwise>
                                </c:choose>
                            </div>
                            <div>
                                <h3><c:out value="${s.shopName}"/></h3>
                                <div class="sup-loc">
                                    📍 <c:out value="${empty s.address ? 'Đang cập nhật' : s.address}"/>
                                </div>
                            </div>
                        </div>

                        <c:if test="${not empty s.description}">
                            <p class="sup-desc"><c:out value="${s.description}"/></p>
                        </c:if>

                        <c:if test="${not empty s.materialNames}">
                            <div class="sup-pills">
                                <c:forEach var="m" items="${s.materialNames}" varStatus="vs" end="3">
                                    <span class="pill"><c:out value="${m}"/></span>
                                </c:forEach>
                                <c:if test="${fn:length(s.materialNames) > 4}">
                                    <span class="pill">+${fn:length(s.materialNames) - 4}</span>
                                </c:if>
                            </div>
                        </c:if>

                        <div class="sup-stat">
                            <span>
                                <c:choose>
                                    <c:when test="${s.reviewCount > 0}">
                                        <span class="star">★ <fmt:formatNumber value="${s.avgRating}" pattern="0.0"/></span>
                                        (${s.reviewCount})
                                    </c:when>
                                    <c:otherwise>Chưa có đánh giá</c:otherwise>
                                </c:choose>
                            </span>
                            <span><b>${s.productCount}</b> sản phẩm</span>
                        </div>

                        <div class="sup-actions">
                            <a class="btn-primary" href="${shopUrl}?id=${s.supplierId}">Xem gian hàng</a>
                            <a class="btn-secondary" href="${ctx}/KhachHang/san-pham?supplier=${s.supplierId}">Sản phẩm</a>
                        </div>
                    </article>
                </c:forEach>
            </c:otherwise>
        </c:choose>
    </div>

    <c:if test="${result.totalPages > 1}">
        <nav class="pager" aria-label="Phân trang nhà cung cấp">
            <c:url var="prevUrl" value="${listUrl}">
                <c:param name="q" value="${keyword}"/>
                <c:if test="${materialId != null}"><c:param name="material" value="${materialId}"/></c:if>
                <c:param name="page" value="${result.page - 1}"/>
            </c:url>
            <c:url var="nextUrl" value="${listUrl}">
                <c:param name="q" value="${keyword}"/>
                <c:if test="${materialId != null}"><c:param name="material" value="${materialId}"/></c:if>
                <c:param name="page" value="${result.page + 1}"/>
            </c:url>
            <c:choose>
                <c:when test="${result.hasPrev}"><a href="${prevUrl}" rel="prev">Trước</a></c:when>
                <c:otherwise><span>Trước</span></c:otherwise>
            </c:choose>
            <c:forEach var="n" begin="1" end="${result.totalPages}">
                <c:choose>
                    <c:when test="${n == result.page}"><span class="cur" aria-current="page">${n}</span></c:when>
                    <c:otherwise>
                        <c:url var="pageUrl" value="${listUrl}">
                            <c:param name="q" value="${keyword}"/>
                            <c:if test="${materialId != null}"><c:param name="material" value="${materialId}"/></c:if>
                            <c:param name="page" value="${n}"/>
                        </c:url>
                        <a href="${pageUrl}">${n}</a>
                    </c:otherwise>
                </c:choose>
            </c:forEach>
            <c:choose>
                <c:when test="${result.hasNext}"><a href="${nextUrl}" rel="next">Sau</a></c:when>
                <c:otherwise><span>Sau</span></c:otherwise>
            </c:choose>
        </nav>
    </c:if>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
<script src="${ctx}/assets/js/site.js"></script>
</body>
</html>

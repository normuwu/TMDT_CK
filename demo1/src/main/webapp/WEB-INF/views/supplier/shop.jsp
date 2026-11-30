<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<c:set var="listUrl" value="${ctx}/KhachHang/nha-cung-cap"/>
<c:set var="shopUrl" value="${ctx}/KhachHang/gian-hang"/>
<c:set var="detailUrl" value="${ctx}/KhachHang/chi-tiet-san-pham"/>
<c:set var="currentUrl" value="${shopUrl}?id=${shop.supplierId}"/>
<c:set var="pgBase"><c:out value="${currentUrl}&${baseQuery}&page="/></c:set>
<c:set var="backUrl"><c:out value="/KhachHang/gian-hang?id=${shop.supplierId}&${baseQuery}&page=${result.page}"/></c:set>
<c:set var="hasFilter" value="${not empty filter.keyword or filter.categoryId != null or filter.materialId != null or filter.minPrice != null or filter.maxPrice != null}"/>
<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title><c:out value="${shop.shopName}"/> — PrintKraft</title>
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link href="https://fonts.googleapis.com/css2?family=Space+Grotesk:wght@400;500;600;700&family=IBM+Plex+Sans:wght@400;500;600&display=swap" rel="stylesheet">
    <link rel="stylesheet" href="${ctx}/assets/css/site.css">
    <style>
        .shop-page{max-width:1280px;margin:0 auto;padding:34px 32px 60px}
        .back-link{display:inline-flex;align-items:center;gap:7px;font-size:13.5px;font-weight:600;color:var(--ink-soft);margin-bottom:18px}
        .back-link:hover{color:var(--violet)}
        .shop-hero{display:flex;gap:20px;align-items:center;flex-wrap:wrap;background:var(--surface);border:1px solid var(--line);
            border-radius:var(--r-lg);padding:24px;box-shadow:var(--shadow-sm);margin-bottom:26px}
        .shop-logo{width:76px;height:76px;border-radius:20px;display:flex;align-items:center;justify-content:center;
            font-family:'Space Grotesk';font-weight:700;color:#fff;font-size:24px;flex-shrink:0;overflow:hidden;
            background:var(--grad-primary);box-shadow:var(--shadow-sm)}
        .shop-logo img{width:100%;height:100%;object-fit:cover}
        .shop-hero h1{font-size:26px;line-height:1.25}
        .shop-loc{font-size:13px;color:var(--ink-soft);margin-top:5px}
        .shop-meta{display:flex;gap:16px;flex-wrap:wrap;font-size:12.8px;color:var(--ink-soft);margin-top:8px}
        .shop-meta .star{color:var(--amber);font-weight:700}
        .shop-desc{font-size:13.5px;color:var(--ink-soft);margin-top:10px;max-width:75ch}
        .shop-tags{display:flex;gap:6px;flex-wrap:wrap;margin-top:10px}
        .pill{font-size:11.5px;font-weight:600;padding:3px 10px;border-radius:999px;background:#F2EFFF;color:var(--violet)}
        .shop-layout{display:grid;grid-template-columns:260px 1fr;gap:26px;align-items:start}
        .filters{background:var(--surface);border:1px solid var(--line);border-radius:var(--r-lg);padding:20px;position:sticky;top:84px;box-shadow:var(--shadow-sm)}
        .filters h3{font-size:16px;margin-bottom:14px}
        .f-field{margin-bottom:14px}
        .f-field label{display:block;font-size:12.5px;font-weight:600;color:var(--ink-soft);margin-bottom:6px}
        .f-field select,.f-field input{width:100%;border:1.5px solid var(--line);border-radius:var(--r-sm);padding:9px 11px;font-size:13.5px;background:#FBF9FF;outline:none}
        .f-field select:focus,.f-field input:focus{border-color:var(--violet);background:#fff}
        .f-price{display:grid;grid-template-columns:1fr 1fr;gap:8px}
        .f-actions{display:flex;flex-direction:column;gap:8px}
        .f-actions .btn-primary,.f-actions .btn-secondary{width:100%;text-align:center}
        .toolbar{display:flex;justify-content:space-between;align-items:center;gap:14px;flex-wrap:wrap;margin-bottom:18px}
        .toolbar .count{font-size:14px;color:var(--ink-soft)}
        .toolbar .count b{color:var(--ink)}
        .sort-box{display:flex;align-items:center;gap:9px;font-size:13.5px;color:var(--ink-soft);font-weight:500}
        .sort-box select{border:1.5px solid var(--line-strong);border-radius:999px;padding:8px 14px;font-size:13.5px;background:var(--surface);font-weight:600}
        .grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(230px,1fr));gap:20px}
        .pcard{background:var(--surface);border:1px solid var(--line);border-radius:var(--r-lg);overflow:hidden;display:flex;flex-direction:column;transition:.2s;box-shadow:var(--shadow-xs)}
        .pcard:hover{box-shadow:var(--shadow-md);transform:translateY(-3px)}
        .thumb{position:relative;aspect-ratio:4/3;display:flex;align-items:center;justify-content:center;color:#fff;
            font-family:'Space Grotesk';font-weight:600;font-size:15px;text-align:center;padding:16px;overflow:hidden;background:var(--grad-primary)}
        .thumb img{position:absolute;inset:0;width:100%;height:100%;object-fit:cover}
        .pbody{padding:15px 16px 17px;display:flex;flex-direction:column;flex:1;gap:7px}
        .pcat{font-size:12px;font-weight:600;color:var(--violet)}
        .pname{font-size:16px;font-weight:600;line-height:1.3}
        .pdesc{font-size:13px;color:var(--ink-soft);display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}
        .mats{display:flex;flex-wrap:wrap;gap:5px}
        .pmeta{font-size:12.5px;color:var(--ink-soft)}
        .pmeta .star{color:var(--amber);font-weight:700}
        .pfoot{margin-top:auto;padding-top:11px;display:flex;justify-content:space-between;align-items:flex-end;gap:10px;border-top:1px dashed var(--line)}
        .price small{display:block;font-size:11.5px;color:var(--ink-soft)}
        .price strong{font-family:'Space Grotesk';font-size:18px;font-weight:700}
        .pfoot form{margin:0}
        .pfoot .btn-primary{padding:8px 14px;font-size:13px}
        .empty{grid-column:1/-1;text-align:center;padding:55px 20px;background:var(--surface);border:1.5px dashed var(--line-strong);border-radius:var(--r-lg);color:var(--ink-soft)}
        .empty strong{display:block;color:var(--ink);font-size:17px;margin-bottom:6px;font-family:'Space Grotesk'}
        .alert-error{background:#FFECEC;color:#C0392B;border-radius:var(--r-sm);padding:12px 16px;font-size:13.5px;margin-bottom:18px}
        .pager{display:flex;justify-content:center;gap:6px;margin:30px 0 10px;flex-wrap:wrap}
        .pager a,.pager span{min-width:38px;height:38px;padding:0 11px;border-radius:11px;display:flex;align-items:center;justify-content:center;
            font-size:14px;font-weight:600;border:1.5px solid var(--line-strong);background:var(--surface);color:var(--ink-soft)}
        .pager a:hover{border-color:var(--violet);color:var(--violet)}
        .pager .cur{background:var(--grad-primary);color:#fff;border-color:transparent}
        @media (max-width:980px){.shop-layout{grid-template-columns:1fr}.filters{position:static}}
        @media (max-width:640px){.shop-page{padding:24px 16px 50px}.shop-hero h1{font-size:22px}}
    </style>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="active" value="nhacungcap"/>
</jsp:include>

<main class="shop-page">
    <a class="back-link" href="${listUrl}">← Quay lại danh sách nhà cung cấp</a>

    <section class="shop-hero">
        <div class="shop-logo">
            <c:choose>
                <c:when test="${empty shop.logoUrl}"><c:out value="${shop.initials}"/></c:when>
                <c:when test="${fn:startsWith(shop.logoUrl, 'http')}">
                    <img src="<c:out value='${shop.logoUrl}'/>" alt="<c:out value='${shop.shopName}'/>">
                </c:when>
                <c:when test="${fn:startsWith(shop.logoUrl, '/')}">
                    <img src="${ctx}<c:out value='${shop.logoUrl}'/>" alt="<c:out value='${shop.shopName}'/>">
                </c:when>
                <c:otherwise>
                    <img src="${ctx}/<c:out value='${shop.logoUrl}'/>" alt="<c:out value='${shop.shopName}'/>">
                </c:otherwise>
            </c:choose>
        </div>
        <div style="flex:1;min-width:240px">
            <h1><c:out value="${shop.shopName}"/></h1>
            <div class="shop-loc">📍 <c:out value="${empty shop.address ? 'Đang cập nhật' : shop.address}"/></div>
            <div class="shop-meta">
                <c:choose>
                    <c:when test="${shop.reviewCount > 0}">
                        <span><span class="star">★ <fmt:formatNumber value="${shop.avgRating}" pattern="0.0"/></span>
                            (${shop.reviewCount} đánh giá)</span>
                    </c:when>
                    <c:otherwise><span>Chưa có đánh giá</span></c:otherwise>
                </c:choose>
                <span><b>${shop.productCount}</b> sản phẩm đang bán</span>
            </div>
            <c:if test="${not empty shop.description}">
                <p class="shop-desc"><c:out value="${shop.description}"/></p>
            </c:if>
            <c:if test="${not empty shop.materialNames}">
                <div class="shop-tags">
                    <c:forEach var="m" items="${shop.materialNames}">
                        <span class="pill"><c:out value="${m}"/></span>
                    </c:forEach>
                </div>
            </c:if>
        </div>
    </section>

    <c:if test="${not empty error}">
        <div class="alert-error" role="alert"><c:out value="${error}"/></div>
    </c:if>

    <div class="shop-layout">
        <aside class="filters">
            <h3>Tìm trong gian hàng</h3>
            <form id="shopFilter" method="get" action="${shopUrl}">
                <input type="hidden" name="id" value="${shop.supplierId}">
                <div class="f-field">
                    <label for="fq">Từ khóa</label>
                    <input id="fq" type="search" name="q" maxlength="100" placeholder="Tên sản phẩm..."
                           value="<c:out value='${filter.keyword}'/>">
                </div>
                <div class="f-field">
                    <label for="fCategory">Danh mục</label>
                    <select id="fCategory" name="category">
                        <option value="">Tất cả danh mục</option>
                        <c:forEach var="o" items="${categories}">
                            <option value="${o.id}" ${filter.categoryId == o.id ? 'selected' : ''}><c:out value="${o.name}"/></option>
                        </c:forEach>
                    </select>
                </div>
                <div class="f-field">
                    <label for="fMaterial">Vật liệu</label>
                    <select id="fMaterial" name="material">
                        <option value="">Tất cả vật liệu</option>
                        <c:forEach var="o" items="${materials}">
                            <option value="${o.id}" ${filter.materialId == o.id ? 'selected' : ''}><c:out value="${o.name}"/></option>
                        </c:forEach>
                    </select>
                </div>
                <div class="f-field">
                    <label>Khoảng giá (đồng)</label>
                    <div class="f-price">
                        <input type="number" name="minPrice" min="0" step="1000" placeholder="Từ" value="${filter.minPrice}" aria-label="Giá từ">
                        <input type="number" name="maxPrice" min="0" step="1000" placeholder="Đến" value="${filter.maxPrice}" aria-label="Giá đến">
                    </div>
                </div>
                <div class="f-actions">
                    <button type="submit" class="btn-primary">Áp dụng</button>
                    <c:if test="${hasFilter}">
                        <a class="btn-secondary" href="${currentUrl}">Xóa bộ lọc</a>
                    </c:if>
                </div>
            </form>
        </aside>

        <section aria-live="polite">
            <div class="toolbar">
                <div class="count"><b><fmt:formatNumber value="${result.totalItems}" groupingUsed="true"/></b> sản phẩm
                    <c:if test="${result.totalPages > 1}"> · trang ${result.page}/${result.totalPages}</c:if>
                </div>
                <div class="sort-box">
                    <label for="fSort">Sắp xếp</label>
                    <select id="fSort" name="sort" form="shopFilter" onchange="this.form.submit()">
                        <c:forEach var="s" items="${sorts}">
                            <option value="${s.code}" ${filter.sort == s ? 'selected' : ''}><c:out value="${s.label}"/></option>
                        </c:forEach>
                    </select>
                </div>
            </div>

            <div class="grid">
                <c:choose>
                    <c:when test="${empty result.items}">
                        <div class="empty">
                            <strong>Gian hàng chưa có sản phẩm phù hợp</strong>
                            <c:choose>
                                <c:when test="${hasFilter}">
                                    Thử bỏ bớt điều kiện lọc.
                                    <div style="margin-top:16px"><a class="btn-primary" href="${currentUrl}">Xóa bộ lọc</a></div>
                                </c:when>
                                <c:otherwise>Vui lòng quay lại sau.</c:otherwise>
                            </c:choose>
                        </div>
                    </c:when>
                    <c:otherwise>
                        <c:forEach var="p" items="${result.items}">
                            <article class="pcard">
                                <a class="thumb" href="${detailUrl}?id=${p.productId}" tabindex="-1" aria-hidden="true">
                                    <c:choose>
                                        <c:when test="${empty p.thumbnailUrl}"><span><c:out value="${p.categoryName}"/></span></c:when>
                                        <c:when test="${fn:startsWith(p.thumbnailUrl, 'http')}">
                                            <img src="<c:out value='${p.thumbnailUrl}'/>" alt="" loading="lazy">
                                        </c:when>
                                        <c:when test="${fn:startsWith(p.thumbnailUrl, '/')}">
                                            <img src="${ctx}<c:out value='${p.thumbnailUrl}'/>" alt="" loading="lazy">
                                        </c:when>
                                        <c:otherwise>
                                            <img src="${ctx}/<c:out value='${p.thumbnailUrl}'/>" alt="" loading="lazy">
                                        </c:otherwise>
                                    </c:choose>
                                </a>
                                <div class="pbody">
                                    <div class="pcat"><c:out value="${p.categoryName}"/></div>
                                    <h3 class="pname"><a href="${detailUrl}?id=${p.productId}"><c:out value="${p.name}"/></a></h3>
                                    <c:if test="${not empty p.shortDescription}">
                                        <p class="pdesc"><c:out value="${p.shortDescription}"/></p>
                                    </c:if>
                                    <c:if test="${not empty p.materialNames}">
                                        <div class="mats">
                                            <c:forEach var="m" items="${p.materialNames}" varStatus="vs" end="2">
                                                <span class="pill"><c:out value="${m}"/></span>
                                            </c:forEach>
                                        </div>
                                    </c:if>
                                    <div class="pmeta">
                                        <c:choose>
                                            <c:when test="${p.reviewCount > 0}">
                                                <span class="star">★ <fmt:formatNumber value="${p.avgRating}" pattern="0.0"/></span>
                                                (${p.reviewCount})
                                            </c:when>
                                            <c:otherwise><span>Chưa có đánh giá</span></c:otherwise>
                                        </c:choose>
                                        <c:if test="${p.soldCount > 0}">
                                            · Đã bán <fmt:formatNumber value="${p.soldCount}" groupingUsed="true"/>
                                        </c:if>
                                    </div>
                                    <div class="pfoot">
                                        <div class="price">
                                            <small>${filter.materialId != null ? 'Giá' : 'Giá từ'}</small>
                                            <strong><fmt:formatNumber value="${p.price}" groupingUsed="true"/>đ</strong>
                                        </div>
                                        <form method="post" action="${ctx}/KhachHang/them-vao-gio">
                                            <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
                                            <input type="hidden" name="productId" value="${p.productId}">
                                            <input type="hidden" name="quantity" value="1">
                                            <c:if test="${filter.materialId != null}">
                                                <input type="hidden" name="materialId" value="${filter.materialId}">
                                            </c:if>
                                            <input type="hidden" name="redirect" value="${backUrl}">
                                            <button type="submit" class="btn-primary">🛒 Thêm</button>
                                        </form>
                                    </div>
                                </div>
                            </article>
                        </c:forEach>
                    </c:otherwise>
                </c:choose>
            </div>

            <c:if test="${result.totalPages > 1}">
                <nav class="pager" aria-label="Phân trang sản phẩm">
                    <c:choose>
                        <c:when test="${result.hasPrev}"><a href="${pgBase}${result.page - 1}" rel="prev">Trước</a></c:when>
                        <c:otherwise><span>Trước</span></c:otherwise>
                    </c:choose>
                    <c:forEach var="n" begin="1" end="${result.totalPages}">
                        <c:choose>
                            <c:when test="${n == result.page}"><span class="cur" aria-current="page">${n}</span></c:when>
                            <c:otherwise><a href="${pgBase}${n}">${n}</a></c:otherwise>
                        </c:choose>
                    </c:forEach>
                    <c:choose>
                        <c:when test="${result.hasNext}"><a href="${pgBase}${result.page + 1}" rel="next">Sau</a></c:when>
                        <c:otherwise><span>Sau</span></c:otherwise>
                    </c:choose>
                </nav>
            </c:if>
        </section>
    </div>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
<script src="${ctx}/assets/js/site.js"></script>
</body>
</html>

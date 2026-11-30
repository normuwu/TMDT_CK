<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%
    // Trang cũ từng dùng dữ liệu nhà cung cấp viết cứng trong JavaScript.
    // Danh sách thật nằm ở SupplierListServlet (/KhachHang/nha-cung-cap).
    // Giữ đường dẫn cũ để bookmark/link cũ vẫn hoạt động.
    response.sendRedirect(request.getContextPath() + "/KhachHang/nha-cung-cap");
%>

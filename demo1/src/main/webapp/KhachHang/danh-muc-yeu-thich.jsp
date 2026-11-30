<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%
    // Trang cũ hiển thị danh sách nhà cung cấp viết cứng + localStorage.
    // Chưa có bảng lưu "yêu thích" trong database nên không giữ dữ liệu giả:
    // chuyển sang danh sách nhà cung cấp thật.
    response.sendRedirect(request.getContextPath() + "/KhachHang/nha-cung-cap");
%>

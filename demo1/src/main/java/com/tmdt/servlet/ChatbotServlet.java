package com.tmdt.servlet;

import com.tmdt.dao.ProductDAO;
import com.tmdt.model.Product;
import com.tmdt.util.GeminiUtil;
import com.tmdt.util.JsonUtil;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

@WebServlet("/api/chatbot")
public class ChatbotServlet extends HttpServlet {
    private ProductDAO productDAO;

    @Override
    public void init() throws ServletException {
        productDAO = new ProductDAO();
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        response.setContentType("application/json; charset=UTF-8");

        // Không ghi log nội dung khách nhập (có thể chứa thông tin cá nhân).
        String userMessage = request.getParameter("message");

        if (userMessage == null || userMessage.trim().isEmpty()) {
            response.getWriter().write("{\"reply\":\"Bạn hãy nhập câu hỏi nhé.\"}");
            return;
        }

        // 1. Lấy dữ liệu sản phẩm từ DB (lỗi DB thì bỏ qua, vẫn trả lời được)
        StringBuilder dbContext = new StringBuilder();
        try {
            List<Product> products = productDAO.getTopNewProducts(5);
            if (products != null && !products.isEmpty()) {
                dbContext.append("Danh sách sản phẩm cửa hàng đang bán (Giá VNĐ):\n");
                for (Product p : products) {
                    dbContext.append("- ").append(p.getName())
                            .append(": Giá ").append(p.getPrice()).append(" VNĐ\n");
                }
            }
        } catch (Exception e) {
            System.err.println("[CHATBOT] DB lỗi: " + e);
            e.printStackTrace();
        }

        // 2. System prompt — chỉ mô tả đúng nghiệp vụ đang chạy trong code:
        //    đơn hàng hiện miễn phí vận chuyển, đổi trả 7 ngày khi lỗi từ xưởng,
        //    thời gian in/giao phụ thuộc sản phẩm và do xưởng xác nhận.
        String systemPrompt = "Bạn là trợ lý AI ảo của hệ thống In 3D PrintKraft. "
                + "Bạn chỉ được trả lời thông tin dựa trên dữ liệu sau đây. "
                + "Không được tự bịa giá, khuyến mãi, chính sách hoặc sản phẩm không có trong dữ liệu. "
                + "Nếu khách hàng hỏi ngoài lề (thời tiết, toán học, chính trị, code, v.v.), "
                + "hãy từ chối lịch sự và nói rằng bạn chỉ hỗ trợ dịch vụ PrintKraft.\n\n"
                + "Chính sách của PrintKraft:\n"
                + "- Vận chuyển: miễn phí cho mọi đơn hàng.\n"
                + "- Xưởng xác nhận đơn trong vòng 30 phút; thời gian in và giao hàng "
                + "phụ thuộc từng sản phẩm, xưởng sẽ thông báo khi xác nhận đơn.\n"
                + "- Đổi trả trong 7 ngày nếu lỗi do xưởng.\n"
                + "- Khách có thể theo dõi đơn tại mục Đơn hàng sau khi đăng nhập.\n\n"
                + dbContext;

        // 3. Gọi Gemini (không log nội dung hội thoại)
        String aiReply = GeminiUtil.askGemini(systemPrompt, userMessage);

        // 4. Trả JSON
        response.getWriter().write("{\"reply\":" + JsonUtil.quote(aiReply) + "}");
    }
}
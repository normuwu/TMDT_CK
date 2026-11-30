package com.tmdt.servlet;

import com.tmdt.model.ReviewFeedItem;
import com.tmdt.service.ReviewService;
import com.tmdt.util.FlashUtil;
import com.tmdt.util.Views;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;

/**
 * GET /KhachHang/danh-gia.jsp
 * Trang đánh giá công khai: đọc product_reviews + supplier_reviews thật
 * (chỉ bản ghi VISIBLE, đối tượng còn hoạt động). Trang cũ dùng mảng mẫu
 * trong JavaScript và các nút duyệt/xóa giả đã được thay thế.
 */
@WebServlet(name = "ReviewListServlet", urlPatterns = "/KhachHang/danh-gia.jsp")
public class ReviewListServlet extends HttpServlet {

    private static final int FEED_LIMIT = 100;

    private final ReviewService reviewService = new ReviewService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        FlashUtil.moveToRequest(request);

        List<ReviewFeedItem> reviews;
        try {
            reviews = reviewService.feed(FEED_LIMIT);
        } catch (IllegalStateException e) {
            getServletContext().log("Lỗi tải danh sách đánh giá", e);
            reviews = List.of();
            request.setAttribute("error", "Hệ thống đang bận, chưa tải được đánh giá.");
        }

        int productCount = 0;
        int supplierCount = 0;
        int ratingSum = 0;
        for (ReviewFeedItem item : reviews) {
            if (item.isSupplier()) supplierCount++;
            else productCount++;
            ratingSum += item.getRating();
        }
        double average = reviews.isEmpty() ? 0 : (double) ratingSum / reviews.size();

        request.setAttribute("reviews", reviews);
        request.setAttribute("productCount", productCount);
        request.setAttribute("supplierCount", supplierCount);
        request.setAttribute("averageRating", average);
        request.getRequestDispatcher(Views.REVIEW_LIST).forward(request, response);
    }
}

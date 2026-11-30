package com.tmdt.servlet;

import com.tmdt.model.ProfileView;
import com.tmdt.model.SessionUser;
import com.tmdt.model.User;
import com.tmdt.service.AuthService;
import com.tmdt.service.ProfileService;
import com.tmdt.util.FlashUtil;
import com.tmdt.util.Views;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * POST /profile/password — đổi mật khẩu của chính người đang đăng nhập.
 * GET  /profile/password — quay lại trang hồ sơ (form chỉ gửi bằng POST).
 *
 * Form trong profile.jsp đã trỏ tới URL này. CSRF do CsrfFilter kiểm tra.
 */
@WebServlet(name = "ChangePasswordServlet", urlPatterns = "/profile/password")
public class ChangePasswordServlet extends HttpServlet {

    private static final String PROFILE_URL = "/profile";
    private static final String VIEW = "/WEB-INF/views/profile/profile.jsp";

    private final ProfileService profileService = new ProfileService();
    private final AuthService authService = new AuthService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        response.sendRedirect(request.getContextPath() + PROFILE_URL);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        SessionUser sessionUser = currentUser(request);
        if (sessionUser == null) {
            response.sendRedirect(request.getContextPath() + Views.LOGIN_URL
                    + "?redirect=" + URLEncoder.encode(PROFILE_URL, StandardCharsets.UTF_8));
            return;
        }

        ProfileService.ChangePasswordOutcome outcome = profileService.changePassword(
                sessionUser.getUserId(),
                request.getParameter("currentPassword"),
                request.getParameter("newPassword"),
                request.getParameter("confirmNewPassword"));

        switch (outcome.status()) {
            case SUCCESS -> {
                // Đổi mật khẩu -> thu hồi các remember-me token cũ.
                authService.revokeRememberTokens(sessionUser.getUserId());
                FlashUtil.flashSuccess(request.getSession(), ProfileService.MSG_PASSWORD_CHANGED);
                response.sendRedirect(request.getContextPath() + PROFILE_URL);
            }
            case VALIDATION_ERROR -> {
                User user = loadUser(sessionUser);
                if (user == null) {
                    logoutAndRedirect(request, response);
                    return;
                }
                request.setAttribute("profile", ProfileView.from(user));
                request.setAttribute("homeUrl", Views.homeFor(user.getRole()));
                request.setAttribute("form", formFrom(user));
                request.setAttribute("pwErrors", outcome.fieldErrors());
                request.getRequestDispatcher(VIEW).forward(request, response);
            }
            case NOT_FOUND -> logoutAndRedirect(request, response);
            case SYSTEM_ERROR -> {
                User user = loadUser(sessionUser);
                if (user == null) {
                    logoutAndRedirect(request, response);
                    return;
                }
                request.setAttribute("profile", ProfileView.from(user));
                request.setAttribute("homeUrl", Views.homeFor(user.getRole()));
                request.setAttribute("form", formFrom(user));
                request.setAttribute("pwError", "Hệ thống bận, vui lòng thử lại sau.");
                request.getRequestDispatcher(VIEW).forward(request, response);
            }
        }
    }

    private User loadUser(SessionUser sessionUser) {
        try {
            return profileService.load(sessionUser.getUserId());
        } catch (SQLException e) {
            getServletContext().log("Cannot load profile while changing password", e);
            return null;
        }
    }

    private static SessionUser currentUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) return null;
        Object value = session.getAttribute(SessionUser.SESSION_KEY);
        return value instanceof SessionUser ? (SessionUser) value : null;
    }

    private static void logoutAndRedirect(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        response.sendRedirect(request.getContextPath() + Views.LOGIN_URL);
    }

    private static Map<String, String> formFrom(User user) {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("fullName", user.getFullName() == null ? "" : user.getFullName());
        form.put("phone", user.getPhone() == null ? "" : user.getPhone());
        form.put("defaultAddress", user.getDefaultAddress() == null ? "" : user.getDefaultAddress());
        return form;
    }
}

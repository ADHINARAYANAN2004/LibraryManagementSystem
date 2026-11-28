package com.jsp;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/** Session helpers. Login stores role, adminId/userId and fullName. */
public final class Auth {

    private Auth() {
    }

    public static boolean isAdmin(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        return s != null && "ADMIN".equals(s.getAttribute("role"))
                && s.getAttribute("adminId") instanceof Integer;
    }

    public static boolean isUser(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        return s != null && "USER".equals(s.getAttribute("role"))
                && s.getAttribute("userId") instanceof Integer;
    }

    public static int adminId(HttpServletRequest req) {
        return (Integer) req.getSession(false).getAttribute("adminId");
    }

    public static int userId(HttpServletRequest req) {
        return (Integer) req.getSession(false).getAttribute("userId");
    }

    public static boolean requireAdmin(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (isAdmin(req)) {
            return true;
        }
        JsonUtil.message(resp, 401, "Admin login required.");
        return false;
    }

    public static boolean requireUser(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (isUser(req)) {
            return true;
        }
        JsonUtil.message(resp, 401, "Please log in as a member.");
        return false;
    }

    public static boolean requireLogin(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (isAdmin(req) || isUser(req)) {
            return true;
        }
        JsonUtil.message(resp, 401, "Please log in.");
        return false;
    }
}

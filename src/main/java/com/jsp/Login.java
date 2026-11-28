package com.jsp;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@WebServlet("/login")
public class Login extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.sendRedirect(req.getContextPath() + "/login.html");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        String role = req.getParameter("role");
        String loginId = req.getParameter("email");
        String password = req.getParameter("password");

        if (role == null || loginId == null || loginId.trim().isEmpty()
                || password == null || password.isEmpty()) {
            JsonUtil.message(resp, 400, "Please enter your login details.");
            return;
        }
        loginId = loginId.trim();

        try (Connection con = DBConnection.getConnection()) {
            if ("ADMIN".equalsIgnoreCase(role)) {
                Map<String, Object> a = Db.one(con,
                        "SELECT admin_id, full_name, username, password FROM admins "
                                + "WHERE username=? OR email=?", loginId, loginId);
                if (a == null || !PasswordUtil.verify(password, String.valueOf(a.get("password")))) {
                    JsonUtil.message(resp, 401, "Invalid username/email or password.");
                    return;
                }
                int id = ((Number) a.get("admin_id")).intValue();
                upgradeIfNeeded(con, "admins", "admin_id", id, password, String.valueOf(a.get("password")));

                HttpSession session = freshSession(req);
                session.setAttribute("role", "ADMIN");
                session.setAttribute("adminId", id);
                session.setAttribute("fullName", a.get("full_name"));
                session.setAttribute("username", a.get("username"));
                JsonUtil.send(resp, 200, JsonUtil.map("success", true, "redirect", "admin-dashboard.html"));

            } else if ("USER".equalsIgnoreCase(role)) {
                Map<String, Object> u = Db.one(con,
                        "SELECT user_id, full_name, status, password FROM users WHERE email=?", loginId);
                if (u == null || !PasswordUtil.verify(password, String.valueOf(u.get("password")))) {
                    JsonUtil.message(resp, 401, "Invalid email or password.");
                    return;
                }
                if (!"ACTIVE".equals(u.get("status"))) {
                    JsonUtil.message(resp, 403, "Your account is blocked. Contact the library administrator.");
                    return;
                }
                int id = ((Number) u.get("user_id")).intValue();
                upgradeIfNeeded(con, "users", "user_id", id, password, String.valueOf(u.get("password")));

                HttpSession session = freshSession(req);
                session.setAttribute("role", "USER");
                session.setAttribute("userId", id);
                session.setAttribute("fullName", u.get("full_name"));
                JsonUtil.send(resp, 200, JsonUtil.map("success", true, "redirect", "user-dashboard.html"));

            } else {
                JsonUtil.message(resp, 400, "Invalid login role.");
            }
        } catch (SQLException e) {
            getServletContext().log("Login failed", e);
            JsonUtil.message(resp, 500, "Cannot reach the database. Check MySQL and db.properties.");
        }
    }

    private HttpSession freshSession(HttpServletRequest req) {
        HttpSession old = req.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        HttpSession s = req.getSession(true);
        s.setMaxInactiveInterval(30 * 60);
        return s;
    }

    private void upgradeIfNeeded(Connection con, String table, String idCol, int id,
                                 String password, String stored) throws SQLException {
        if (!PasswordUtil.isHashed(stored)) {
            Db.update(con, "UPDATE " + table + " SET password=? WHERE " + idCol + "=?",
                    PasswordUtil.hash(password), id);
        }
    }
}

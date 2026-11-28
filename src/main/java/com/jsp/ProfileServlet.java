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

/** Own profile for members and admins: view, update details, change password. */
@WebServlet("/ProfileServlet")
public class ProfileServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!Auth.requireLogin(req, resp)) {
            return;
        }
        try (Connection con = DBConnection.getConnection()) {
            Map<String, Object> m;
            if (Auth.isAdmin(req)) {
                m = Db.one(con, "SELECT admin_id AS id, full_name, username, email, 'ADMIN' AS role "
                        + "FROM admins WHERE admin_id=?", Auth.adminId(req));
            } else {
                m = Db.one(con, "SELECT user_id AS id, full_name, email, phone, status, "
                        + "DATE(created_at) AS member_since, 'USER' AS role FROM users WHERE user_id=?",
                        Auth.userId(req));
            }
            if (m == null) {
                req.getSession(false).invalidate();
                JsonUtil.message(resp, 401, "Account not found.");
                return;
            }
            JsonUtil.send(resp, 200, m);
        } catch (SQLException e) {
            Api.fail(this, resp, e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        if (!Auth.requireLogin(req, resp)) {
            return;
        }
        try (Connection con = DBConnection.getConnection()) {
            String action = Params.required(req, "action");
            boolean admin = Auth.isAdmin(req);
            String table = admin ? "admins" : "users";
            String idCol = admin ? "admin_id" : "user_id";
            int id = admin ? Auth.adminId(req) : Auth.userId(req);

            if ("update".equals(action)) {
                String name = Params.maxLen(Params.required(req, "full_name"), 100, "Full name");
                if (admin) {
                    Db.update(con, "UPDATE admins SET full_name=? WHERE admin_id=?", name, id);
                } else {
                    String phone = Params.optional(req, "phone");
                    if (phone != null && !Signup.PHONE.matcher(phone).matches()) {
                        throw new IllegalArgumentException(
                                "Phone number must be 7-15 digits (you may use + - ( ) and spaces).");
                    }
                    Db.update(con, "UPDATE users SET full_name=?, phone=? WHERE user_id=?", name, phone, id);
                }
                req.getSession(false).setAttribute("fullName", name);
                JsonUtil.message(resp, 200, "Profile updated.");

            } else if ("password".equals(action)) {
                String current = req.getParameter("current_password");
                String next = req.getParameter("new_password");
                String confirm = req.getParameter("confirm_password");
                if (next == null || next.length() < Signup.MIN_PASSWORD) {
                    throw new IllegalArgumentException(
                            "New password must be at least " + Signup.MIN_PASSWORD + " characters.");
                }
                if (confirm != null && !next.equals(confirm)) {
                    throw new IllegalArgumentException("New passwords do not match.");
                }
                Map<String, Object> row = Db.one(con,
                        "SELECT password FROM " + table + " WHERE " + idCol + "=?", id);
                if (row == null || !PasswordUtil.verify(current, String.valueOf(row.get("password")))) {
                    JsonUtil.message(resp, 400, "Current password is incorrect.");
                    return;
                }
                Db.update(con, "UPDATE " + table + " SET password=? WHERE " + idCol + "=?",
                        PasswordUtil.hash(next), id);
                JsonUtil.message(resp, 200, "Password changed.");

            } else {
                JsonUtil.message(resp, 400, "Invalid action.");
            }
        } catch (IllegalArgumentException | SQLException e) {
            Api.fail(this, resp, e);
        }
    }
}

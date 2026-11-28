package com.jsp;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Admin: list members, block/unblock, delete members with no history. */
@WebServlet("/UserServlet")
public class UserServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!Auth.requireAdmin(req, resp)) {
            return;
        }
        try (Connection con = DBConnection.getConnection()) {
            JsonUtil.send(resp, 200, Db.rows(con,
                    "SELECT u.user_id, u.full_name, u.email, u.phone, u.status, "
                            + "DATE(u.created_at) AS created_at, "
                            + "(SELECT COUNT(*) FROM book_issues i WHERE i.user_id=u.user_id "
                            + "AND i.status<>'RETURNED') AS active_issues "
                            + "FROM users u ORDER BY u.user_id DESC"));
        } catch (SQLException e) {
            Api.fail(this, resp, e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        if (!Auth.requireAdmin(req, resp)) {
            return;
        }
        try (Connection con = DBConnection.getConnection()) {
            String action = Params.required(req, "action");
            int id = Params.integer(req, "user_id");
            switch (action) {
                case "status": {
                    String status = Params.required(req, "status");
                    if (!"ACTIVE".equals(status) && !"BLOCKED".equals(status)) {
                        throw new IllegalArgumentException("Status must be ACTIVE or BLOCKED.");
                    }
                    if (Db.update(con, "UPDATE users SET status=? WHERE user_id=?", status, id) == 0) {
                        throw new IllegalArgumentException("User not found.");
                    }
                    JsonUtil.message(resp, 200, "User " + ("ACTIVE".equals(status) ? "unblocked." : "blocked."));
                    break;
                }
                case "delete": {
                    if (Db.count(con, "SELECT COUNT(*) FROM book_issues WHERE user_id=?", id) > 0
                            || Db.count(con, "SELECT COUNT(*) FROM reservations WHERE user_id=?", id) > 0) {
                        throw new IllegalArgumentException(
                                "This member has issue or reservation history. Block the account instead.");
                    }
                    if (Db.update(con, "DELETE FROM users WHERE user_id=?", id) == 0) {
                        throw new IllegalArgumentException("User not found.");
                    }
                    JsonUtil.message(resp, 200, "User deleted.");
                    break;
                }
                default:
                    JsonUtil.message(resp, 400, "Invalid action.");
            }
        } catch (IllegalArgumentException | SQLException e) {
            Api.fail(this, resp, e);
        }
    }
}

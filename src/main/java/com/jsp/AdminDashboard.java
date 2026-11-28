package com.jsp;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@WebServlet("/admin/dashboard")
public class AdminDashboard extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!Auth.requireAdmin(req, resp)) {
            return;
        }
        try (Connection con = DBConnection.getConnection()) {
            ReservationService.housekeeping(con);
            JsonUtil.send(resp, 200, JsonUtil.map(
                    "fullName", req.getSession(false).getAttribute("fullName"),
                    "totalBooks", Db.count(con, "SELECT COUNT(*) FROM books"),
                    "totalUsers", Db.count(con, "SELECT COUNT(*) FROM users"),
                    "issuedBooks", Db.count(con, "SELECT COUNT(*) FROM book_issues WHERE status<>'RETURNED'"),
                    "overdueBooks", Db.count(con,
                            "SELECT COUNT(*) FROM book_issues WHERE status<>'RETURNED' AND due_date < CURDATE()"),
                    "pendingReservations", Db.count(con,
                            "SELECT COUNT(*) FROM reservations WHERE status='PENDING'")));
        } catch (SQLException e) {
            Api.fail(this, resp, e);
        }
    }
}

package com.jsp;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@WebServlet("/user/dashboard")
public class UserDashboard extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!Auth.requireUser(req, resp)) {
            return;
        }
        int uid = Auth.userId(req);
        try (Connection con = DBConnection.getConnection()) {
            ReservationService.housekeeping(con);
            Map<String, Object> me = Db.one(con, "SELECT full_name FROM users WHERE user_id=?", uid);
            if (me == null) {
                req.getSession(false).invalidate();
                JsonUtil.message(resp, 401, "Member not found.");
                return;
            }
            BigDecimal fines = Db.decimal(con,
                    "SELECT COALESCE(SUM(GREATEST(DATEDIFF(CURDATE(), due_date), 0)), 0) * ? "
                            + "FROM book_issues WHERE user_id=? AND status<>'RETURNED'",
                    Library.FINE_PER_DAY, uid);
            JsonUtil.send(resp, 200, JsonUtil.map(
                    "fullName", me.get("full_name"),
                    "borrowedCount", Db.count(con,
                            "SELECT COUNT(*) FROM book_issues WHERE user_id=? AND status<>'RETURNED'", uid),
                    "overdueCount", Db.count(con,
                            "SELECT COUNT(*) FROM book_issues WHERE user_id=? AND status<>'RETURNED' "
                                    + "AND due_date < CURDATE()", uid),
                    "pendingReservations", Db.count(con,
                            "SELECT COUNT(*) FROM reservations WHERE user_id=? "
                                    + "AND status IN ('PENDING','APPROVED')", uid),
                    "readyReservations", Db.count(con,
                            "SELECT COUNT(*) FROM reservations WHERE user_id=? AND status='APPROVED'", uid),
                    "fineAmount", fines));
        } catch (SQLException e) {
            Api.fail(this, resp, e);
        }
    }
}

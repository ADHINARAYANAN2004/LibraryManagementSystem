package com.jsp;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Map;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Admin: list all reservations; approve, cancel or fulfil (issue the book). */
@WebServlet("/AdminReservationServlet")
public class AdminReservations extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!Auth.requireAdmin(req, resp)) {
            return;
        }
        try (Connection con = DBConnection.getConnection()) {
            ReservationService.housekeeping(con);
            JsonUtil.send(resp, 200, Db.rows(con,
                    "SELECT r.reservation_id, r.user_id, u.full_name AS user_name, r.book_id, "
                            + "b.title AS book_title, b.available_copies, "
                            + "(SELECT COUNT(*) FROM reservations h WHERE h.book_id=r.book_id "
                            + "AND h.status='APPROVED') AS held_copies, "
                            + "DATE(r.reservation_date) AS reservation_date, r.status, r.hold_until "
                            + "FROM reservations r JOIN users u ON u.user_id=r.user_id "
                            + "JOIN books b ON b.book_id=r.book_id ORDER BY r.reservation_id DESC"));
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
            int rid = Params.integer(req, "reservation_id");
            String message = Db.tx(con, c -> apply(c, action, rid));
            JsonUtil.message(resp, 200, message);
        } catch (IllegalArgumentException | SQLException e) {
            Api.fail(this, resp, e);
        }
    }

    private String apply(Connection con, String action, int rid) throws SQLException {
        Map<String, Object> r = Db.one(con,
                "SELECT user_id, book_id, status FROM reservations WHERE reservation_id=? FOR UPDATE", rid);
        if (r == null) {
            throw new IllegalArgumentException("Reservation not found.");
        }
        String status = String.valueOf(r.get("status"));
        boolean open = "PENDING".equals(status) || "APPROVED".equals(status);

        switch (action) {
            case "approve":
                if (!"PENDING".equals(status)) {
                    throw new IllegalArgumentException("Only pending reservations can be approved.");
                }
                int bookId = ((Number) r.get("book_id")).intValue();
                Map<String, Object> b = Db.one(con,
                        "SELECT available_copies FROM books WHERE book_id=? FOR UPDATE", bookId);
                if (b == null || ((Number) b.get("available_copies")).longValue()
                        - ReservationService.heldCopies(con, bookId) <= 0) {
                    throw new IllegalArgumentException("No free copy right now. It will be approved "
                            + "automatically when a copy is returned.");
                }
                Db.update(con, "UPDATE reservations SET status='APPROVED', approved_at=NOW(), "
                        + "hold_until=DATE_ADD(CURDATE(), INTERVAL ? DAY) WHERE reservation_id=?",
                        ReservationService.HOLD_DAYS, rid);
                return "Reservation approved. The copy is held for " + ReservationService.HOLD_DAYS + " days.";
            case "cancel":
                if (!open) {
                    throw new IllegalArgumentException("This reservation is already " + status.toLowerCase() + ".");
                }
                Db.update(con, "UPDATE reservations SET status='CANCELLED' WHERE reservation_id=?", rid);
                int next = ReservationService.promote(con, ((Number) r.get("book_id")).intValue());
                return "Reservation cancelled." + (next > 0 ? " The next waiting reservation was approved." : "");
            case "fulfil":
                if (!open) {
                    throw new IllegalArgumentException("This reservation is already " + status.toLowerCase() + ".");
                }
                LocalDate today = LocalDate.now();
                // issueBook also marks this reservation FULFILLED.
                LoanService.issueBook(con, ((Number) r.get("user_id")).intValue(),
                        ((Number) r.get("book_id")).intValue(), today, today.plusDays(Library.LOAN_DAYS));
                return "Book issued to the member (due in " + Library.LOAN_DAYS + " days).";
            default:
                throw new IllegalArgumentException("Invalid action.");
        }
    }
}

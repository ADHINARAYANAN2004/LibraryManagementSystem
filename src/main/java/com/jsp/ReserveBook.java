package com.jsp;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Member: reserve books (cart), view reservations, cancel a reservation. */
@WebServlet("/ReservationServlet")
public class ReserveBook extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!Auth.requireUser(req, resp)) {
            return;
        }
        try (Connection con = DBConnection.getConnection()) {
            ReservationService.housekeeping(con);
            JsonUtil.send(resp, 200, Db.rows(con,
                    "SELECT r.reservation_id, r.book_id, b.title, "
                            + "DATE(r.reservation_date) AS reservation_date, r.status, r.hold_until "
                            + "FROM reservations r JOIN books b ON b.book_id=r.book_id "
                            + "WHERE r.user_id=? ORDER BY r.reservation_id DESC", Auth.userId(req)));
        } catch (SQLException e) {
            Api.fail(this, resp, e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        if (!Auth.requireUser(req, resp)) {
            return;
        }
        try (Connection con = DBConnection.getConnection()) {
            String action = Params.required(req, "action");
            int uid = Auth.userId(req);
            if ("reserve".equals(action)) {
                Set<Integer> bookIds = parseIds(Params.required(req, "book_ids"));
                LocalDate date = Params.date(req, "reservation_date");
                if (date.isBefore(LocalDate.now())) {
                    throw new IllegalArgumentException("Reservation date cannot be in the past.");
                }
                if (date.isAfter(LocalDate.now().plusDays(60))) {
                    throw new IllegalArgumentException("Reservation date must be within the next 60 days.");
                }
                int held = Db.tx(con, c -> reserve(c, uid, bookIds, date));
                JsonUtil.message(resp, 200, bookIds.size() + (bookIds.size() == 1 ? " book" : " books")
                        + " reserved." + (held > 0 ? " " + held + " copy(ies) held for you for "
                        + ReservationService.HOLD_DAYS + " days - collect from the library."
                        : " You are in the queue and will be notified when a copy is free."));
            } else if ("cancel".equals(action)) {
                int rid = Params.integer(req, "reservation_id");
                Db.tx(con, c -> {
                    Map<String, Object> r = Db.one(c, "SELECT book_id FROM reservations WHERE reservation_id=? "
                            + "AND user_id=? AND status IN ('PENDING','APPROVED') FOR UPDATE", rid, uid);
                    if (r == null) {
                        throw new IllegalArgumentException(
                                "Only pending or approved reservations can be cancelled.");
                    }
                    Db.update(c, "UPDATE reservations SET status='CANCELLED' WHERE reservation_id=?", rid);
                    // A freed hold goes to the next member in the queue.
                    ReservationService.promote(c, ((Number) r.get("book_id")).intValue());
                    return null;
                });
                JsonUtil.message(resp, 200, "Reservation cancelled.");
            } else {
                JsonUtil.message(resp, 400, "Invalid action.");
            }
        } catch (IllegalArgumentException | SQLException e) {
            Api.fail(this, resp, e);
        }
    }

    private Set<Integer> parseIds(String csv) {
        Set<Integer> ids = new LinkedHashSet<>();
        for (String part : csv.split(",")) {
            try {
                int id = Integer.parseInt(part.trim());
                if (id > 0) {
                    ids.add(id);
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid book ID.");
            }
        }
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Select at least one book.");
        }
        return ids;
    }

    private int reserve(Connection con, int uid, Set<Integer> bookIds, LocalDate date) throws SQLException {
        Map<String, Object> user = Db.one(con, "SELECT status FROM users WHERE user_id=? FOR UPDATE", uid);
        if (user == null || !"ACTIVE".equals(user.get("status"))) {
            throw new IllegalArgumentException("Your account cannot make reservations.");
        }
        long open = Db.count(con, "SELECT COUNT(*) FROM reservations WHERE user_id=? "
                + "AND status IN ('PENDING','APPROVED')", uid);
        if (open + bookIds.size() > Library.MAX_OPEN_RESERVATIONS) {
            throw new IllegalArgumentException("You can have at most " + Library.MAX_OPEN_RESERVATIONS
                    + " open reservations (you have " + open + ").");
        }
        int held = 0;
        for (int bookId : bookIds) {
            Map<String, Object> book = Db.one(con, "SELECT title FROM books WHERE book_id=?", bookId);
            if (book == null) {
                throw new IllegalArgumentException("Book not found: " + bookId);
            }
            String title = String.valueOf(book.get("title"));
            if (Db.count(con, "SELECT COUNT(*) FROM reservations WHERE user_id=? AND book_id=? "
                    + "AND status IN ('PENDING','APPROVED')", uid, bookId) > 0) {
                throw new IllegalArgumentException("You already have an open reservation for \"" + title + "\".");
            }
            if (Db.count(con, "SELECT COUNT(*) FROM book_issues WHERE user_id=? AND book_id=? "
                    + "AND status<>'RETURNED'", uid, bookId) > 0) {
                throw new IllegalArgumentException("You already have \"" + title + "\" issued.");
            }
            Db.update(con, "INSERT INTO reservations (user_id, book_id, reservation_date, status) "
                    + "VALUES (?, ?, ?, 'PENDING')", uid, bookId, Timestamp.valueOf(date.atStartOfDay()));
            // Free copy and nobody ahead of you: it is held for you straight away.
            held += ReservationService.promote(con, bookId) > 0
                    && Db.count(con, "SELECT COUNT(*) FROM reservations WHERE user_id=? AND book_id=? "
                    + "AND status='APPROVED'", uid, bookId) > 0 ? 1 : 0;
        }
        return held;
    }
}

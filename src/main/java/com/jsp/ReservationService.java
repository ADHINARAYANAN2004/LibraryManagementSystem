package com.jsp;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * Reservation queue rules.
 *
 * A reservation is PENDING (waiting), APPROVED (a copy is held for the member for HOLD_DAYS days),
 * FULFILLED (the book was issued) or CANCELLED (cancelled by the member/admin or the hold expired).
 * A copy is only really taken from the shelf when the book is issued, but APPROVED holds are
 * subtracted from what other members can borrow (see LoanService.issueBook).
 * When a copy comes back, the oldest waiting reservation is approved automatically (first come, first served).
 */
public final class ReservationService {

    public static final int HOLD_DAYS = 3;

    private ReservationService() {
    }

    /** Copies of this book that are currently held by APPROVED reservations. */
    public static long heldCopies(Connection con, int bookId) throws SQLException {
        return Db.count(con, "SELECT COUNT(*) FROM reservations WHERE book_id=? AND status='APPROVED'", bookId);
    }

    /**
     * Approves waiting reservations (oldest first) while there are free copies.
     * Must run inside a transaction. Returns how many reservations were approved.
     */
    public static int promote(Connection con, int bookId) throws SQLException {
        Map<String, Object> book = Db.one(con,
                "SELECT available_copies FROM books WHERE book_id=? FOR UPDATE", bookId);
        if (book == null) {
            return 0;
        }
        long free = ((Number) book.get("available_copies")).longValue() - heldCopies(con, bookId);
        int approved = 0;
        while (free > 0) {
            Map<String, Object> next = Db.one(con,
                    "SELECT r.reservation_id FROM reservations r JOIN users u ON u.user_id=r.user_id "
                            + "WHERE r.book_id=? AND r.status='PENDING' AND u.status='ACTIVE' "
                            + "AND DATE(r.reservation_date) <= CURDATE() "
                            + "ORDER BY r.reservation_id LIMIT 1 FOR UPDATE", bookId);
            if (next == null) {
                break;
            }
            Db.update(con, "UPDATE reservations SET status='APPROVED', approved_at=NOW(), "
                            + "hold_until=DATE_ADD(CURDATE(), INTERVAL ? DAY) WHERE reservation_id=?",
                    HOLD_DAYS, next.get("reservation_id"));
            free--;
            approved++;
        }
        return approved;
    }

    /**
     * Cancels expired holds and approves waiting reservations whose date has arrived.
     * Call at the start of a request, NOT inside another transaction.
     */
    public static void housekeeping(Connection con) throws SQLException {
        Db.tx(con, c -> {
            Db.update(c, "UPDATE reservations SET status='CANCELLED' "
                    + "WHERE status='APPROVED' AND hold_until IS NOT NULL AND hold_until < CURDATE()");
            List<Map<String, Object>> books = Db.rows(c,
                    "SELECT DISTINCT book_id FROM reservations WHERE status='PENDING' ORDER BY book_id");
            for (Map<String, Object> b : books) {
                promote(c, ((Number) b.get("book_id")).intValue());
            }
            return null;
        });
    }
}

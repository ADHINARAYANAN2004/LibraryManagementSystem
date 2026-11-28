package com.jsp;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/**
 * Issue / return rules shared by the admin and member servlets.
 * Both methods must be called inside a transaction (see Db.tx).
 */
public final class LoanService {

    private LoanService() {
    }

    public static void issueBook(Connection con, int userId, int bookId,
                                 LocalDate issueDate, LocalDate dueDate) throws SQLException {
        if (userId <= 0 || bookId <= 0) {
            throw new IllegalArgumentException("User ID and Book ID must be positive.");
        }
        if (dueDate.isBefore(issueDate)) {
            throw new IllegalArgumentException("Due date cannot be before the issue date.");
        }

        Map<String, Object> user = Db.one(con, "SELECT status FROM users WHERE user_id=? FOR UPDATE", userId);
        if (user == null) {
            throw new IllegalArgumentException("User does not exist.");
        }
        if (!"ACTIVE".equals(user.get("status"))) {
            throw new IllegalArgumentException("This user is blocked.");
        }

        Map<String, Object> book = Db.one(con,
                "SELECT title, available_copies FROM books WHERE book_id=? FOR UPDATE", bookId);
        if (book == null) {
            throw new IllegalArgumentException("Book does not exist.");
        }
        String title = String.valueOf(book.get("title"));
        int available = ((Number) book.get("available_copies")).intValue();
        // Copies held for OTHER members' approved reservations cannot be issued.
        long heldForOthers = Db.count(con,
                "SELECT COUNT(*) FROM reservations WHERE book_id=? AND status='APPROVED' AND user_id<>?",
                bookId, userId);
        if (available <= 0) {
            throw new IllegalArgumentException("No copies of \"" + title + "\" are available.");
        }
        if (available - heldForOthers <= 0) {
            throw new IllegalArgumentException("All available copies of \"" + title
                    + "\" are held for members with approved reservations.");
        }

        if (Db.count(con, "SELECT COUNT(*) FROM book_issues WHERE user_id=? AND book_id=? AND status<>'RETURNED'",
                userId, bookId) > 0) {
            throw new IllegalArgumentException("This user already has \"" + title + "\" issued.");
        }
        if (Db.count(con, "SELECT COUNT(*) FROM book_issues WHERE user_id=? AND status<>'RETURNED'",
                userId) >= Library.MAX_ACTIVE_LOANS) {
            throw new IllegalArgumentException("This user already holds the maximum of "
                    + Library.MAX_ACTIVE_LOANS + " books.");
        }

        Db.update(con,
                "INSERT INTO book_issues (user_id, book_id, issue_date, due_date, status, fine_amount) "
                        + "VALUES (?, ?, ?, ?, 'ISSUED', 0.00)",
                userId, bookId, Date.valueOf(issueDate), Date.valueOf(dueDate));

        if (Db.update(con, "UPDATE books SET available_copies = available_copies - 1 "
                + "WHERE book_id=? AND available_copies > 0", bookId) != 1) {
            throw new SQLException("Unable to update book availability");
        }

        // A matching open reservation is now fulfilled.
        Db.update(con, "UPDATE reservations SET status='FULFILLED' "
                + "WHERE user_id=? AND book_id=? AND status IN ('PENDING','APPROVED')", userId, bookId);
    }

    /** Outcome of a return. */
    public static final class ReturnResult {
        public final BigDecimal fine;
        public final int promoted;   // waiting reservations approved because a copy came back
        public final String title;

        ReturnResult(BigDecimal fine, int promoted, String title) {
            this.fine = fine;
            this.promoted = promoted;
            this.title = title;
        }
    }

    /**
     * Marks an issue as returned, records the fine and approves the next waiting reservation.
     *
     * @param onlyUserId if not null, the issue must belong to this member
     */
    public static ReturnResult returnLoan(Connection con, int issueId, Integer onlyUserId) throws SQLException {
        if (issueId <= 0) {
            throw new IllegalArgumentException("Invalid issue ID.");
        }
        Map<String, Object> row = Db.one(con,
                "SELECT user_id, book_id, due_date, status FROM book_issues WHERE issue_id=? FOR UPDATE",
                issueId);
        if (row == null || (onlyUserId != null && ((Number) row.get("user_id")).intValue() != onlyUserId)) {
            throw new IllegalArgumentException("Issue record not found.");
        }
        if ("RETURNED".equals(row.get("status"))) {
            throw new IllegalArgumentException("This book has already been returned.");
        }

        int bookId = ((Number) row.get("book_id")).intValue();
        LocalDate due = ((Date) row.get("due_date")).toLocalDate();
        LocalDate today = LocalDate.now();
        long lateDays = Math.max(0, ChronoUnit.DAYS.between(due, today));
        BigDecimal fine = BigDecimal.valueOf(lateDays * Library.FINE_PER_DAY).setScale(2);

        if (Db.update(con, "UPDATE book_issues SET return_date=?, status='RETURNED', fine_amount=? "
                + "WHERE issue_id=? AND status<>'RETURNED'", Date.valueOf(today), fine, issueId) != 1) {
            throw new SQLException("Unable to update return record");
        }
        Db.update(con, "UPDATE books SET available_copies = LEAST(total_copies, available_copies + 1) "
                + "WHERE book_id=?", bookId);
        int promoted = ReservationService.promote(con, bookId);
        Map<String, Object> b = Db.one(con, "SELECT title FROM books WHERE book_id=?", bookId);
        return new ReturnResult(fine, promoted, b == null ? "" : String.valueOf(b.get("title")));
    }
}

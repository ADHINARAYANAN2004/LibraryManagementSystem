package com.jsp;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * GET  /books?search=...  : any logged-in user, list/search the catalogue.
 * POST /books             : admin only, action = add | update | delete.
 */
@WebServlet("/books")
public class Books extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private static final String COLUMNS = "book_id, title, author, category, isbn, publisher, "
            + "CAST(published_year AS UNSIGNED) AS published_year, total_copies, "
            + "available_copies, shelf_location";

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!Auth.requireLogin(req, resp)) {
            return;
        }
        String search = Params.optional(req, "search");
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM books");
        List<Object> args = new ArrayList<>();
        if (search != null) {
            sql.append(" WHERE title LIKE ? OR author LIKE ? OR category LIKE ? OR isbn LIKE ?");
            String like = "%" + search.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            for (int i = 0; i < 4; i++) {
                args.add(like);
            }
        }
        sql.append(" ORDER BY book_id DESC");
        try (Connection con = DBConnection.getConnection()) {
            JsonUtil.send(resp, 200, Db.rows(con, sql.toString(), args.toArray()));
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
            String action = Params.required(req, "action").toLowerCase();
            switch (action) {
                case "add":
                    add(req, con);
                    JsonUtil.message(resp, 200, "Book added successfully.");
                    break;
                case "update":
                    Db.tx(con, c -> {
                        update(req, c);
                        return null;
                    });
                    JsonUtil.message(resp, 200, "Book updated successfully.");
                    break;
                case "delete":
                    Db.tx(con, c -> {
                        delete(req, c);
                        return null;
                    });
                    JsonUtil.message(resp, 200, "Book deleted successfully.");
                    break;
                default:
                    JsonUtil.message(resp, 400, "Invalid action.");
            }
        } catch (IllegalArgumentException | SQLException e) {
            if (e instanceof SQLException && ((SQLException) e).getErrorCode() == 1062) {
                JsonUtil.message(resp, 409, "A book with this ISBN already exists.");
            } else {
                Api.fail(this, resp, e);
            }
        }
    }

    private static final class BookData {
        String title, author, category, isbn, publisher, shelf;
        Integer year;
        int total;
        int available;
    }

    private BookData read(HttpServletRequest req, boolean readAvailable) {
        BookData b = new BookData();
        b.title = Params.maxLen(Params.required(req, "title"), 150, "Title");
        b.author = Params.maxLen(Params.required(req, "author"), 100, "Author");
        b.category = Params.maxLen(Params.required(req, "category"), 80, "Category");
        b.isbn = Params.maxLen(Params.required(req, "isbn"), 20, "ISBN");
        b.publisher = Params.maxLen(Params.optional(req, "publisher"), 100, "Publisher");
        b.shelf = Params.maxLen(Params.optional(req, "shelf_location"), 50, "Shelf location");
        b.year = Params.optional(req, "published_year") == null ? null : Params.integer(req, "published_year");
        b.total = Params.integer(req, "total_copies");
        b.available = readAvailable ? Params.integer(req, "available_copies") : 0;

        if (b.year != null && (b.year < 1901 || b.year > 2155)) {
            throw new IllegalArgumentException("Published year must be between 1901 and 2155.");
        }
        if (b.total < 1) {
            throw new IllegalArgumentException("Total copies must be at least 1.");
        }
        if (readAvailable && (b.available < 0 || b.available > b.total)) {
            throw new IllegalArgumentException("Available copies must be between 0 and total copies.");
        }
        return b;
    }

    private void add(HttpServletRequest req, Connection con) throws SQLException {
        BookData b = read(req, true);
        try (java.sql.PreparedStatement ps = con.prepareStatement(
                "INSERT INTO books (title, author, category, isbn, publisher, published_year, "
                        + "total_copies, available_copies, shelf_location) VALUES (?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, b.title);
            ps.setString(2, b.author);
            ps.setString(3, b.category);
            ps.setString(4, b.isbn);
            ps.setString(5, b.publisher);
            if (b.year == null) {
                ps.setNull(6, Types.INTEGER);
            } else {
                ps.setInt(6, b.year);
            }
            ps.setInt(7, b.total);
            ps.setInt(8, b.available);
            ps.setString(9, b.shelf);
            ps.executeUpdate();
        }
    }

    private void update(HttpServletRequest req, Connection con) throws SQLException {
        int id = Params.integer(req, "book_id");
        BookData b = read(req, false);

        Map<String, Object> cur = Db.one(con,
                "SELECT total_copies, available_copies FROM books WHERE book_id=? FOR UPDATE", id);
        if (cur == null) {
            throw new IllegalArgumentException("Book not found.");
        }
        // Copies currently out on loan are preserved; available is derived from them.
        int issued = ((Number) cur.get("total_copies")).intValue()
                - ((Number) cur.get("available_copies")).intValue();
        if (b.total < issued) {
            throw new IllegalArgumentException("Total copies cannot be less than the " + issued
                    + " copies currently issued.");
        }
        try (java.sql.PreparedStatement ps = con.prepareStatement(
                "UPDATE books SET title=?, author=?, category=?, isbn=?, publisher=?, published_year=?, "
                        + "total_copies=?, available_copies=?, shelf_location=? WHERE book_id=?")) {
            ps.setString(1, b.title);
            ps.setString(2, b.author);
            ps.setString(3, b.category);
            ps.setString(4, b.isbn);
            ps.setString(5, b.publisher);
            if (b.year == null) {
                ps.setNull(6, Types.INTEGER);
            } else {
                ps.setInt(6, b.year);
            }
            ps.setInt(7, b.total);
            ps.setInt(8, b.total - issued);
            ps.setString(9, b.shelf);
            ps.setInt(10, id);
            ps.executeUpdate();
        }
        ReservationService.promote(con, id);
    }

    private void delete(HttpServletRequest req, Connection con) throws SQLException {
        int id = Params.integer(req, "book_id");
        if (Db.one(con, "SELECT book_id FROM books WHERE book_id=? FOR UPDATE", id) == null) {
            throw new IllegalArgumentException("Book not found.");
        }
        if (Db.count(con, "SELECT COUNT(*) FROM book_issues WHERE book_id=?", id) > 0
                || Db.count(con, "SELECT COUNT(*) FROM reservations WHERE book_id=?", id) > 0) {
            throw new IllegalArgumentException(
                    "This book has issue or reservation records and cannot be deleted.");
        }
        Db.update(con, "DELETE FROM books WHERE book_id=?", id);
    }
}

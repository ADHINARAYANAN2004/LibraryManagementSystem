package com.jsp;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Admin: list issue records, issue a book, record a return. */
@WebServlet("/IssueServlet")
public class IssueServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!Auth.requireAdmin(req, resp)) {
            return;
        }
        String sql = "SELECT bi.issue_id, bi.user_id, u.full_name AS user_name, bi.book_id, "
                + "b.title AS book_title, bi.issue_date, bi.due_date, bi.return_date, "
                + Library.statusSql("bi") + " AS status, "
                + Library.fineSql("bi") + " AS fine_amount "
                + "FROM book_issues bi JOIN users u ON u.user_id=bi.user_id "
                + "JOIN books b ON b.book_id=bi.book_id ORDER BY bi.issue_id DESC";
        try (Connection con = DBConnection.getConnection()) {
            JsonUtil.send(resp, 200, Db.rows(con, sql));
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
            if ("issue".equals(action)) {
                int userId = Params.integer(req, "user_id");
                int bookId = Params.integer(req, "book_id");
                LocalDate issueDate = Params.date(req, "issue_date");
                LocalDate dueDate = Params.date(req, "due_date");
                Db.tx(con, c -> {
                    LoanService.issueBook(c, userId, bookId, issueDate, dueDate);
                    return null;
                });
                JsonUtil.message(resp, 200, "Book issued successfully.");
            } else if ("return".equals(action)) {
                int issueId = Params.integer(req, "issue_id");
                LoanService.ReturnResult res = Db.tx(con, c -> LoanService.returnLoan(c, issueId, null));
                JsonUtil.send(resp, 200, JsonUtil.map("success", true,
                        "message", "Book returned." + (res.fine.signum() > 0 ? " Fine: Rs. " + res.fine + "." : "")
                                + (res.promoted > 0 ? " The next waiting reservation was approved." : ""),
                        "fine_amount", res.fine));
            } else {
                JsonUtil.message(resp, 400, "Invalid action.");
            }
        } catch (IllegalArgumentException | SQLException e) {
            Api.fail(this, resp, e);
        }
    }
}

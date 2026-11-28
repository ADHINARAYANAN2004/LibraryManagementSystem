package com.jsp;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Member: own borrowing history with effective status and fine. */
@WebServlet("/MyBooksServlet")
public class MyBooks extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!Auth.requireUser(req, resp)) {
            return;
        }
        String sql = "SELECT i.issue_id, b.title, b.author, i.issue_date, i.due_date, i.return_date, "
                + Library.statusSql("i") + " AS status, "
                + Library.fineSql("i") + " AS fine_amount "
                + "FROM book_issues i JOIN books b ON b.book_id=i.book_id "
                + "WHERE i.user_id=? ORDER BY i.issue_id DESC";
        try (Connection con = DBConnection.getConnection()) {
            JsonUtil.send(resp, 200, Db.rows(con, sql, Auth.userId(req)));
        } catch (SQLException e) {
            Api.fail(this, resp, e);
        }
    }
}

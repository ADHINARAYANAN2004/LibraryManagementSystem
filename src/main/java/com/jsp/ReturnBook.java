package com.jsp;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Member: return one of their own books. */
@WebServlet("/ReturnBookServlet")
public class ReturnBook extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        if (!Auth.requireUser(req, resp)) {
            return;
        }
        try (Connection con = DBConnection.getConnection()) {
            int issueId = Params.integer(req, "issue_id");
            int uid = Auth.userId(req);
            LoanService.ReturnResult res = Db.tx(con, c -> LoanService.returnLoan(c, issueId, uid));
            JsonUtil.send(resp, 200, JsonUtil.map("success", true,
                    "message", "\"" + res.title + "\" returned. Thank you!"
                            + (res.fine.signum() > 0 ? " Late fine: Rs. " + res.fine + " (pay at the library desk)." : "")
                            + (res.promoted > 0 ? " The next member in the reservation queue has been notified." : ""),
                    "fine_amount", res.fine, "promoted", res.promoted));
        } catch (IllegalArgumentException | SQLException e) {
            Api.fail(this, resp, e);
        }
    }
}

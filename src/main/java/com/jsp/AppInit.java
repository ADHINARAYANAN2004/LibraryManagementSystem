package com.jsp;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

/** On startup, converts any plain-text passwords (e.g. from the seed script) into hashes. */
@WebListener
public class AppInit implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent event) {
        ServletContext ctx = event.getServletContext();
        try (Connection con = DBConnection.getConnection()) {
            ensureSchema(con, ctx);
            int n = upgrade(con, "admins", "admin_id") + upgrade(con, "users", "user_id");
            ctx.log("Library startup: database reachable, " + n + " password(s) upgraded to hashes.");
        } catch (SQLException e) {
            ctx.log("Library startup: database NOT reachable. Check db.properties and MySQL.", e);
        }
    }

    /** Adds the columns used by the reservation queue if the database was created from an older schema. */
    private void ensureSchema(Connection con, ServletContext ctx) throws SQLException {
        String[][] columns = {
                {"hold_until", "ALTER TABLE reservations ADD COLUMN hold_until DATE NULL"},
                {"approved_at", "ALTER TABLE reservations ADD COLUMN approved_at TIMESTAMP NULL DEFAULT NULL"}
        };
        for (String[] c : columns) {
            long present = Db.count(con, "SELECT COUNT(*) FROM information_schema.columns "
                    + "WHERE table_schema=DATABASE() AND table_name='reservations' AND column_name=?", c[0]);
            if (present == 0) {
                Db.update(con, c[1]);
                ctx.log("Library startup: added reservations." + c[0]);
            }
        }
    }

    private int upgrade(Connection con, String table, String idColumn) throws SQLException {
        List<Map<String, Object>> rows = Db.rows(con, "SELECT " + idColumn + " AS id, password FROM " + table);
        int changed = 0;
        for (Map<String, Object> r : rows) {
            String stored = String.valueOf(r.get("password"));
            if (!PasswordUtil.isHashed(stored)) {
                Db.update(con, "UPDATE " + table + " SET password=? WHERE " + idColumn + "=?",
                        PasswordUtil.hash(stored), r.get("id"));
                changed++;
            }
        }
        return changed;
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        DBConnection.shutdown();
    }
}

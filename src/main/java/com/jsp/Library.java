package com.jsp;

/** Library rules and shared SQL fragments. */
public final class Library {

    public static final int FINE_PER_DAY = 5;          // rupees per overdue day
    public static final int LOAN_DAYS = 14;            // default loan period
    public static final int MAX_ACTIVE_LOANS = 5;      // books a member can hold
    public static final int MAX_OPEN_RESERVATIONS = 5; // pending/approved reservations

    private Library() {
    }

    /** Effective status of a book_issues row: ISSUED, OVERDUE or RETURNED. */
    public static String statusSql(String alias) {
        return "CASE WHEN " + alias + ".status='RETURNED' THEN 'RETURNED' "
                + "WHEN " + alias + ".due_date < CURDATE() THEN 'OVERDUE' "
                + "ELSE 'ISSUED' END";
    }

    /** Fine of a book_issues row: stored fine if returned, accrued fine otherwise. */
    public static String fineSql(String alias) {
        return "CASE WHEN " + alias + ".status='RETURNED' THEN " + alias + ".fine_amount "
                + "WHEN " + alias + ".due_date < CURDATE() THEN "
                + "DATEDIFF(CURDATE()," + alias + ".due_date)*" + FINE_PER_DAY + " "
                + "ELSE 0 END";
    }
}

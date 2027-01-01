package nl.ulso.curator.addon.bilateral;

interface BilateralMeetingMessages
{
    String date();

    String name();

    String status();

    String statusOk();

    String statusDue();

    String statusOverdue();

    String when();

    String recurrence();

    String never();

    String today();

    String tomorrow();

    String yesterday();

    String inDays(long days);

    String daysAgo(long days);

    String weeksAgo(long weeks);

    /// @return the recurrence of a meeting: every so many weeks and days; either can be 0.
    String every(int weeks, int days);
}

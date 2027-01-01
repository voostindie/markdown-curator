package nl.ulso.curator.addon.bilateral;

import jakarta.inject.Inject;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.addon.newday.NewDayAlarm;
import nl.ulso.curator.change.Changelog;
import nl.ulso.curator.query.*;

import java.time.LocalDate;
import java.util.*;

import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.DAYS;
import static java.time.temporal.ChronoUnit.WEEKS;
import static java.util.Collections.emptyMap;
import static nl.ulso.curator.addon.bilateral.BilateralMeetingRepository.FALLBACK_NEVER;
import static nl.ulso.curator.query.QueryResult.empty;
import static nl.ulso.curator.query.QueryResult.table;

@ExtensionScope
final class BilateralMeetingQuery
    implements Query
{
    private final BilateralMeetingRepository bilateralMeetingRepository;
    private final NewDayAlarm newDayAlarm;
    private final BilateralMeetingMessages messages;
    private final int duePeriodInDays;

    @Inject
    BilateralMeetingQuery(
        BilateralMeetingRepository bilateralMeetingRepository,
        NewDayAlarm newDayAlarm,
        BilateralMeetingMessages messages,
        BilateralMeetingSettings settings
    )
    {
        this.bilateralMeetingRepository = bilateralMeetingRepository;
        this.newDayAlarm = newDayAlarm;
        this.messages = messages;
        this.duePeriodInDays = settings.duePeriodInDays();
    }

    @Override
    public String name()
    {
        return "bilateral";
    }

    @Override
    public String description()
    {
        return "Outputs a table of all tracked bilateral meetings, ordered on date, oldest first.";
    }

    @Override
    public Map<String, String> supportedConfiguration()
    {
        return emptyMap();
    }

    @Override
    public boolean isImpactedBy(Changelog changelog, QueryDefinition definition)
    {
        return changelog.changesFor(BilateralRegistryUpdate.class).findFirst().isPresent()
               || newDayAlarm.didAlarmTrigger(changelog);
    }

    @Override
    public QueryResult run(QueryDefinition definition)
    {
        var meetings = bilateralMeetingRepository.resolveBilateralMeetings();
        var dateColumn = messages.date();
        var nameColumn = messages.name();
        var statusColumn = messages.status();
        var whenColumn = messages.when();
        var recurrenceColumn = messages.recurrence();
        var table = new ArrayList<Map<String, String>>(meetings.size());
        meetings.forEach((counterpart, date) ->
            table.add(Map.of(
                dateColumn, date.equals(FALLBACK_NEVER) ? messages.never() : "[[" + date + "]]",
                nameColumn, counterpart.link(),
                statusColumn, computeStatus(date, counterpart.recurrenceInDays()),
                whenColumn, computeTimeAgo(date),
                recurrenceColumn, computeRecurrence(counterpart.recurrenceInDays())
            )));
        return table.isEmpty()
               ? empty()
               : table(
                   List.of(
                       dateColumn,
                       nameColumn,
                       statusColumn,
                       whenColumn,
                       recurrenceColumn
                   ), table);
    }

    /// A meeting is overdue if there has not been one yet, or once the recurrence of the last one
    /// has passed. It is due in the configured period before that. In all other cases, all is okay.
    private String computeStatus(LocalDate date, int recurrenceInDays)
    {
        if (date.equals(FALLBACK_NEVER))
        {
            return messages.statusOverdue();
        }
        var today = LocalDate.now(systemDefault());
        if (!date.isBefore(today))
        {
            return messages.statusOk();
        }
        var days = DAYS.between(date, today);
        if (days > recurrenceInDays)
        {
            return messages.statusOverdue();
        }
        return recurrenceInDays - days < duePeriodInDays
               ? messages.statusDue()
               : messages.statusOk();
    }

    private String computeTimeAgo(LocalDate date)
    {
        if (date.equals(FALLBACK_NEVER))
        {
            return messages.never();
        }
        var today = LocalDate.now(systemDefault());
        if (date.isEqual(today))
        {
            return messages.today();
        }
        if (date.isAfter(today))
        {
            var days = DAYS.between(today, date);
            if (days == 1)
            {
                return messages.tomorrow();
            }
            else
            {
                return messages.inDays(days);
            }
        }
        var days = DAYS.between(date, today);
        if (days == 1)
        {
            return messages.yesterday();
        }
        if (days < 7)
        {
            return messages.daysAgo(days);
        }
        return messages.weeksAgo(WEEKS.between(date, today));
    }

    private String computeRecurrence(int recurrenceInDays)
    {
        return messages.every(recurrenceInDays / 7, recurrenceInDays % 7);
    }
}

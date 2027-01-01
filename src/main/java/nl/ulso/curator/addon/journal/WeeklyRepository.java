package nl.ulso.curator.addon.journal;

import java.time.LocalDate;
import java.util.Optional;

/// Keeps track of weekly journal entries.
///
/// Other extensions read weeklies through the [Journal]. This interface is public only so that their
/// change processors can require it; see [DailyRepository].
public interface WeeklyRepository
{
    Optional<Weekly> weeklyBefore(Weekly weekly);

    Optional<Weekly> weeklyAfter(Weekly weekly);

    Optional<Weekly> weeklyFor(LocalDate date);

    LocalDate firstDayOf(Weekly weekly);

    Weekly computeWeeklyFor(LocalDate date);

    int dayOfWeekNumberFor(LocalDate date);
}

package nl.ulso.curator.addon.bilateral;

import jakarta.inject.Inject;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.addon.journal.Daily;
import nl.ulso.curator.addon.journal.DailyRepository;
import nl.ulso.curator.addon.journal.Journal;
import nl.ulso.curator.change.*;

import java.time.LocalDate;
import java.util.*;

import static java.util.HashSet.newHashSet;
import static nl.ulso.curator.addon.bilateral.BilateralRegistryUpdate.BILATERAL_REGISTRY_UPDATE;
import static nl.ulso.curator.change.Change.isCreate;
import static nl.ulso.curator.change.Change.isDelete;
import static nl.ulso.curator.change.Change.isPayloadType;
import static nl.ulso.curator.change.Change.isUpdate;
import static nl.ulso.curator.change.ChangeHandler.newChangeHandler;

/// Keeps track of bilateral meetings in the journal for all counterparts.
///
/// A bilateral meeting is recognized if a line in the daily is a top-level list item that starts
/// with the configured prefix, and that same line links to a counterpart.
@ExtensionScope
final class DefaultBilateralMeetingRepository
    extends ChangeProcessorTemplate
    implements BilateralMeetingRepository
{
    /// Marks an item in the outline of the journal; not part of the configurable prefix.
    private static final String LIST_ITEM_MARKER = "- ";

    private final CounterpartRepository counterpartRepository;
    private final Journal journal;
    private final String linePrefix;
    private final Map<String, SortedSet<LocalDate>> meetings;

    @Inject
    DefaultBilateralMeetingRepository(
        CounterpartRepository counterpartRepository,
        Journal journal,
        BilateralMeetingSettings settings)
    {
        this.counterpartRepository = counterpartRepository;
        this.journal = journal;
        this.linePrefix = LIST_ITEM_MARKER + settings.meetingPrefix() + " ";
        this.meetings = new HashMap<>();
    }

    @Override
    public Set<Class<?>> consumedPayloadTypes()
    {
        return Set.of(Counterpart.class, Daily.class);
    }

    @Override
    public Set<Class<?>> producedPayloadTypes()
    {
        return Set.of(BilateralRegistryUpdate.class);
    }

    @Override
    public Set<Class<?>> requiredPayloadTypes()
    {
        return Set.of(CounterpartRepository.class, DailyRepository.class);
    }

    @Override
    public Collection<Change<?>> createChangeCollection()
    {
        return newHashSet(1);
    }

    @Override
    protected List<ChangeHandler> createChangeHandlers()
    {
        return List.of(
            newChangeHandler(
                isPayloadType(Counterpart.class).and(isCreate()),
                this::counterpartCreated
            ),
            newChangeHandler(
                isPayloadType(Counterpart.class).and(isUpdate()),
                this::counterpartUpdated
            ),
            newChangeHandler(
                isPayloadType(Counterpart.class).and(isDelete()),
                this::counterpartDeleted
            ),
            newChangeHandler(
                isPayloadType(Daily.class).and(isCreate()),
                this::dailyCreated
            ),
            newChangeHandler(
                isPayloadType(Daily.class).and(isUpdate()),
                this::dailyUpdated
            ),
            newChangeHandler(
                isPayloadType(Daily.class).and(isDelete()),
                this::dailyDeleted
            )
        );
    }

    @Override
    public void reset()
    {
        meetings.clear();
    }

    private void counterpartCreated(Change<?> change, ChangeCollector collector)
    {
        var counterpart = change.as(Counterpart.class).value();
        var name = counterpart.name();
        meetings.put(name, new TreeSet<>());
        meetings.get(name).add(FALLBACK_NEVER);
        journal.dailiesFor(name).forEach(daily ->
        {
            if (hasBilateralMeetingWith(counterpart, daily))
            {
                meetings.get(name).add(daily.date());
            }
        });
        collector.add(BILATERAL_REGISTRY_UPDATE);
    }

    private void counterpartUpdated(Change<?> change, ChangeCollector collector)
    {
        collector.add(BILATERAL_REGISTRY_UPDATE);
    }

    private void counterpartDeleted(Change<?> change, ChangeCollector collector)
    {
        meetings.remove(change.as(Counterpart.class).value().name());
        collector.add(BILATERAL_REGISTRY_UPDATE);
    }

    private void dailyCreated(Change<?> change, ChangeCollector collector)
    {
        var daily = change.as(Daily.class).value();
        counterpartRepository.counterparts().forEach(counterpart ->
        {
            if (hasBilateralMeetingWith(counterpart, daily))
            {
                meetings.get(counterpart.name()).add(daily.date());
            }
        });
        collector.add(BILATERAL_REGISTRY_UPDATE);
    }

    private void dailyUpdated(Change<?> change, ChangeCollector collector)
    {
        dailyDeleted(change, collector);
        dailyCreated(change, collector);
    }

    private void dailyDeleted(Change<?> change, ChangeCollector collector)
    {
        meetings.forEach((_, dates) ->
            dates.remove(change.as(Daily.class).value().date()));
        collector.add(BILATERAL_REGISTRY_UPDATE);
    }

    private boolean hasBilateralMeetingWith(Counterpart counterpart, Daily daily)
    {
        return daily.refersTo(counterpart.name())
               && daily.linesFor(counterpart.name()).stream()
                   .anyMatch(line -> line.startsWith(linePrefix));
    }

    @Override
    public Map<Counterpart, LocalDate> resolveBilateralMeetings()
    {
        var counterparts = counterpartRepository.counterparts();
        var result = HashMap.<Counterpart, LocalDate>newHashMap(counterparts.size());
        counterparts.forEach(counterpart ->
            result.put(counterpart, meetings.get(counterpart.name()).last()));
        return sortBilateralMeetings(result);
    }

    public static Map<Counterpart, LocalDate> sortBilateralMeetings(Map<Counterpart, LocalDate> map)
    {
        var entries = new ArrayList<>(map.entrySet());
        entries.sort(
            Map.Entry.<Counterpart, LocalDate>comparingByValue()
                .thenComparing(Map.Entry.comparingByKey()));
        var result = LinkedHashMap.<Counterpart, LocalDate>newLinkedHashMap(map.size());
        for (var entry : entries)
        {
            result.put(entry.getKey(), entry.getValue());
        }
        return result;
    }
}

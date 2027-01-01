package nl.ulso.curator.addon.bilateral;

import dagger.Binds;
import dagger.Module;
import dagger.Provides;
import dagger.multibindings.IntoSet;
import nl.ulso.curator.change.ChangeProcessor;
import nl.ulso.curator.extension.ExtensionBinding;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.query.Query;
import nl.ulso.curator.statistics.MeasurementTracker;
import nl.ulso.dictionary.Dictionary;

/// Module that tracks bilateral meetings with specific contacts - counterparts - in the journal.
///
/// [Counterpart]s are contacts in the directory with a specific marking; see
/// [CounterpartRepository]. Bilateral meetings are meetings with [Counterpart]s in the
/// [nl.ulso.curator.addon.journal.Journal] that are recognized by a special pattern; see
/// [BilateralMeetingRepository].
///
/// These are the bindings of the bilateral meeting extension; see [BilateralMeetingExtension].
@Module
abstract class BilateralMeetingModule
{
    @Provides
    @ExtensionScope
    static BilateralMeetingSettings provideBilateralMeetingSettings(Dictionary configuration)
    {
        return BilateralMeetingSettings.from(configuration);
    }

    @Binds
    abstract BilateralMeetingMessages bindBilateralMeetingMessages(
        ResourceBundleBilateralMeetingMessages messages);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindCounterpartProducer(CounterpartProducer producer);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindCounterpartProcessor(
        DefaultCounterpartRepository counterpartRegistry);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindBilateralMeetingProcessor(
        DefaultBilateralMeetingRepository bilateralMeetingRegistry);

    @Binds
    abstract CounterpartRepository bindAttendeeRegistry(
        DefaultCounterpartRepository counterpartRegistry);

    @Binds
    abstract BilateralMeetingRepository bindBilateralMeetingRegistry(
        DefaultBilateralMeetingRepository bilateralMeetingRegistry);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract Query bindBilateralMeetingQuery(BilateralMeetingQuery bilateralMeetingQuery);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract MeasurementTracker bindMeasurementTracker(
        DefaultCounterpartRepository counterpartRegistry);
}

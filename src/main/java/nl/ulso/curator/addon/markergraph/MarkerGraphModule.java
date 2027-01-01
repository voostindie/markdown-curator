package nl.ulso.curator.addon.markergraph;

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

/// Module that extracts a graph from the journal; see [MarkerGraph] for what's in it.
///
/// The [GraphMarkerProducer] selects the markers for the graph. The [DefaultMarkerGraph] combines
/// them with the dailies in the journal to find the edges. The [NodeFactory] creates nodes from
/// documents, but only when they are needed.
///
/// These are the bindings of the marker graph extension; see [MarkerGraphExtension].
@Module
abstract class MarkerGraphModule
{
    @Provides
    @ExtensionScope
    static MarkerGraphSettings provideMarkerGraphSettings(Dictionary configuration)
    {
        return MarkerGraphSettings.from(configuration);
    }

    @Binds
    abstract MarkerGraph bindMarkerGraph(DefaultMarkerGraph graph);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindGraphMarkerProducer(GraphMarkerProducer producer);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindMarkerGraphProcessor(DefaultMarkerGraph graph);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract MeasurementTracker bindMarkerGraphTracker(DefaultMarkerGraph graph);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract Query bindMarkerGraphQuery(MarkerGraphQuery query);
}

package nl.ulso.curator.addon.markergraph;

import jakarta.inject.Inject;
import nl.ulso.curator.addon.journal.Marker;
import nl.ulso.curator.change.EntityTransformer;
import nl.ulso.curator.extension.ExtensionScope;

import java.util.Optional;

/// Selects the markers for the graph: those that have the front matter property `include-in-graph`
/// set to `true`.
@ExtensionScope
final class GraphMarkerProducer
    extends EntityTransformer<Marker, GraphMarker>
{
    private static final String INCLUDE_IN_GRAPH = "include-in-graph";

    @Inject
    GraphMarkerProducer()
    {
    }

    @Override
    protected Class<Marker> sourceClass()
    {
        return Marker.class;
    }

    @Override
    protected Class<GraphMarker> targetClass()
    {
        return GraphMarker.class;
    }

    @Override
    protected Optional<GraphMarker> transform(Marker marker)
    {
        return marker.settings().bool(INCLUDE_IN_GRAPH, false)
               ? Optional.of(new GraphMarker(marker.name()))
               : Optional.empty();
    }
}

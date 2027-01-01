package nl.ulso.curator.addon.markergraph;

import nl.ulso.curator.change.Change;

/// Published by the [MarkerGraph], at most once per run, if its nodes or edges changed.
record MarkerGraphUpdate()
{
    static final Change<?> MARKER_GRAPH_UPDATE =
        Change.update(new MarkerGraphUpdate(), MarkerGraphUpdate.class);
}

package nl.ulso.curator.addon.markergraph;

import java.time.LocalDate;
import java.util.*;

import static java.util.Collections.unmodifiableSet;

/// Keeps track of edges and where they come from.
///
/// The same edge can have many origins: two documents are often mentioned together on different
/// days, or with different markers. An edge exists for as long as it has at least one origin. By
/// administering edges per origin, everything that changes in the journal can be processed in
/// isolation.
final class EdgeRegistry
{
    private final Map<Origin, Set<Edge>> edgesByOrigin = new HashMap<>();
    private final Map<Edge, Integer> originCounts = new HashMap<>();
    private final Map<String, Set<String>> neighbors = new HashMap<>();

    /// Where edges come from: the lines with a specific marker on a specific day in the journal.
    record Origin(LocalDate date, String markerName)
    {
    }

    /// Replaces all edges from an origin. If the new set is empty, the origin is forgotten.
    ///
    /// @return the edges that appeared or disappeared as a result.
    Set<Edge> replace(Origin origin, Set<Edge> newEdges)
    {
        var previous = newEdges.isEmpty()
                       ? edgesByOrigin.remove(origin)
                       : edgesByOrigin.put(origin, Set.copyOf(newEdges));
        var oldEdges = previous == null ? Set.<Edge>of() : previous;
        var changes = new HashSet<Edge>();
        newEdges.stream()
            .filter(edge -> !oldEdges.contains(edge) && addOriginTo(edge))
            .forEach(changes::add);
        oldEdges.stream()
            .filter(edge -> !newEdges.contains(edge) && removeOriginFrom(edge))
            .forEach(changes::add);
        return changes;
    }

    /// Removes all edges that come from lines with the given marker, on any day.
    ///
    /// @return the edges that disappeared as a result.
    Set<Edge> removeMarker(String markerName)
    {
        var changes = new HashSet<Edge>();
        edgesByOrigin.keySet().stream()
            .filter(origin -> origin.markerName().equals(markerName))
            .toList()
            .forEach(origin -> changes.addAll(replace(origin, Set.of())));
        return changes;
    }

    /// @return `true` if the edge is new.
    private boolean addOriginTo(Edge edge)
    {
        if (originCounts.merge(edge, 1, Integer::sum) > 1)
        {
            return false;
        }
        neighbors.computeIfAbsent(edge.first(), _ -> new HashSet<>()).add(edge.second());
        neighbors.computeIfAbsent(edge.second(), _ -> new HashSet<>()).add(edge.first());
        return true;
    }

    /// @return `true` if the edge is gone.
    private boolean removeOriginFrom(Edge edge)
    {
        if (originCounts.computeIfPresent(edge, (_, count) -> count > 1 ? count - 1 : null) != null)
        {
            return false;
        }
        removeNeighbor(edge.first(), edge.second());
        removeNeighbor(edge.second(), edge.first());
        return true;
    }

    private void removeNeighbor(String name, String neighbor)
    {
        neighbors.computeIfPresent(name, (_, names) ->
        {
            names.remove(neighbor);
            return names.isEmpty() ? null : names;
        });
    }

    Set<String> neighborsOf(String name)
    {
        return unmodifiableSet(neighbors.getOrDefault(name, Set.of()));
    }

    Set<Edge> edges()
    {
        return unmodifiableSet(originCounts.keySet());
    }

    void clear()
    {
        edgesByOrigin.clear();
        originCounts.clear();
        neighbors.clear();
    }
}

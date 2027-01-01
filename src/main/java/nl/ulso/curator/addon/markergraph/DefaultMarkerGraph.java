package nl.ulso.curator.addon.markergraph;

import jakarta.inject.Inject;
import nl.ulso.curator.addon.journal.*;
import nl.ulso.curator.change.*;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.statistics.MeasurementCollector;
import nl.ulso.curator.statistics.MeasurementTracker;
import nl.ulso.curator.vault.Document;
import nl.ulso.curator.addon.markergraph.EdgeRegistry.Origin;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Stream;

import static java.text.Normalizer.Form.NFC;
import static java.text.Normalizer.normalize;
import static java.util.HashSet.newHashSet;
import static java.util.stream.Collectors.toCollection;
import static nl.ulso.curator.change.Change.*;
import static nl.ulso.curator.change.ChangeHandler.newChangeHandler;
import static nl.ulso.curator.vault.InternalLinkFinder.extractInternalLinkTargetNamesFrom;
import static nl.ulso.curator.addon.markergraph.Edge.edgeBetween;
import static nl.ulso.curator.addon.markergraph.MarkerGraphUpdate.MARKER_GRAPH_UPDATE;

/// Builds the graph, one change at a time.
///
/// Only edges are kept, between the _names_ of documents, whether these documents are in the graph
/// or not. Nodes are created from the vault when the graph is read; see [NodeFactory]. That's also
/// when edges to documents that aren't in the graph are left out. So, documents can come and go
/// without affecting the edges, and documents that are never referred to take up no space.
///
/// Changes to documents only matter here to signal that the graph looks different. In a changelog
/// they always precede the changes to dailies and markers, which are derived from them.
///
/// When a marker is added, the dailies that refer to it come from the [Journal]. This processor
/// requires the [DailyRepository], so the journal is always up to date by then.
@ExtensionScope
final class DefaultMarkerGraph
    extends ChangeProcessorTemplate
    implements MarkerGraph, MeasurementTracker
{
    private final Journal journal;
    private final NodeFactory nodeFactory;
    private final Set<String> markerNames;
    private final EdgeRegistry edgeRegistry;

    @Inject
    DefaultMarkerGraph(Journal journal, NodeFactory nodeFactory)
    {
        this.journal = journal;
        this.nodeFactory = nodeFactory;
        this.markerNames = new HashSet<>();
        this.edgeRegistry = new EdgeRegistry();
    }

    @Override
    public Set<Class<?>> consumedPayloadTypes()
    {
        return Set.of(Document.class, GraphMarker.class, Daily.class);
    }

    @Override
    public Set<Class<?>> producedPayloadTypes()
    {
        return Set.of(MarkerGraphUpdate.class);
    }

    @Override
    public Set<Class<?>> requiredPayloadTypes()
    {
        return Set.of(DailyRepository.class);
    }

    /// Collect the changes in a set so that there's at most one update in the changelog.
    @Override
    protected Collection<Change<?>> createChangeCollection()
    {
        return newHashSet(1);
    }

    /// There is no handler for updates to markers: a [GraphMarker] is no more than a name.
    @Override
    protected List<ChangeHandler> createChangeHandlers()
    {
        return List.of(
            newChangeHandler(
                isPayloadType(Document.class).and(isCreate().or(isDelete())),
                this::documentCreatedOrDeleted
            ),
            newChangeHandler(
                isPayloadType(Document.class).and(isUpdate()),
                this::documentUpdated
            ),
            newChangeHandler(
                isPayloadType(GraphMarker.class).and(isCreate()),
                this::markerCreated
            ),
            newChangeHandler(
                isPayloadType(GraphMarker.class).and(isDelete()),
                this::markerDeleted
            ),
            newChangeHandler(
                isPayloadType(Daily.class).and(isCreateOrUpdate()),
                this::dailyCreatedOrUpdated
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
        markerNames.clear();
        edgeRegistry.clear();
    }

    private void documentCreatedOrDeleted(Change<?> change, ChangeCollector collector)
    {
        var document = change.as(Document.class).value();
        if (isConnected(document) && nodeFactory.createNode(document).isPresent())
        {
            collector.add(MARKER_GRAPH_UPDATE);
        }
    }

    /// Most changes to documents don't change how they are drawn.
    private void documentUpdated(Change<?> change, ChangeCollector collector)
    {
        var documentChange = change.as(Document.class);
        if (isConnected(documentChange.newValue())
            && !nodeFactory.createNode(documentChange.oldValue())
                .equals(nodeFactory.createNode(documentChange.newValue())))
        {
            collector.add(MARKER_GRAPH_UPDATE);
        }
    }

    private boolean isConnected(Document document)
    {
        return !edgeRegistry.neighborsOf(document.name()).isEmpty();
    }

    private void markerCreated(Change<?> change, ChangeCollector collector)
    {
        var markerName = change.as(GraphMarker.class).value().name();
        markerNames.add(markerName);
        journal.dailiesFor(markerName).forEach(daily ->
            replaceEdges(daily.date(), markerName, findEdges(daily, markerName), collector));
    }

    private void markerDeleted(Change<?> change, ChangeCollector collector)
    {
        var markerName = change.as(GraphMarker.class).value().name();
        markerNames.remove(markerName);
        publishUpdateIfVisible(edgeRegistry.removeMarker(markerName), collector);
    }

    private void dailyCreatedOrUpdated(Change<?> change, ChangeCollector collector)
    {
        var daily = change.as(Daily.class).value();
        markerNames.forEach(markerName ->
            replaceEdges(daily.date(), markerName, findEdges(daily, markerName), collector));
    }

    private void dailyDeleted(Change<?> change, ChangeCollector collector)
    {
        var date = change.as(Daily.class).value().date();
        markerNames.forEach(markerName ->
            replaceEdges(date, markerName, Set.of(), collector));
    }

    private void replaceEdges(
        LocalDate date, String markerName, Set<Edge> edges, ChangeCollector collector)
    {
        publishUpdateIfVisible(
            edgeRegistry.replace(new Origin(date, markerName), edges), collector);
    }

    /// Most changes to the journal have no effect on the edges, or only on edges that are not
    /// visible. These don't lead to an update.
    private void publishUpdateIfVisible(Set<Edge> changes, ChangeCollector collector)
    {
        if (changes.stream().anyMatch(this::isVisible))
        {
            collector.add(MARKER_GRAPH_UPDATE);
        }
    }

    private boolean isVisible(Edge edge)
    {
        return nodeFactory.hasNode(edge.first()) && nodeFactory.hasNode(edge.second());
    }

    private Set<Edge> findEdges(Daily daily, String markerName)
    {
        if (!daily.refersTo(markerName))
        {
            return Set.of();
        }
        var edges = new HashSet<Edge>();
        for (var sourceName : journal.referencedDocumentsIn(List.of(daily)))
        {
            daily.markedLinesFor(sourceName, Set.of(markerName), false).values().stream()
                .flatMap(Collection::stream)
                .flatMap(line -> extractInternalLinkTargetNamesFrom(line.line()).stream())
                .map(DefaultMarkerGraph::normalizeName)
                .filter(targetName -> !targetName.equals(normalizeName(sourceName)))
                .filter(targetName -> !targetName.equals(markerName))
                .forEach(targetName ->
                    edges.add(edgeBetween(normalizeName(sourceName), targetName)));
        }
        return edges;
    }

    /// The vault stores the names of documents in NFC, but links in text can be in any form. For
    /// example, "é" can also be an "e" plus a combining accent.
    private static String normalizeName(String name)
    {
        return normalize(name, NFC);
    }

    @Override
    public Optional<Node> nodeNamed(String documentName)
    {
        return nodeFactory.createNode(documentName);
    }

    @Override
    public SortedSet<Node> neighborsOf(Node node)
    {
        return edgeRegistry.neighborsOf(node.name()).stream()
            .flatMap(name -> nodeFactory.createNode(name).stream())
            .collect(toCollection(TreeSet::new));
    }

    /// Only documents that are connected count as nodes.
    @Override
    public void collectMeasurements(MeasurementCollector collector)
    {
        var visibleEdges = edgeRegistry.edges().stream().filter(this::isVisible).toList();
        collector.total(Node.class, visibleEdges.stream()
            .flatMap(edge -> Stream.of(edge.first(), edge.second()))
            .distinct()
            .count());
        collector.total(Edge.class, visibleEdges.size());
    }
}

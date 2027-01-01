package nl.ulso.curator.addon.markergraph;

import jakarta.inject.Inject;
import nl.ulso.curator.change.Changelog;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.query.*;
import nl.ulso.curator.vault.Document;

import java.util.Map;
import java.util.Set;

import static java.lang.Math.max;
import static java.text.Normalizer.Form.NFC;
import static java.text.Normalizer.normalize;
import static nl.ulso.curator.query.QueryResult.error;
import static nl.ulso.curator.query.QueryResult.string;

/// Draws the part of the [MarkerGraph] around a document.
@ExtensionScope
final class MarkerGraphQuery
    implements Query
{
    private final MarkerGraph graph;

    @Inject
    MarkerGraphQuery(MarkerGraph graph)
    {
        this.graph = graph;
    }

    @Override
    public String name()
    {
        return "graph";
    }

    @Override
    public String description()
    {
        return "Generates a Mermaid graph of a document and the documents it is connected to " +
               "through markers in the journal.";
    }

    @Override
    public Map<String, String> supportedConfiguration()
    {
        return Map.of(
            "document", "Name of the document to start with; defaults to the current document.",
            "depth", "Number of edges to follow from the document; defaults to 1.",
            "exclude", "List of node types to exclude from the graph; defaults to empty."
        );
    }

    /// The selected document is always drawn, even if it has no edges. The graph doesn't signal
    /// changes to such documents, hence the separate check.
    @Override
    public boolean isImpactedBy(Changelog changelog, QueryDefinition definition)
    {
        var documentName = normalize(resolveDocumentName(definition), NFC);
        return changelog.changesFor(MarkerGraphUpdate.class).findAny().isPresent()
               || changelog.changesFor(Document.class)
                   .anyMatch(change -> change.value().name().equals(documentName));
    }

    @Override
    public QueryResult run(QueryDefinition definition)
    {
        var configuration = definition.configuration();
        var documentName = resolveDocumentName(definition);
        var depth = max(configuration.integer("depth", 1), 0);
        var excludedTypeNames = Set.copyOf(configuration.listOfStrings("exclude"));
        return graph.nodeNamed(documentName)
            .map(seed -> string(new MermaidDiagram(graph, seed, depth, excludedTypeNames).render()))
            .orElseGet(() -> error("No graph available."));
    }

    private static String resolveDocumentName(QueryDefinition definition)
    {
        return definition.configuration().string("document", definition.document().name());
    }
}

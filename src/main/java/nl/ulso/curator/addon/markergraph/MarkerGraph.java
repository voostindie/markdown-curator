package nl.ulso.curator.addon.markergraph;

import java.util.Optional;
import java.util.SortedSet;

/// Graph of documents in the vault, connected through marked lines in the journal.
///
/// This graph is **not** built from all documents and the links between them. There are several
/// reasons for that, all relating to the fact that the curator uses queries to generate new output
/// within documents:
///
/// - Without query output, there often aren't many links, or any links at all. A document can be
/// built up from queries only. The curator looks at content **without** query output. So, there are
/// few links in the content, and therefore few relations to discover.
/// - With query output, there are often too many links. They're also not stable. Take the
/// `timeline` query as an example. Because it generates the context for each item in the journal,
/// it might include much more than is needed. Also, the query limits the number of results. If the
/// limit is reached, every new entry pushes out the oldest one. That makes the links unstable.
///
/// So, what's in the graph?
///
/// - **Nodes** are documents in one of the folders for which a [NodeType] is configured.
/// - **Edges** come from marked lines in the journal: a line that refers to a document, with a line
/// directly below it that has a marker and that links to other documents. Only markers that are
/// selected for the graph in their front matter count; see [GraphMarker]. Edges have no direction.
///
/// Whenever something changes to the edges, or to the nodes they connect, a [MarkerGraphUpdate] is
/// published. Changes to nodes without edges are not signaled.
interface MarkerGraph
{
    /// @return the node for the document with the given name, if that document is in the graph.
    Optional<Node> nodeNamed(String documentName);

    /// @return all nodes that share an edge with the given node, in their natural order.
    SortedSet<Node> neighborsOf(Node node);
}

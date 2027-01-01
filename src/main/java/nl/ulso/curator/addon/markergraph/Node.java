package nl.ulso.curator.addon.markergraph;

import java.util.Comparator;
import java.util.Optional;

import static java.util.Comparator.comparing;

/// Represents a single document in the graph.
///
/// A node holds everything that's needed to draw it, and nothing else. So, if the node for a
/// document is equal to the one before it, then the change to the document is irrelevant here.
///
/// Nodes are created when needed and not stored; see [NodeFactory].
///
/// @param name          Name of the document.
/// @param sortableTitle Title of the document to sort on.
/// @param type          Type of the node.
/// @param style         Mermaid style of the node, if it has any.
record Node(String name, String sortableTitle, NodeType type, Optional<String> style)
    implements Comparable<Node>
{
    /// Titles are not unique, names are.
    private static final Comparator<Node> ORDER =
        comparing(Node::sortableTitle).thenComparing(Node::name);

    @Override
    public int compareTo(Node other)
    {
        return ORDER.compare(this, other);
    }
}

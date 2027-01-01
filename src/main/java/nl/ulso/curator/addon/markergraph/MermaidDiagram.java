package nl.ulso.curator.addon.markergraph;

import java.util.*;

import static java.util.stream.Collectors.joining;
import static nl.ulso.hash.ShortHasher.shortHashOf;

/// Draws the part of a graph around a seed node as a Mermaid diagram.
///
/// The output is stable: the same graph always leads to the same diagram.
final class MermaidDiagram
{
    private static final String INDENT = "    ";

    private final SequencedSet<Node> nodes;
    private final List<Line> lines;

    /// A line in the diagram; the visualization of an [Edge].
    private record Line(Node from, Node to)
    {
    }

    /// @param graph             Graph to draw.
    /// @param seed              Node to start with; always drawn, even if its type is excluded.
    /// @param depth             Number of edges to follow from the seed.
    /// @param excludedTypeNames Names of the types of nodes to leave out.
    MermaidDiagram(MarkerGraph graph, Node seed, int depth, Set<String> excludedTypeNames)
    {
        this.nodes = new LinkedHashSet<>();
        this.lines = new ArrayList<>();
        nodes.add(seed);
        collect(graph, depth, excludedTypeNames);
    }

    /// Collects nodes and lines breadth first, one level at a time. Every edge is drawn once, by
    /// skipping the nodes that were expanded already.
    private void collect(MarkerGraph graph, int depth, Set<String> excludedTypeNames)
    {
        var expanded = new HashSet<Node>();
        var level = List.copyOf(nodes);
        for (var i = 0; i < depth && !level.isEmpty(); i++)
        {
            var nextLevel = new ArrayList<Node>();
            for (var node : level)
            {
                expanded.add(node);
                graph.neighborsOf(node).stream()
                    .filter(neighbor -> !expanded.contains(neighbor))
                    .filter(neighbor -> !excludedTypeNames.contains(neighbor.type().name()))
                    .forEach(neighbor ->
                    {
                        lines.add(new Line(node, neighbor));
                        if (nodes.add(neighbor))
                        {
                            nextLevel.add(neighbor);
                        }
                    });
            }
            level = nextLevel;
        }
    }

    String render()
    {
        var classNames = resolveClassNames();
        var builder = new StringBuilder("```mermaid\ngraph LR\n");
        classNames.forEach((style, className) ->
            appendLine(builder, "classDef " + className + " " + style));
        nodes.forEach(node -> appendLine(builder, render(node, classNames)));
        lines.forEach(line ->
            appendLine(builder, idOf(line.from()) + " --- " + idOf(line.to())));
        // This class turns nodes into actual links in Obsidian.
        var ids = nodes.stream().map(MermaidDiagram::idOf).sorted().collect(joining(","));
        appendLine(builder, "class " + ids + " internal-link");
        return builder.append("```\n").toString();
    }

    /// @return the names of the Mermaid classes for all styles in use, by style.
    private SortedMap<String, String> resolveClassNames()
    {
        var classNames = new TreeMap<String, String>();
        nodes.stream()
            .flatMap(node -> node.style().stream())
            .sorted()
            .forEach(style -> classNames.putIfAbsent(style, "c" + (classNames.size() + 1)));
        return classNames;
    }

    private static String render(Node node, Map<String, String> classNames)
    {
        var className = node.style().map(style -> ":::" + classNames.get(style)).orElse("");
        var label = node.name().replace("\"", "#quot;");
        var shape = node.type().shape();
        // Rectangles are the default.
        var shapeSetting = shape == Shape.RECTANGLE ? "" : ", shape: " + shape.mermaidName();
        return idOf(node) + className + "@{label: \"" + label + "\"" + shapeSetting + "}";
    }

    private static String idOf(Node node)
    {
        return shortHashOf(node.name());
    }

    private static void appendLine(StringBuilder builder, String line)
    {
        builder.append(INDENT).append(line).append("\n");
    }
}

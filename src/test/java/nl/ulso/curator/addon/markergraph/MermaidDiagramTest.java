package nl.ulso.curator.addon.markergraph;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.*;

import static java.util.stream.Collectors.toCollection;
import static nl.ulso.curator.addon.markergraph.Edge.edgeBetween;
import static nl.ulso.hash.ShortHasher.shortHashOf;
import static org.assertj.core.api.Assertions.assertThat;

class MermaidDiagramTest
{
    private static final NodeType PROJECT = type("project", Shape.RECTANGLE);
    private static final NodeType CONTACT = type("contact", Shape.STADIUM);

    private final Node a = new Node("A", "A", PROJECT, Optional.of("stroke:red"));
    private final Node b = new Node("B", "B", CONTACT, Optional.empty());
    private final Node c = new Node("C", "C", PROJECT, Optional.of("stroke:blue"));
    private final Node d = new Node("D", "D", PROJECT, Optional.of("stroke:red"));

    /// A triangle of A, B and C, with D connected to C.
    private final MarkerGraph graph = new StubGraph(
        List.of(a, b, c, d),
        edgeBetween("A", "B"), edgeBetween("A", "C"), edgeBetween("B", "C"), edgeBetween("C", "D"));

    @Test
    void seedWithoutDepthIsDrawnAlone()
    {
        assertThat(render(b, 0)).isEqualTo("""
            ```mermaid
            graph LR
                %1$s@{label: "B", shape: stadium}
                class %1$s internal-link
            ```
            """.formatted(shortHashOf("B")));
    }

    @Test
    void depthLimitsTheDiagram()
    {
        assertThat(lines(render(a, 1))).containsExactly(line(a, b), line(a, c));
        assertThat(lines(render(a, 2)))
            .containsExactly(line(a, b), line(a, c), line(b, c), line(c, d));
    }

    @Test
    void cyclesEndAndEveryEdgeIsDrawnOnce()
    {
        assertThat(lines(render(d, Integer.MAX_VALUE)))
            .containsExactly(line(d, c), line(c, a), line(c, b), line(a, b));
    }

    @Test
    void excludedTypesAreNotFollowed()
    {
        assertThat(lines(render(b, 5, "project"))).isEmpty();
        assertThat(lines(render(a, 5, "contact"))).containsExactly(line(a, c), line(c, d));
        assertThat(render(a, 0, "project")).contains("label: \"A\"");
    }

    @Test
    void nodesWithTheSameStyleShareOneClass()
    {
        assertThat(render(a, 2))
            .containsOnlyOnce("classDef c1 stroke:blue\n")
            .containsOnlyOnce("classDef c2 stroke:red\n")
            .contains(shortHashOf("A") + ":::c2@{")
            .contains(shortHashOf("B") + "@{")
            .contains(shortHashOf("C") + ":::c1@{")
            .contains(shortHashOf("D") + ":::c2@{");
    }

    @Test
    void quotesInLabelsAreEscaped()
    {
        var node = new Node("The \"Big\" One", "The \"Big\" One", PROJECT, Optional.empty());
        assertThat(new MermaidDiagram(new StubGraph(List.of(node)), node, 1, Set.of()).render())
            .contains("{label: \"The #quot;Big#quot; One\"}");
    }

    private String render(Node seed, int depth, String... excludedTypeNames)
    {
        return new MermaidDiagram(graph, seed, depth, Set.of(excludedTypeNames)).render();
    }

    private static List<String> lines(String diagram)
    {
        return diagram.lines().map(String::strip).filter(line -> line.contains(" --- ")).toList();
    }

    private static String line(Node from, Node to)
    {
        return shortHashOf(from.name()) + " --- " + shortHashOf(to.name());
    }

    private static NodeType type(String name, Shape shape)
    {
        return new NodeType(name, name, shape, Optional.empty(), Map.of(), Optional.empty());
    }

    private static final class StubGraph
        implements MarkerGraph
    {
        private final Map<String, Node> nodes = new HashMap<>();
        private final EdgeRegistry registry = new EdgeRegistry();

        StubGraph(List<Node> nodes, Edge... edges)
        {
            nodes.forEach(node -> this.nodes.put(node.name(), node));
            registry.replace(new EdgeRegistry.Origin(LocalDate.EPOCH, "VIP"), Set.of(edges));
        }

        @Override
        public Optional<Node> nodeNamed(String documentName)
        {
            return Optional.ofNullable(nodes.get(documentName));
        }

        @Override
        public SortedSet<Node> neighborsOf(Node node)
        {
            return registry.neighborsOf(node.name()).stream()
                .map(nodes::get)
                .collect(toCollection(TreeSet::new));
        }
    }
}

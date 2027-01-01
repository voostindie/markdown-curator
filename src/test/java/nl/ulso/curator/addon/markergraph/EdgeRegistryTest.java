package nl.ulso.curator.addon.markergraph;

import nl.ulso.curator.addon.markergraph.EdgeRegistry.Origin;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;

import static nl.ulso.curator.addon.markergraph.Edge.edgeBetween;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EdgeRegistryTest
{
    private static final Origin MONDAY = new Origin(LocalDate.of(2026, 12, 28), "VIP");
    private static final Origin TUESDAY = new Origin(LocalDate.of(2026, 12, 29), "VIP");
    private static final Edge AB = edgeBetween("A", "B");
    private static final Edge BC = edgeBetween("B", "C");

    private final EdgeRegistry registry = new EdgeRegistry();

    @Test
    void edgesHaveNoDirection()
    {
        assertThat(edgeBetween("B", "A")).isEqualTo(AB);
    }

    @Test
    void edgesConnectDifferentDocuments()
    {
        assertThatThrownBy(() -> edgeBetween("A", "A"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void newEdgeMakesNeighborsOfBothEnds()
    {
        assertThat(registry.replace(MONDAY, Set.of(AB, BC))).containsExactlyInAnyOrder(AB, BC);
        assertThat(registry.neighborsOf("A")).containsExactly("B");
        assertThat(registry.neighborsOf("B")).containsExactlyInAnyOrder("A", "C");
        assertThat(registry.neighborsOf("D")).isEmpty();
    }

    @Test
    void edgeExistsUntilItsLastOriginIsGone()
    {
        registry.replace(MONDAY, Set.of(AB));
        assertThat(registry.replace(TUESDAY, Set.of(AB))).isEmpty();
        assertThat(registry.replace(MONDAY, Set.of())).isEmpty();
        assertThat(registry.edges()).containsExactly(AB);
        assertThat(registry.replace(TUESDAY, Set.of())).containsExactly(AB);
        assertThat(registry.edges()).isEmpty();
        assertThat(registry.neighborsOf("A")).isEmpty();
    }

    @Test
    void onlyDifferencesAreReported()
    {
        registry.replace(MONDAY, Set.of(AB));
        assertThat(registry.replace(MONDAY, Set.of(AB))).isEmpty();
        assertThat(registry.replace(MONDAY, Set.of(BC))).containsExactlyInAnyOrder(AB, BC);
        assertThat(registry.edges()).containsExactly(BC);
    }

    @Test
    void removingMarkerKeepsEdgesFromOtherMarkers()
    {
        registry.replace(MONDAY, Set.of(AB, BC));
        registry.replace(TUESDAY, Set.of(BC));
        registry.replace(new Origin(MONDAY.date(), "Context"), Set.of(AB));
        assertThat(registry.removeMarker("VIP")).containsExactly(BC);
        assertThat(registry.edges()).containsExactly(AB);
        assertThat(registry.removeMarker("VIP")).isEmpty();
    }

    @Test
    void clearForgetsEverything()
    {
        registry.replace(MONDAY, Set.of(AB));
        registry.clear();
        assertThat(registry.edges()).isEmpty();
        assertThat(registry.neighborsOf("A")).isEmpty();
        assertThat(registry.replace(MONDAY, Set.of(AB))).containsExactly(AB);
    }
}

package nl.ulso.curator.addon.markergraph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class ShapeTest
{
    /// This also proves that all names are unique.
    @ParameterizedTest
    @EnumSource
    void shapeIsFoundByItsNameInMermaid(Shape shape)
    {
        assertThat(Shape.named(shape.mermaidName())).contains(shape);
    }

    @Test
    void unknownShapeIsNotFound()
    {
        assertThat(Shape.named("blob")).isEmpty();
        assertThat(Shape.named("HEXAGON")).isEmpty();
    }
}

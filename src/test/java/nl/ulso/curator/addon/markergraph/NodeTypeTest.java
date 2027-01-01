package nl.ulso.curator.addon.markergraph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Map;
import java.util.Optional;

import static nl.ulso.dictionary.Dictionary.emptyDictionary;
import static nl.ulso.dictionary.Dictionary.yamlDictionary;
import static org.assertj.core.api.Assertions.assertThat;

class NodeTypeTest
{
    private static final Map<String, String> STYLES =
        Map.of("open", "stroke:green", "1", "stroke:blue", "true", "stroke:red");

    @ParameterizedTest
    @CsvSource(textBlock = """
        status: open, stroke:green
        status: 1, stroke:blue
        status: true, stroke:red
        status: closed, stroke:purple
        other: open, stroke:purple
        """)
    void valueOfPropertySelectsStyle(String frontMatter, String style)
    {
        var type = type(Optional.of("status"), Optional.of("stroke:purple"));
        assertThat(type.styleFor(yamlDictionary(frontMatter))).contains(style);
    }

    @Test
    void withoutDefaultThereMightBeNoStyle()
    {
        var type = type(Optional.of("status"), Optional.empty());
        assertThat(type.styleFor(yamlDictionary("status: open"))).contains("stroke:green");
        assertThat(type.styleFor(yamlDictionary("status: closed"))).isEmpty();
        assertThat(type.styleFor(emptyDictionary())).isEmpty();
    }

    @Test
    void withoutPropertyTheDefaultApplies()
    {
        var type = type(Optional.empty(), Optional.of("stroke:purple"));
        assertThat(type.styleFor(yamlDictionary("status: open"))).contains("stroke:purple");
    }

    private static NodeType type(Optional<String> styleProperty, Optional<String> defaultStyle)
    {
        return new NodeType(
            "project", "Projects", Shape.RECTANGLE, styleProperty, STYLES, defaultStyle);
    }
}

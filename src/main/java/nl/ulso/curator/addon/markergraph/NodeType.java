package nl.ulso.curator.addon.markergraph;

import nl.ulso.dictionary.Dictionary;

import java.util.Map;
import java.util.Optional;

/// Represents the type of nodes, linked to a folder in the root of the vault.
///
/// Nodes can be styled individually, based on the value of a front matter property of the
/// underlying document.
///
/// @param name          Name of the type.
/// @param folder        Name of the folder in the root of the vault that holds these documents.
/// @param shape         Shape of the nodes.
/// @param styleProperty Front matter property that selects the style of a node, if any.
/// @param styles        Mermaid styles, by value of the front matter property.
/// @param defaultStyle  Mermaid style if the front matter property doesn't select one, if any.
record NodeType(
    String name,
    String folder,
    Shape shape,
    Optional<String> styleProperty,
    Map<String, String> styles,
    Optional<String> defaultStyle)
{
    Optional<String> styleFor(Dictionary frontMatter)
    {
        return styleProperty
            .flatMap(frontMatter::getProperty)
            .map(value -> styles.get(value.toString()))
            .or(() -> defaultStyle);
    }
}

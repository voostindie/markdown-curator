package nl.ulso.curator.addon.markergraph;

import nl.ulso.dictionary.Dictionary;

import java.util.*;

import static java.util.Collections.unmodifiableMap;
import static nl.ulso.curator.addon.markergraph.MarkerGraphExtensionFactory.*;

/// Settings of the marker graph extension; see [MarkerGraphExtensionFactory]. Package-private: the
/// extension receives its raw configuration, and [MarkerGraphModule] turns it into settings.
///
/// @param archivedStyle Mermaid style of archived nodes.
/// @param typesByFolder Types of nodes, by the name of their folder.
record MarkerGraphSettings(String archivedStyle, Map<String, NodeType> typesByFolder)
{
    private static final Set<String> TYPE_SETTINGS =
        Set.of(FOLDER, SHAPE, STYLE_PROPERTY, STYLES, DEFAULT_STYLE);

    /// @throws IllegalArgumentException if the configuration is invalid.
    static MarkerGraphSettings from(Dictionary configuration)
    {
        var types = configuration.dictionary(TYPES);
        if (types.isEmpty())
        {
            throw new IllegalArgumentException(
                "Setting '" + TYPES + "' is required, with at least one type of node.");
        }
        var typesByFolder = new TreeMap<String, NodeType>();
        for (var name : new TreeSet<>(types.propertyNames()))
        {
            var type = parseType(name, types.dictionary(name));
            var other = typesByFolder.put(type.folder(), type);
            if (other != null)
            {
                throw new IllegalArgumentException(
                    "Types '" + other.name() + "' and '" + name + "' use the same folder: '" +
                    type.folder() + "'.");
            }
        }
        return new MarkerGraphSettings(
            configuration.string(ARCHIVED_STYLE, "stroke:gray"),
            unmodifiableMap(typesByFolder)
        );
    }

    /// The curator validates the names of top-level settings only, so nested ones are checked here.
    private static NodeType parseType(String name, Dictionary configuration)
    {
        for (var setting : new TreeSet<>(configuration.propertyNames()))
        {
            if (!TYPE_SETTINGS.contains(setting))
            {
                throw new IllegalArgumentException(
                    "Unsupported setting '" + setting + "' for type '" + name + "'. Supported: " +
                    String.join(", ", new TreeSet<>(TYPE_SETTINGS)) + ".");
            }
        }
        var folder = optionalString(configuration, FOLDER).orElseThrow(() ->
            new IllegalArgumentException(
                "Setting '" + FOLDER + "' is required for type '" + name + "'."));
        var shape = optionalString(configuration, SHAPE)
            .map(shapeName -> Shape.named(shapeName).orElseThrow(() ->
                new IllegalArgumentException(
                    "Unknown shape '" + shapeName + "' for type '" + name + "'.")))
            .orElse(Shape.RECTANGLE);
        var styleConfiguration = configuration.dictionary(STYLES);
        var styles = new HashMap<String, String>();
        styleConfiguration.propertyNames().forEach(value ->
            optionalString(styleConfiguration, value)
                .ifPresent(style -> styles.put(value, style)));
        return new NodeType(
            name,
            folder,
            shape,
            optionalString(configuration, STYLE_PROPERTY),
            Map.copyOf(styles),
            optionalString(configuration, DEFAULT_STYLE)
        );
    }

    private static Optional<String> optionalString(Dictionary configuration, String property)
    {
        return Optional.ofNullable(configuration.string(property, null))
            .filter(value -> !value.isBlank());
    }
}

package nl.ulso.curator.addon.markergraph;

import jakarta.inject.Inject;
import nl.ulso.curator.addon.journal.Journal;
import nl.ulso.curator.extension.*;
import nl.ulso.dictionary.Dictionary;

import java.util.Map;
import java.util.Set;

/// Creates the marker graph extension from its configuration. It requires the journal. The types of
/// nodes are required; everything else is optional:
///
/// ```yaml
/// extensions:
///   markergraph:
///     archived-style: stroke:gray
///     types:
///       project:
///         folder: Projects
///         shape: rect
///         style-property: status
///         styles:
///           🟢: stroke:green
///           🔴: stroke:red
///         default-style: stroke:purple
///       contact:
///         folder: Contacts
///         shape: stadium
/// ```
///
/// Shapes are the short names from Mermaid; see [Shape]. Styles are Mermaid styles, as used in a
/// `classDef`.
final class MarkerGraphExtensionFactory
    implements ExtensionFactory
{
    static final String ARCHIVED_STYLE = "archived-style";
    static final String TYPES = "types";
    static final String FOLDER = "folder";
    static final String SHAPE = "shape";
    static final String STYLE_PROPERTY = "style-property";
    static final String STYLES = "styles";
    static final String DEFAULT_STYLE = "default-style";

    private final MarkerGraphExtension.Factory factory;

    @Inject
    MarkerGraphExtensionFactory(MarkerGraphExtension.Factory factory)
    {
        this.factory = factory;
    }

    @Override
    public String description()
    {
        return "Graph of documents that are connected through marked lines in the journal.";
    }

    @Override
    public Map<String, String> supportedConfiguration()
    {
        return Map.of(
            ARCHIVED_STYLE,
            "Mermaid style of documents in subfolders; defaults to `stroke:gray`.",
            TYPES,
            "Types of nodes, by name; required. Each has a `folder`, and optionally a `shape`, " +
            "`style-property`, `styles` by value of that property, and a `default-style`."
        );
    }

    @Override
    public Set<Class<?>> requires()
    {
        return Set.of(Journal.class);
    }

    /// Dagger creates the settings lazily. By parsing them here as well, the extension fails to
    /// load if the configuration is invalid.
    @Override
    public Extension create(Dictionary configuration, ExtensionContext context)
    {
        MarkerGraphSettings.from(configuration);
        return factory.create(configuration, context.service(Journal.class));
    }
}

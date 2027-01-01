package nl.ulso.curator.addon.directory;

import jakarta.inject.Inject;
import nl.ulso.curator.extension.Extension;
import nl.ulso.curator.extension.ExtensionFactory;
import nl.ulso.curator.extension.ExtensionContext;
import nl.ulso.dictionary.Dictionary;

import java.util.Map;
import java.util.Set;

/// Creates the directory extension from its configuration. All settings are optional:
///
/// ```yaml
/// extensions:
///   directory:
///     teams-folder: Teams
///     contacts-folder: Contacts
///     third-parties-folder: 3rd Parties
///     contacts-section: Contacts
/// ```
final class DirectoryExtensionFactory
    implements ExtensionFactory
{
    static final String TEAMS_FOLDER = "teams-folder";
    static final String CONTACTS_FOLDER = "contacts-folder";
    static final String THIRD_PARTIES_FOLDER = "third-parties-folder";
    static final String CONTACTS_SECTION = "contacts-section";

    private final DirectoryExtension.Factory factory;

    @Inject
    DirectoryExtensionFactory(DirectoryExtension.Factory factory)
    {
        this.factory = factory;
    }

    @Override
    public String description()
    {
        return "Directory of teams, contacts and third parties.";
    }

    @Override
    public Map<String, String> supportedConfiguration()
    {
        return Map.of(
            TEAMS_FOLDER, "Folder with teams; defaults to `Teams`.",
            CONTACTS_FOLDER, "Folder with contacts; defaults to `Contacts`.",
            THIRD_PARTIES_FOLDER, "Folder with third parties; defaults to `3rd Parties`.",
            CONTACTS_SECTION, "Section in documents that lists contacts; defaults to `Contacts`."
        );
    }

    @Override
    public Set<Class<?>> provides()
    {
        return Set.of(Directory.class);
    }

    @Override
    public Extension create(Dictionary configuration, ExtensionContext context)
    {
        return factory.create(configuration);
    }
}

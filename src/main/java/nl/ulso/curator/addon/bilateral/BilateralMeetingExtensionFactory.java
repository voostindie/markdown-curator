package nl.ulso.curator.addon.bilateral;

import jakarta.inject.Inject;
import nl.ulso.curator.addon.directory.Directory;
import nl.ulso.curator.addon.journal.Journal;
import nl.ulso.curator.extension.Extension;
import nl.ulso.curator.extension.ExtensionFactory;
import nl.ulso.curator.extension.ExtensionContext;
import nl.ulso.dictionary.Dictionary;

import java.util.Map;
import java.util.Set;

/// Creates the bilateral meeting extension from its configuration. It requires the journal and the
/// directory. All settings are optional:
///
/// ```yaml
/// extensions:
///   bilateral:
///     counterpart-property: 1-on-1
///     default-recurrence-in-days: 14
///     meeting-prefix: 1-on-1
///     due-period-in-days: 7
/// ```
///
/// The directory itself is not passed to the extension: the extension follows the changes to
/// [nl.ulso.curator.addon.directory.Contact]s in the changelog, which the directory extension publishes.
final class BilateralMeetingExtensionFactory
    implements ExtensionFactory
{
    static final String COUNTERPART_PROPERTY = "counterpart-property";
    static final String DEFAULT_RECURRENCE_IN_DAYS = "default-recurrence-in-days";
    static final String MEETING_PREFIX = "meeting-prefix";
    static final String DUE_PERIOD_IN_DAYS = "due-period-in-days";

    private final BilateralMeetingExtension.Factory factory;

    @Inject
    BilateralMeetingExtensionFactory(BilateralMeetingExtension.Factory factory)
    {
        this.factory = factory;
    }

    @Override
    public String description()
    {
        return "Tracks bilateral meetings with counterparts in the journal.";
    }

    @Override
    public Map<String, String> supportedConfiguration()
    {
        return Map.of(
            COUNTERPART_PROPERTY,
            "Property that marks a contact as a counterpart; defaults to `1-on-1`.",
            DEFAULT_RECURRENCE_IN_DAYS,
            "Days between meetings, if the property has no number; defaults to `14`.",
            MEETING_PREFIX,
            "Text that meetings in the journal start with, without the `- `; defaults to `1-on-1`.",
            DUE_PERIOD_IN_DAYS,
            "Days before the end of the recurrence that a meeting is due; defaults to `7`."
        );
    }

    @Override
    public Set<Class<?>> requires()
    {
        return Set.of(Journal.class, Directory.class);
    }

    @Override
    public Extension create(Dictionary configuration, ExtensionContext context)
    {
        return factory.create(configuration, context.service(Journal.class));
    }
}

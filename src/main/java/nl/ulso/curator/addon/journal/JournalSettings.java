package nl.ulso.curator.addon.journal;

import nl.ulso.dictionary.Dictionary;

import java.time.temporal.WeekFields;

import static nl.ulso.curator.addon.journal.JournalExtensionFactory.*;

/// Settings of the journal extension; see [JournalExtensionFactory]. Package-private: the
/// extension receives its raw configuration, and [JournalModule] turns it into settings.
///
/// The `timelineLimit` is the default number of days from today the [TimelineQuery] includes, for
/// queries that do not set a limit themselves. A negative value means: no limit.
record JournalSettings(String journalFolderName, String markerSubFolderName,
                       String activitiesSectionName, String projectFolderName,
                       WeekFields weekFields, int timelineLimit)
{
    static final int DEFAULT_TIMELINE_LIMIT = 90;

    JournalSettings(
            String journalFolderName, String markerSubFolderName, String activitiesSectionName,
            String projectFolderName)
    {
        this(journalFolderName, markerSubFolderName, activitiesSectionName, projectFolderName,
                WeekFields.ISO);
    }

    JournalSettings(
            String journalFolderName, String markerSubFolderName, String activitiesSectionName,
            String projectFolderName, WeekFields weekFields)
    {
        this(journalFolderName, markerSubFolderName, activitiesSectionName, projectFolderName,
                weekFields, DEFAULT_TIMELINE_LIMIT);
    }

    static JournalSettings from(Dictionary configuration)
    {
        return new JournalSettings(
            configuration.string(FOLDER, "Journal"),
            configuration.string(MARKERS_FOLDER, "Markers"),
            configuration.string(ACTIVITIES_SECTION, "Activities"),
            configuration.string(PROJECTS_FOLDER, "Projects"),
            WeekFields.ISO,
            configuration.integer(TIMELINE_LIMIT, DEFAULT_TIMELINE_LIMIT)
        );
    }
}

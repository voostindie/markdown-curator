package nl.ulso.curator.addon.bilateral;

import nl.ulso.dictionary.Dictionary;

import static nl.ulso.curator.addon.bilateral.BilateralMeetingExtensionFactory.*;

/// Settings of the bilateral meeting extension; see [BilateralMeetingExtensionFactory].
/// Package-private: the extension receives its raw configuration, and [BilateralMeetingModule]
/// turns it into settings.
///
/// The `meetingPrefix` is the text that a journal entry on a bilateral meeting starts with. It does
/// not include the list marker of the entry in the outline.
record BilateralMeetingSettings(
    String counterpartProperty,
    int defaultRecurrenceInDays,
    String meetingPrefix,
    int duePeriodInDays)
{
    static BilateralMeetingSettings from(Dictionary configuration)
    {
        return new BilateralMeetingSettings(
            configuration.string(COUNTERPART_PROPERTY, "1-on-1"),
            configuration.integer(DEFAULT_RECURRENCE_IN_DAYS, 14),
            configuration.string(MEETING_PREFIX, "1-on-1"),
            configuration.integer(DUE_PERIOD_IN_DAYS, 7)
        );
    }
}

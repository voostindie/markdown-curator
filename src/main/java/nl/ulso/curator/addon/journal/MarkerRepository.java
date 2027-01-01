package nl.ulso.curator.addon.journal;

import nl.ulso.dictionary.Dictionary;

import java.util.Map;

/// Keeps track of marker journal entries.
///
/// Other extensions read markers through the [Journal]. This interface is public only so that their
/// change processors can require it; see [DailyRepository].
public interface MarkerRepository
{
    Map<String, Marker> markers();

    Dictionary markerSettings(String markerName);
}

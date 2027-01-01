package nl.ulso.curator.addon.directory;

import nl.ulso.dictionary.Dictionary;

import static nl.ulso.curator.addon.directory.DirectoryExtensionFactory.*;

/// Settings of the directory extension; see [DirectoryExtensionFactory]. Package-private: the
/// extension receives its raw configuration, and [DirectoryModule] turns it into settings.
record DirectorySettings(
    String teamsFolder,
    String contactsFolder,
    String thirdPartiesFolder,
    String contactsSection)
{
    static DirectorySettings from(Dictionary configuration)
    {
        return new DirectorySettings(
            configuration.string(TEAMS_FOLDER, "Teams"),
            configuration.string(CONTACTS_FOLDER, "Contacts"),
            configuration.string(THIRD_PARTIES_FOLDER, "3rd Parties"),
            configuration.string(CONTACTS_SECTION, "Contacts")
        );
    }
}

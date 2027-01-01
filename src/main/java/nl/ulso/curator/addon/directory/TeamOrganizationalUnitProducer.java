package nl.ulso.curator.addon.directory;

import jakarta.inject.Inject;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.vault.Document;

@ExtensionScope
final class TeamOrganizationalUnitProducer
    extends OrganizationalUnitProcessor<Team>
{
    @Inject
    TeamOrganizationalUnitProducer(DirectorySettings settings)
    {
        super(settings);
    }

    @Override
    protected Class<Team> entityClass()
    {
        return Team.class;
    }

    @Override
    protected Document resolveDocumentFrom(Team team)
    {
        return team.document();
    }
}

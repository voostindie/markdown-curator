package nl.ulso.curator.addon.directory;

import jakarta.inject.Inject;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.change.MapBasedEntityRepository;

import java.util.Optional;

@ExtensionScope
final class DefaultTeamRepository
    extends MapBasedEntityRepository<String, Team>
    implements TeamRepository
{
    @Inject
    DefaultTeamRepository()
    {
    }

    @Override
    protected Class<Team> entityClass()
    {
        return Team.class;
    }

    @Override
    protected Class<?> repositoryClass()
    {
        return TeamRepository.class;
    }

    @Override
    protected String entityKeyFrom(Team team)
    {
        return team.name();
    }

    @Override
    public Optional<Team> teamNamed(String name)
    {
        return Optional.ofNullable(map().get(name));
    }
}

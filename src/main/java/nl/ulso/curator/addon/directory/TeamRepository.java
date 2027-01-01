package nl.ulso.curator.addon.directory;

import java.util.Optional;

public interface TeamRepository
{
    Optional<Team> teamNamed(String name);
}

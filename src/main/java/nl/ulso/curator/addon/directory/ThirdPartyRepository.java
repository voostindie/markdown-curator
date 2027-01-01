package nl.ulso.curator.addon.directory;

import java.util.Optional;

public interface ThirdPartyRepository
{
    Optional<ThirdParty> thirdPartyNamed(String name);
}

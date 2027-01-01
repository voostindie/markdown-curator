package nl.ulso.curator.addon.directory;

import java.util.Optional;

public interface ContactRepository
{
    Optional<Contact> contactNamed(String name);
}

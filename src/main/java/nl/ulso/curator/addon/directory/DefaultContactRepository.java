package nl.ulso.curator.addon.directory;

import jakarta.inject.Inject;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.change.MapBasedEntityRepository;

import java.util.Optional;

@ExtensionScope
final class DefaultContactRepository
    extends MapBasedEntityRepository<String, Contact>
    implements ContactRepository
{
    @Inject
    DefaultContactRepository()
    {
    }

    @Override
    protected Class<Contact> entityClass()
    {
        return Contact.class;
    }

    @Override
    protected Class<?> repositoryClass()
    {
        return ContactRepository.class;
    }

    @Override
    protected String entityKeyFrom(Contact contact)
    {
        return contact.name();
    }

    @Override
    public Optional<Contact> contactNamed(String name)
    {
        return Optional.ofNullable(map().get(name));
    }
}

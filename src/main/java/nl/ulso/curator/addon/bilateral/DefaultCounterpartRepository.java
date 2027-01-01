package nl.ulso.curator.addon.bilateral;

import jakarta.inject.Inject;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.change.MapBasedEntityRepository;

import java.util.Collection;

@ExtensionScope
final class DefaultCounterpartRepository
    extends MapBasedEntityRepository<String, Counterpart>
    implements CounterpartRepository
{
    @Inject
    DefaultCounterpartRepository()
    {
    }

    @Override
    protected Class<Counterpart> entityClass()
    {
        return Counterpart.class;
    }

    @Override
    protected Class<?> repositoryClass()
    {
        return CounterpartRepository.class;
    }

    @Override
    protected String entityKeyFrom(Counterpart counterpart)
    {
        return counterpart.name();
    }

    @Override
    public Collection<Counterpart> counterparts()
    {
        return entities();
    }
}

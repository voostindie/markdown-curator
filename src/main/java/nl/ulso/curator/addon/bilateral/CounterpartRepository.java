package nl.ulso.curator.addon.bilateral;

import java.util.Collection;

/// Keeps track of all counterparts for bilateral meetings.
public interface CounterpartRepository
{
    Collection<Counterpart> counterparts();
}

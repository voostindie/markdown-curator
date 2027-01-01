package nl.ulso.curator.addon.bilateral;

import nl.ulso.curator.addon.directory.Contact;

/// Represents a counterpart in the bilateral meeting registry.
///
/// A counterpart is a [Contact] in the directory that is marked as such, with a recurrence: the
/// number of days between meetings. See [CounterpartProducer].
public record Counterpart(Contact contact, int recurrenceInDays)
    implements Comparable<Counterpart>
{
    public String name()
    {
        return contact.name();
    }

    public String link()
    {
        return contact.document().link();
    }

    @Override
    public int compareTo(Counterpart other)
    {
        return name().compareTo(other.name());
    }
}

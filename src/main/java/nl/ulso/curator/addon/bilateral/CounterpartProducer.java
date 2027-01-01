package nl.ulso.curator.addon.bilateral;

import jakarta.inject.Inject;
import nl.ulso.curator.addon.directory.Contact;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.change.EntityTransformer;

import java.util.Optional;

/// Creates counterparts from contacts in the directory.
///
/// A contact is a counterpart if its document has the configured property. If the value of that
/// property is an integer, it is the recurrence of the meeting in days. Otherwise the configured
/// default recurrence applies.
@ExtensionScope
final class CounterpartProducer
    extends EntityTransformer<Contact, Counterpart>
{
    private final String counterpartProperty;
    private final int defaultRecurrenceInDays;

    @Inject
    CounterpartProducer(BilateralMeetingSettings settings)
    {
        this.counterpartProperty = settings.counterpartProperty();
        this.defaultRecurrenceInDays = settings.defaultRecurrenceInDays();
    }

    @Override
    protected Class<Contact> sourceClass()
    {
        return Contact.class;
    }

    @Override
    protected Class<Counterpart> targetClass()
    {
        return Counterpart.class;
    }

    @Override
    protected Optional<Counterpart> transform(Contact contact)
    {
        var frontMatter = contact.document().frontMatter();
        if (!frontMatter.hasProperty(counterpartProperty))
        {
            return Optional.empty();
        }
        var recurrenceInDays = frontMatter.integer(counterpartProperty, defaultRecurrenceInDays);
        return Optional.of(new Counterpart(contact, recurrenceInDays));
    }
}

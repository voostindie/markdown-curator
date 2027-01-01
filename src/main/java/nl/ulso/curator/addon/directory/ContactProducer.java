package nl.ulso.curator.addon.directory;

import jakarta.inject.Inject;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.change.EntityTransformer;
import nl.ulso.curator.vault.Document;

import java.util.Optional;

@ExtensionScope
final class ContactProducer
    extends EntityTransformer<Document, Contact>
{
    private final String contactsFolder;

    @Inject
    ContactProducer(DirectorySettings settings)
    {
        this.contactsFolder = settings.contactsFolder();
    }

    @Override
    protected Class<Document> sourceClass()
    {
        return Document.class;
    }

    @Override
    protected Class<Contact> targetClass()
    {
        return Contact.class;
    }

    @Override
    protected Optional<Contact> transform(Document document)
    {
        if (!document.folder().isRoot()
            && document.folder().parent().isRoot()
            && document.folder().name().contentEquals(contactsFolder))
        {
            return Optional.of(new Contact(document));
        }
        return Optional.empty();
    }
}

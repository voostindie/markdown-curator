package nl.ulso.curator.addon.directory;

import nl.ulso.curator.vault.Document;

public record Contact(Document document)
{
    public String name()
    {
        return document.name();
    }

    @Override
    public String toString()
    {
        return document.name();
    }
}

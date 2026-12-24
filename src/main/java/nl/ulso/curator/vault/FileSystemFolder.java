package nl.ulso.curator.vault;

import java.util.*;

import static java.text.Normalizer.Form.NFC;
import static java.text.Normalizer.normalize;
import static java.util.Collections.unmodifiableCollection;

/// Represents a folder containing documents and other folders.
///
/// From the outside - the public API - this is a read-only structure. From the inside -
/// within this package - it's mutable so that the [Vault] can apply changes it detects
/// on disk.
///
/// Folder and document names are stored in Unicode NFC form; see [FileSystemVault]. Lookups by
/// name normalize their argument to NFC as well, so that names that come from the outside - for
/// example from macOS applications, which typically use NFD - match regardless of their form.
///
public class FileSystemFolder
        implements Folder
{
    private final FileSystemFolder parent;
    private final String name;
    private final Map<String, Folder> folders;
    private final Map<String, Document> documents;

    /// Construct a new Folder with the specified name; this is always a **root**
    /// folder; it cannot be added to another folder as a subfolder.
    ///
    /// To add subfolders to a folder, use [#addFolder(String)].
    FileSystemFolder(String name)
    {
        this(null, name);
    }

    private FileSystemFolder(FileSystemFolder parent, String name)
    {
        this.parent = parent;
        this.name = name;
        this.folders = new HashMap<>();
        this.documents = new HashMap<>();
    }

    @Override
    public final boolean equals(Object o)
    {
        if (o instanceof FileSystemFolder folder)
        {
            return Objects.equals(name, folder.name)
                    && Objects.equals(parent, folder.parent);
        }
        return false;
    }

    @Override
    public final int hashCode()
    {
        return Objects.hash(name, parent);
    }

    public boolean isRoot()
    {
        return parent == null;
    }

    @Override
    public FileSystemFolder parent()
    {
        if (parent == null)
        {
            throw new IllegalStateException(name + " is the root folder. You can't go further up!");
        }
        return parent;
    }

    @Override
    public String name()
    {
        return name;
    }

    @Override
    public Collection<Folder> folders()
    {
        return unmodifiableCollection(folders.values());
    }

    @Override
    public Optional<Folder> folder(String name)
    {
        return Optional.ofNullable(folders.get(normalize(name, NFC)));
    }

    @Override
    public Collection<Document> documents()
    {
        return unmodifiableCollection(documents.values());
    }

    @Override
    public Optional<Document> document(String name)
    {
        return Optional.ofNullable(documents.get(normalize(name, NFC)));
    }

    @Override
    public Optional<Document> findDocument(String name)
    {
        var finder = new DocumentFinder(name);
        accept(finder);
        return finder.document();
    }

    @Override
    public void accept(VaultVisitor visitor)
    {
        visitor.visit(this);
    }

    /**
     * Add a subfolder with the specified name. If a folder with the same name already exists, it is
     * replaced. That means that all documents and folders within it are lost!
     */
    FileSystemFolder addFolder(String name)
    {
        var folder = new FileSystemFolder(this, name);
        folders.put(folder.name(), folder);
        return folder;
    }

    void removeFolder(String name)
    {
        folders.remove(name);
    }

    void clearAll()
    {
        if (parent != null)
        {
            throw new IllegalStateException("Reset is only allowed for the root folder");
        }
        documents.clear();
        folders.clear();
    }

    /// Add a document to the current folder. If a document with the same name already exists, it is
    /// replaced.
    ///
    /// @return The document that was replaced or null if this is a new document.
    Document addDocument(Document document)
    {
        document.setFolder(this);
        return documents.put(document.name(), document);
    }

    void removeDocument(String name)
    {
        documents.remove(name);
    }

    @Override
    public String toString()
    {
        return name;
    }
}

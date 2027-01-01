package nl.ulso.curator.addon.markergraph;

import jakarta.inject.Inject;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.vault.*;

import java.util.Optional;

/// Creates nodes from documents in the folders for which a [NodeType] is configured.
///
/// Typically, only a fraction of these documents is ever connected to another one. That's why nodes
/// are not kept anywhere. They're created from the documents in the vault when they are needed, and
/// forgotten right after.
///
/// Documents in a subfolder of a configured folder are considered to be archived. They have their
/// own style, no matter their type.
@ExtensionScope
final class NodeFactory
{
    private final Vault vault;
    private final MarkerGraphSettings settings;

    @Inject
    NodeFactory(Vault vault, MarkerGraphSettings settings)
    {
        this.vault = vault;
        this.settings = settings;
    }

    /// @return the node for the document with the given name, if it's in a configured folder.
    Optional<Node> createNode(String documentName)
    {
        return findDocument(documentName).flatMap(this::createNode);
    }

    /// @return the node for the document, if it's in a configured folder.
    Optional<Node> createNode(Document document)
    {
        var folder = document.folder();
        if (folder.isRoot())
        {
            return Optional.empty();
        }
        var isArchived = false;
        while (!folder.parent().isRoot())
        {
            folder = folder.parent();
            isArchived = true;
        }
        var type = settings.typesByFolder().get(folder.name());
        if (type == null)
        {
            return Optional.empty();
        }
        var style = isArchived
                    ? Optional.of(settings.archivedStyle())
                    : type.styleFor(document.frontMatter());
        return Optional.of(new Node(document.name(), document.sortableTitle(), type, style));
    }

    /// @return whether there is a node for the document with the given name.
    boolean hasNode(String documentName)
    {
        return findDocument(documentName).isPresent();
    }

    /// Searches the configured folders only; there might be documents with the same name elsewhere.
    private Optional<Document> findDocument(String name)
    {
        return settings.typesByFolder().keySet().stream()
            .flatMap(folderName -> vault.folder(folderName).stream())
            .flatMap(folder -> findDocumentIn(folder, name).stream())
            .findFirst();
    }

    private static Optional<Document> findDocumentIn(Folder folder, String name)
    {
        return folder.document(name).or(() -> folder.folders().stream()
            .flatMap(subfolder -> findDocumentIn(subfolder, name).stream())
            .findFirst());
    }
}

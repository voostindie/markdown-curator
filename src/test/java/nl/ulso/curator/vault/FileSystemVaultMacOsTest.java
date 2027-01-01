package nl.ulso.curator.vault;

import nl.ulso.curator.change.Change;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import static java.util.stream.Collectors.toSet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/// Tests the [FileSystemVault] with the native macOS watch service, as used in production.
///
/// The native watch service only works on the real file system, so this test needs a temporary
/// directory. All other vault tests run in memory; see [FileSystemVaultTest].
@Tag("integration-test")
@EnabledOnOs({OS.MAC})
class FileSystemVaultMacOsTest
{
    private static final Duration MAXIMUM_WAIT_TIME = Duration.ofSeconds(5);

    @TempDir
    private Path vaultRoot;

    private final List<Change<?>> changes = new CopyOnWriteArrayList<>();
    private FileSystemVault vault;
    private Thread watcher;

    @BeforeEach
    void watchVault()
        throws IOException
    {
        Files.createDirectory(vaultRoot.resolve("Actors"));
        Files.writeString(vaultRoot.resolve("Actors/Daniel Craig.md"), "");
        Files.writeString(vaultRoot.resolve("Actors/Judi Dench.md"), "");
        vault = new FileSystemVault(vaultRoot);
        vault.setVaultChangedCallback(changes::add);
        watcher = Thread.ofPlatform().start(vault::watchForChanges);
        // Needed because of https://github.com/gmethvin/directory-watcher/issues/87
        // We must wait for the watcher to finish initializing, or else we'll miss events
        awaitWatcher();
    }

    /// Changes a probe file until the watcher reports it, then removes all traces of it.
    private void awaitWatcher()
        throws IOException
    {
        var probe = vaultRoot.resolve("Probe.md");
        await().atMost(MAXIMUM_WAIT_TIME).until(() ->
        {
            Files.writeString(probe, "");
            return !changes.isEmpty();
        });
        Files.delete(probe);
        await().atMost(MAXIMUM_WAIT_TIME).until(() ->
            describeChanges().contains("DELETE Probe"));
        changes.clear();
    }

    @AfterEach
    void stopWatching()
        throws InterruptedException
    {
        watcher.interrupt();
        watcher.join(MAXIMUM_WAIT_TIME);
    }

    @Test
    void detectDocumentChangesInSubfolder()
        throws IOException
    {
        Files.writeString(vaultRoot.resolve("Actors/Ralph Fiennes.md"), "");
        Files.writeString(vaultRoot.resolve("Actors/Daniel Craig.md"), "James Bond");
        Files.delete(vaultRoot.resolve("Actors/Judi Dench.md"));
        await().atMost(MAXIMUM_WAIT_TIME).untilAsserted(() ->
            assertThat(describeChanges()).containsExactlyInAnyOrder(
                "CREATE Ralph Fiennes",
                "UPDATE Daniel Craig",
                "DELETE Judi Dench"
            ));
        assertThat(vault.folder("Actors").orElseThrow().documents())
            .extracting(Document::name)
            .containsExactlyInAnyOrder("Daniel Craig", "Ralph Fiennes");
    }

    @Test
    void detectRenamedFolder()
        throws IOException
    {
        Files.move(vaultRoot.resolve("Actors"), vaultRoot.resolve("People"));
        await().atMost(MAXIMUM_WAIT_TIME).untilAsserted(() ->
            assertThat(describeChanges()).containsExactlyInAnyOrder(
                "DELETE Actors",
                "DELETE Daniel Craig",
                "DELETE Judi Dench",
                "CREATE People",
                "CREATE Daniel Craig",
                "CREATE Judi Dench"
            ));
        assertThat(vault.folder("Actors")).isNotPresent();
        assertThat(vault.folder("People").orElseThrow().documents()).hasSize(2);
    }

    /// Returns the unique changes. The watch service reports new files in arbitrary order. Files
    /// reported after the new folder they are in lead to a second CREATE, because the vault already
    /// processed the contents of that folder. So, the number of duplicates differs between runs.
    private Set<String> describeChanges()
    {
        return changes.stream()
            .map(change -> change.kind() + " " + nameOf(change.value()))
            .collect(toSet());
    }

    private static String nameOf(Object payload)
    {
        return payload instanceof Document document
               ? document.name()
               : ((Folder) payload).name();
    }
}

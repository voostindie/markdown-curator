package nl.ulso.curator.vault;

import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import io.methvin.watcher.DirectoryWatcher;
import nl.ulso.curator.change.Change;
import org.assertj.core.api.SoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static com.google.common.jimfs.WatchServiceConfiguration.polling;
import static java.text.Normalizer.normalize;
import static java.util.Collections.synchronizedList;
import static nl.ulso.curator.change.Change.Kind.CREATE;
import static nl.ulso.curator.change.Change.Kind.DELETE;
import static nl.ulso.curator.vault.ElementCounter.countAll;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@ExtendWith(SoftAssertionsExtension.class)
@Tag("integration-test")
class FileSystemVaultTest
{
    private static final int WATCHER_INITIALIZATION_TIME_MILLISECONDS = 250;
    private static final int WATCHER_POLLING_INTERVAL_MILLISECONDS = 10;
    private static final int FILESYSTEM_WAIT_TIME_MILLISECONDS = 500;

    @InjectSoftAssertions
    private SoftAssertions softly;

    private FileSystem fileSystem;
    private Path testVaultRoot;
    private FileSystemVault vault;

    @BeforeEach
    void setUpFileSystemForTesting()
        throws IOException, ReflectiveOperationException
    {
        // By default, JimFS polls for changes every 5 seconds. That's too slow for these tests.
        fileSystem = Jimfs.newFileSystem(Configuration.unix().toBuilder()
            .setWatchServiceConfiguration(
                polling(WATCHER_POLLING_INTERVAL_MILLISECONDS, TimeUnit.MILLISECONDS))
            .build());
        testVaultRoot = fileSystem.getPath("/vault");
        writeFile("README.md", """
            ---
            aliases: [Index, Home]
            ---
            This is a dummy vault, for testing purposes.
            """
        );
        writeFile(".obsidian/hidden", "");
        writeFile("Movies/No Time to Die.md", "## Year\n\n2021");
        writeFile("Movies/Spectre.md", "## Year\n\n2015");
        writeFile("Movies/Skyfall.md", "## Year\n\n2012");
        writeFile("Movies/Quantum of Solace.md", "## Year\n\n2008");
        writeFile("Movies/Casino Royale.md", "## Year\n\n2006");
        writeFile("Characters/James Bond.md", "");
        writeFile("Characters/M.md", "");
        writeFile("Characters/Moneypenny.md", "");
        writeFile("Actors/Daniel Craig.md", "");
        writeFile("Actors/Ralph Fiennes.md", "");
        writeFile("Actors/Naomie Harris.md", "");
        writeFile("Actors/Judi Dench.md", "");
        vault = new FileSystemVault(testVaultRoot, Optional.of(fileSystem.newWatchService()));
        disableFileTreeWatching(vault);
    }

    /// Forces the directory watcher to register every directory in the vault individually.
    ///
    /// The directory watcher first tries to watch the complete file tree at once, and falls back to
    /// registering individual directories if the file system throws an
    /// [UnsupportedOperationException]. JimFS doesn't support watching file trees, but instead of
    /// throwing an exception it silently ignores the request. Without this workaround only changes
    /// in the root of the vault are detected. The directory watcher has no API to configure this.
    private static void disableFileTreeWatching(FileSystemVault vault)
        throws ReflectiveOperationException
    {
        var watcherField = FileSystemVault.class.getDeclaredField("watcher");
        watcherField.setAccessible(true);
        var fileTreeSupportedField = DirectoryWatcher.class.getDeclaredField("fileTreeSupported");
        fileTreeSupportedField.setAccessible(true);
        fileTreeSupportedField.set(watcherField.get(vault), false);
    }

    @AfterEach
    void closeFileSystem()
        throws IOException
    {
        fileSystem.close();
    }

    @Test
    void visit()
    {
        var statistics = countAll(vault);
        softly.assertThat(statistics.vaults()).isEqualTo(1);
        softly.assertThat(statistics.folders()).isEqualTo(3);
        softly.assertThat(statistics.documents()).isEqualTo(13);
        softly.assertThat(statistics.frontMatters()).isEqualTo(13);
        softly.assertThat(statistics.sections()).isEqualTo(5);
        softly.assertThat(statistics.texts()).isEqualTo(13);
    }

    @Test
    void testVaultContents()
    {
        softly.assertThat(vault.documents().size()).isEqualTo(1);
        softly.assertThat(vault.folders().size()).isEqualTo(3);
        softly.assertThat(vault.folder("Movies").orElseThrow().documents().size()).isEqualTo(5);
        softly.assertThat(vault.folder("Characters").orElseThrow().documents().size()).isEqualTo(3);
        softly.assertThat(vault.folder("Actors").orElseThrow().documents().size()).isEqualTo(4);
    }

    @Test
    void readmeIsAvailable()
    {
        var document = vault.document("README").orElseThrow();
        assertThat(document.frontMatter().listOfStrings("aliases")).containsExactly("Index",
            "Home"
        );
    }

    @Test
    void reload()
    {
        var oldReadme = vault.document("README").orElseThrow();
        vault.reload();
        var newReadme = vault.document("README").orElseThrow();
        assertThat(oldReadme).isNotSameAs(newReadme);
    }

    @Test
    void watchVaultForNewFiles()
    {
        whileWatchingForChanges(new TestCase()
        {
            @Override
            public int changeFileSystem(FileSystem fileSystem)
                throws IOException
            {
                writeFile("Characters/Blofeld.md", "Ernst Stavro");
                writeFile("Actors/Christopher Waltz.md", "Played [[Ernst Stavro Blofeld]]");
                return 2;
            }

            @Override
            public void verify(List<Change<?>> changes)
            {
                var characters = vault.folder("Characters").orElseThrow();
                softly.assertThat(characters.documents().size()).isEqualTo(4);
                softly.assertThat(characters.document("Blofeld")).isPresent();
                var actors = vault.folder("Actors").orElseThrow();
                softly.assertThat(actors.documents().size()).isEqualTo(5);
                softly.assertThat(actors.document("Christopher Waltz")).isPresent();
                softly.assertThat(changes.stream().map(Change::kind))
                    .containsExactly(CREATE, CREATE);
            }
        });
    }

    @Test
    void watchVaultForFilesInNewFolders()
    {
        whileWatchingForChanges(new TestCase()
        {
            @Override
            public int changeFileSystem(FileSystem fileSystem)
                throws IOException
            {
                writeFile("Studios/MGM.md", "Metro-Goldwyn-Mayer");
                return 2;
            }

            @Override
            public void verify(List<Change<?>> changes)
            {
                softly.assertThat(vault.folder("Studios").orElseThrow().document("MGM"))
                    .isPresent();
                softly.assertThat(changes.stream()
                        .map(Change::payloadType))
                    .map(c -> (Class) c)
                    .containsExactly(Folder.class, Document.class);
            }
        });
    }

    @Test
    void watchVaultForRenamedFolders()
    {
        whileWatchingForChanges(new TestCase()
        {
            @Override
            public int changeFileSystem(FileSystem fileSystem)
                throws IOException
            {
                var oldPath = testVaultRoot.resolve("Actors");
                var newPath = testVaultRoot.resolve("People");
                Files.move(oldPath, newPath);
                // Deleted: 1 folder, 4 files. Created: 1 folder, 4 files, and the 4 files again:
                // the directory watcher reports the files in a new directory separately, after the
                // vault already processed the contents of that directory.
                return 14;
            }

            @Override
            public void verify(List<Change<?>> changes)
            {
                softly.assertThat(vault.folder("Actors")).isNotPresent();
                softly.assertThat(vault.folder("People")).isPresent();
                softly.assertThat(vault.folder("People").orElseThrow().documents().size())
                    .isEqualTo(4);
                softly.assertThat(changes.stream().filter(c -> c.kind() == DELETE).count())
                    .isEqualTo(5);
                softly.assertThat(changes.stream().filter(c -> c.kind() == CREATE).count())
                    .isEqualTo(9);
            }
        });
    }

    @Test
    void watchVaultForDeletedDocument()
    {
        whileWatchingForChanges(new TestCase()
        {
            @Override
            public int changeFileSystem(FileSystem fileSystem)
                throws IOException
            {
                Files.delete(testVaultRoot.resolve("Characters/M.md"));
                return 1;
            }

            @Override
            public void verify(List<Change<?>> changes)
            {
                softly.assertThat(vault.folder("Characters").orElseThrow().documents().size())
                    .isEqualTo(2);
                softly.assertThat(vault.folder("Characters").orElseThrow().document("M"))
                    .isNotPresent();
                softly.assertThat(changes.stream().map(Change::kind))
                    .containsExactly(DELETE);
            }
        });
    }

    @Test
    void watchVaultForChangedDocument()
    {
        whileWatchingForChanges(new TestCase()
        {
            private Document m;

            @Override
            public int changeFileSystem(FileSystem fileSystem)
                throws IOException
            {
                m = vault.folder("Characters").orElseThrow().document("M").orElseThrow();
                writeFile("Characters/M.md", "Played by several actors");
                return 1;
            }

            @Override
            public void verify(List<Change<?>> changes)
            {
                var newM = vault.folder("Characters").orElseThrow().document("M").orElseThrow();
                softly.assertThat(newM).isNotSameAs(m);
                var textBlock = (TextBlock) newM.fragment(1);
                softly.assertThat(textBlock.markdown()).isEqualTo("Played by several actors\n");
            }
        });
    }

    /**
     * So, this was an evening of bug hunting... "All of a sudden" - which I know is never true when
     * it comes to computers; something changed, but I can't figure out what - documents with
     * diacritic characters in their names started to show up twice, leading to all kinds of issues,
     * especially since the system expects document names to be globally unique.
     * <p/>
     * After doing some digging I discovered diacritic characters were represented by slightly
     * different byte arrays. Doing some more digging, I discovered this is a Unicode feature, where
     * text can be represented in either a "composed" or a "decomposed" manner. That means that
     * <code>"ë".contentEquals("ë")</code> might return <code>false</code>.
     * <p/>
     * The solution is to "normalize" the text to a specific form, where "NFC" is the W3C suggested
     * preferred form. This is what the FileSystemVault now does when resolving folder and document
     * names.
     * <p/>
     * The in-memory filesystem used here keeps file names exactly as they were written, so this test
     * indeed fails if document names are not normalized. Folders with diacritic characters are not
     * tested.
     */
    @Test
    void handleUnicodeConsistently()
    {
        whileWatchingForChanges(new TestCase()
        {
            @Override
            public int changeFileSystem(FileSystem fileSystem)
                throws IOException
            {
                writeFile(normalize("Unicode/éë - NFC.md", Normalizer.Form.NFC), "NFC");
                writeFile(normalize("Unicode/éë - NFD.md", Normalizer.Form.NFD), "NFD");
                writeFile(normalize("Unicode/éë - NFKC.md", Normalizer.Form.NFKC), "NFKC");
                writeFile(normalize("Unicode/éë - NFKD.md", Normalizer.Form.NFKD), "NFKD");
                return 4;
            }

            @Override
            public void verify(List<Change<?>> changes)
            {
                var expectedDocumentPrefix = normalize("éë - ", Normalizer.Form.NFC);
                var folder = vault.folder("Unicode").orElseThrow();
                softly.assertThat(folder.document(expectedDocumentPrefix + "NFC")).isPresent();
                softly.assertThat(folder.document(expectedDocumentPrefix + "NFD")).isPresent();
                softly.assertThat(folder.document(expectedDocumentPrefix + "NFKC")).isPresent();
                softly.assertThat(folder.document(expectedDocumentPrefix + "NFKD")).isPresent();
            }
        });
    }

    void whileWatchingForChanges(TestCase testCase)
    {
        var events = synchronizedList(new ArrayList<Change<?>>());
        vault.setVaultChangedCallback(events::add);

        var background = Thread.ofPlatform().factory().newThread(() -> vault.watchForChanges());
        background.start();
        try
        {
            // Needed because of https://github.com/gmethvin/directory-watcher/issues/87
            // We must give the watcher time to finish initializing, or else we'll miss events
            TimeUnit.MILLISECONDS.sleep(WATCHER_INITIALIZATION_TIME_MILLISECONDS);
        }
        catch (InterruptedException _)
        {
            Thread.currentThread().interrupt();
        }
        final int[] expectedEventCount = new int[1];
        assertDoesNotThrow(() ->
        {
            var count = testCase.changeFileSystem(testVaultRoot.getFileSystem());
            await().atMost(FILESYSTEM_WAIT_TIME_MILLISECONDS, TimeUnit.MILLISECONDS)
                .until(() -> events.size() >= count);
            expectedEventCount[0] = count;
        });
        background.interrupt();
        testCase.verify(events.subList(0, expectedEventCount[0]));
    }

    /// Writes the file outside the vault first and then moves it into place, so that the watcher
    /// never sees a partially written file.
    private void writeFile(String relativePath, String content)
        throws IOException
    {
        var absolutePath = testVaultRoot.resolve(relativePath);
        Files.createDirectories(absolutePath.getParent());
        var temporaryPath = fileSystem.getPath("/temporary-file");
        Files.write(temporaryPath, List.of(content.split(System.lineSeparator())),
            StandardCharsets.UTF_8
        );
        Files.move(temporaryPath, absolutePath, StandardCopyOption.REPLACE_EXISTING);
    }

    public interface TestCase
    {
        int changeFileSystem(FileSystem fileSystem)
            throws IOException;

        void verify(List<Change<?>> changes);
    }
}
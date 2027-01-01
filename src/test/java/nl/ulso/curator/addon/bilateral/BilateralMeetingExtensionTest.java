package nl.ulso.curator.addon.bilateral;

import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import dagger.Component;
import dagger.Module;
import dagger.Provides;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import nl.ulso.curator.Curator;
import nl.ulso.curator.CuratorModule;
import nl.ulso.curator.RunMode;
import nl.ulso.curator.addon.directory.DirectoryExtensionModule;
import nl.ulso.curator.addon.journal.JournalExtensionModule;
import nl.ulso.curator.change.Change;
import nl.ulso.curator.change.Changelog;
import nl.ulso.curator.main.ChangeProcessorOrchestrator;
import nl.ulso.curator.query.QueryDefinition;
import nl.ulso.curator.vault.Document;
import nl.ulso.dictionary.Dictionary;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.WatchService;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static nl.ulso.curator.CuratorModule.CONFIGURATION_DOCUMENT_KEY;
import static nl.ulso.curator.change.Changelog.emptyChangelog;
import static nl.ulso.curator.change.Reset.RESET;
import static nl.ulso.curator.query.OutputFormat.MARKDOWN;
import static nl.ulso.dictionary.Dictionary.emptyDictionary;
import static org.assertj.core.api.Assertions.assertThat;

/// Runs a complete curator on an in-memory vault, with the journal, directory and bilateral
/// meetings loaded as extensions.
///
/// The tests on the behavior of the extension drive the change processors directly, without going
/// through the file watcher of the vault. That makes them fast and deterministic.
///
/// The query reports dates relative to today, so the dailies in the vault are too.
class BilateralMeetingExtensionTest
{
    private static final String HEADER = "| Date | Name | Status | When | Recurrence |";

    /// Any value that is not a number; a property without a value is not a property at all.
    private static final String NO_RECURRENCE = "yes";

    private static Path vaultPath;

    private final LocalDate today = LocalDate.now();

    private Curator curator;
    private ChangeProcessorOrchestrator orchestrator;

    @BeforeEach
    void createVault()
        throws IOException
    {
        vaultPath = Jimfs.newFileSystem(Configuration.unix()).getPath("/vault");
        Files.createDirectory(vaultPath);
        write("CONFIG.md", "```yaml\nextensions:\n  journal:\n  directory:\n  bilateral:\n```\n");
        write("Overview.md", "");
    }

    @AfterEach
    void closeFileSystem()
        throws IOException
    {
        vaultPath.getFileSystem().close();
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
        directory, journal
        journal, directory
        """)
    void extensionIsNotLoadedWithoutRequiredExtension(String enabled, String missing)
        throws IOException
    {
        write("CONFIG.md", "```yaml\nextensions:\n  " + enabled + ":\n  bilateral:\n```\n");
        write("Status.md", "<!--query:configuration-->\n<!--/query-->\n");
        DaggerBilateralMeetingExtensionTest_TestCurator.create().curator().run(RunMode.ONCE);
        assertThat(Files.readString(vaultPath.resolve("Status.md")))
            .contains("- 🟢 **" + enabled + "**")
            .contains("- 🔴 **bilateral**")
            .contains("enable '" + missing + "'");
    }

    @Test
    void meetingsAreSortedOldestFirstAndThenByName()
        throws IOException
    {
        writeCounterpart("Carol", NO_RECURRENCE);
        writeCounterpart("Bob", NO_RECURRENCE);
        writeCounterpart("Alice", NO_RECURRENCE);
        writeCounterpart("Dave", NO_RECURRENCE);
        writeDaily(1, "- 1-on-1 [[Alice]]");
        writeDaily(5, "- 1-on-1 [[Carol]]\n- 1-on-1 [[Bob]]");
        start();
        assertThat(rows()).containsExactly(
            HEADER,
            "| N/A | [[Dave]] | 🔴 | N/A | Every 2 weeks |",
            "| " + link(5) + " | [[Bob]] | 🟢 | 5 days ago | Every 2 weeks |",
            "| " + link(5) + " | [[Carol]] | 🟢 | 5 days ago | Every 2 weeks |",
            "| " + link(1) + " | [[Alice]] | 🟢 | Yesterday | Every 2 weeks |");
    }

    @Test
    void mostRecentMeetingIsReported()
        throws IOException
    {
        writeCounterpart("Alice", NO_RECURRENCE);
        writeDaily(6, "- 1-on-1 [[Alice]]");
        writeDaily(2, "- 1-on-1 [[Alice]]");
        writeDaily(4, "- 1-on-1 [[Alice]]");
        start();
        assertMostRecentMeeting(2);
    }

    @Test
    void onlyContactsWithBilateralPropertyAreCounterparts()
        throws IOException
    {
        writeCounterpart("Alice", NO_RECURRENCE);
        write("Contacts/Bob.md", "");
        write("Projects/Project.md", "---\n1-on-1: 7\n---\n");
        writeDaily(1, "- 1-on-1 [[Alice]]\n- 1-on-1 [[Bob]]\n- 1-on-1 [[Project]]");
        start();
        assertThat(rows()).hasSize(2);
        assertMostRecentMeeting(1);
    }

    @Test
    void contactsAreThoseInTheDirectory()
        throws IOException
    {
        write("CONFIG.md", """
            ```yaml
            extensions:
              journal:
              directory:
                contacts-folder: People
              bilateral:
            ```
            """);
        write("People/Alice.md", counterpart(NO_RECURRENCE));
        write("People/Archive/Bob.md", counterpart(NO_RECURRENCE));
        write("Contacts/Carol.md", counterpart(NO_RECURRENCE));
        writeDaily(1, "- 1-on-1 [[Alice]]\n- 1-on-1 [[Bob]]\n- 1-on-1 [[Carol]]");
        start();
        assertThat(rows()).hasSize(2);
        assertMostRecentMeeting(1);
    }

    @Test
    void noCounterpartsMeansNoTable()
        throws IOException
    {
        write("Contacts/Bob.md", "");
        writeDaily(1, "- 1-on-1 [[Bob]]");
        start();
        assertThat(rows()).isEmpty();
    }

    @Test
    void onlyLinesWithBothPrefixAndLinkAreMeetings()
        throws IOException
    {
        writeCounterpart("Alice", NO_RECURRENCE);
        writeDaily(1, "- Lunch with [[Alice]]");
        writeDaily(2, "- 1-on-1 [[Bob]]\n- Planning\n    - 1-on-1 [[Alice]]");
        writeDaily(3, "- 1-on-1 Alice");
        writeDaily(4, "- Lunch with [[Alice]]\n- 1-on-1 with [[Alice|her]], in the office");
        start();
        assertMostRecentMeeting(4);
    }

    /// A meeting is due when its recurrence ends within a week, and overdue once it has passed.
    @ParameterizedTest
    @CsvSource(textBlock = """
        -2, 14, 🟢, In 2 days
        -1, 14, 🟢, Tomorrow
         0, 14, 🟢, Today
         1, 14, 🟢, Yesterday
         6, 14, 🟢, 6 days ago
         7, 14, 🟢, 1 week ago
         8, 14, 🟠, 1 week ago
        14, 14, 🟠, 2 weeks ago
        15, 14, 🔴, 2 weeks ago
         1,  7, 🟠, Yesterday
         4,  3, 🔴, 4 days ago
        21, 28, 🟢, 3 weeks ago
        """)
    void statusShowsWhetherMeetingIsDueOrOverdue(
        int daysAgo, int recurrence, String status, String when)
        throws IOException
    {
        writeCounterpart("Alice", String.valueOf(recurrence));
        writeDaily(daysAgo, "- 1-on-1 [[Alice]]");
        start();
        assertThat(rows().getLast())
            .startsWith("| " + link(daysAgo) + " | [[Alice]] | " + status + " | " + when + " |");
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
         1, Every day
         3, Every 3 days
         7, Every week
         8, 'Every week, day'
        28, Every 4 weeks
        31, 'Every 4 weeks, 3 days'
        monthly, Every 2 weeks
        """)
    void recurrenceIsReadFromPropertyWithTwoWeeksAsDefault(String property, String expected)
        throws IOException
    {
        writeCounterpart("Alice", property);
        start();
        assertThat(rows()).containsExactly(
            HEADER, "| N/A | [[Alice]] | 🔴 | N/A | " + expected + " |");
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
        -2, 14, Over 2 dagen, Elke 2 weken
        -1,  7, Morgen, Elke week
         0,  1, Vandaag, Elke dag
         1,  3, Gisteren, Elke 3 dagen
         6, 14, 6 dagen geleden, Elke 2 weken
         7, 31, 1 week geleden, 'Elke 4 weken, 3 dagen'
        21, 28, 3 weken geleden, Elke 4 weken
        """)
    void outputIsInConfiguredLanguage(
        int daysAgo, int recurrence, String when, String frequency)
        throws IOException
    {
        write("CONFIG.md", """
            ```yaml
            locale: nl
            extensions:
              journal:
              directory:
              bilateral:
            ```
            """);
        writeCounterpart("Alice", String.valueOf(recurrence));
        writeCounterpart("Bob", "7");
        writeDaily(daysAgo, "- 1-on-1 [[Alice]]");
        start();
        var rows = rows();
        assertThat(rows).hasSize(3);
        assertThat(rows.get(0)).isEqualTo("| Datum | Naam | Status | Wanneer | Frequentie |");
        assertThat(rows.get(1)).isEqualTo("| N.v.t. | [[Bob]] | 🔴 | N.v.t. | Elke week |");
        assertThat(rows.get(2))
            .startsWith("| " + link(daysAgo) + " | [[Alice]] |")
            .endsWith("| " + when + " | " + frequency + " |");
    }

    @Test
    void settingsAreConfigurable()
        throws IOException
    {
        write("CONFIG.md", """
            ```yaml
            extensions:
              journal:
              directory:
              bilateral:
                counterpart-property: catch-up
                default-recurrence-in-days: 21
                meeting-prefix: Catch-up
                due-period-in-days: 3
            ```
            """);
        write("Contacts/Alice.md", "---\ncatch-up: yes\n---\n");
        write("Contacts/Bob.md", "---\ncatch-up: 10\n---\n");
        write("Contacts/Carol.md", counterpart("7"));
        writeDaily(18, "- Catch-up [[Alice]]");
        writeDaily(8, "- Catch-up with [[Bob]]");
        writeDaily(1, "- 1-on-1 [[Alice]]\n- 1-on-1 [[Bob]]\n- Catch-up [[Carol]]");
        start();
        assertThat(rows()).containsExactly(
            HEADER,
            "| " + link(18) + " | [[Alice]] | 🟢 | 2 weeks ago | Every 3 weeks |",
            "| " + link(8) + " | [[Bob]] | 🟠 | 1 week ago | Every week, 3 days |");
    }

    @Test
    void settingsWithoutValueUseDefaults()
        throws IOException
    {
        write("CONFIG.md", """
            ```yaml
            extensions:
              journal:
              directory:
              bilateral:
                counterpart-property:
                default-recurrence-in-days:
                meeting-prefix:
                due-period-in-days:
            ```
            """);
        writeCounterpart("Alice", NO_RECURRENCE);
        writeCounterpart("Bob", NO_RECURRENCE);
        writeDaily(8, "- 1-on-1 [[Alice]]");
        writeDaily(7, "- 1-on-1 [[Bob]]");
        start();
        assertThat(rows()).containsExactly(
            HEADER,
            "| " + link(8) + " | [[Alice]] | 🟠 | 1 week ago | Every 2 weeks |",
            "| " + link(7) + " | [[Bob]] | 🟢 | 1 week ago | Every 2 weeks |");
    }

    @Test
    void newDailyIsPickedUp()
        throws IOException
    {
        writeCounterpart("Alice", NO_RECURRENCE);
        writeDaily(5, "- 1-on-1 [[Alice]]");
        start();
        var changelog = create(dailyPath(1), daily("- 1-on-1 [[Alice]]"));
        assertMostRecentMeeting(1);
        assertThat(isImpacted(changelog)).isTrue();
    }

    @Test
    void meetingIsAddedToAndRemovedFromExistingDaily()
        throws IOException
    {
        writeCounterpart("Alice", NO_RECURRENCE);
        writeDaily(5, "- 1-on-1 [[Alice]]");
        writeDaily(1, "- Lunch");
        start();
        update(dailyPath(1), daily("- Lunch\n- 1-on-1 [[Alice]]"));
        assertMostRecentMeeting(1);
        var changelog = update(dailyPath(1), daily("- Lunch"));
        assertMostRecentMeeting(5);
        assertThat(isImpacted(changelog)).isTrue();
    }

    @Test
    void deletedDailyFallsBackToEarlierMeetingAndThenToNone()
        throws IOException
    {
        writeCounterpart("Alice", NO_RECURRENCE);
        writeDaily(5, "- 1-on-1 [[Alice]]");
        writeDaily(1, "- 1-on-1 [[Alice]]");
        start();
        var changelog = delete(dailyPath(1));
        assertMostRecentMeeting(5);
        assertThat(isImpacted(changelog)).isTrue();
        delete(dailyPath(5));
        assertThat(rows().getLast()).startsWith("| N/A | [[Alice]] | 🔴 | N/A |");
    }

    @Test
    void newCounterpartIncludesMeetingsAlreadyInJournal()
        throws IOException
    {
        write("Contacts/Alice.md", "");
        writeDaily(5, "- 1-on-1 [[Alice]]");
        writeDaily(1, "- Lunch with [[Alice]]");
        start();
        assertThat(rows()).isEmpty();
        var changelog = update("Contacts/Alice.md", counterpart(NO_RECURRENCE));
        assertMostRecentMeeting(5);
        assertThat(isImpacted(changelog)).isTrue();
    }

    @Test
    void changedRecurrenceKeepsMeetings()
        throws IOException
    {
        writeCounterpart("Alice", "28");
        writeDaily(9, "- 1-on-1 [[Alice]]");
        start();
        var changelog = update("Contacts/Alice.md", counterpart("7"));
        assertThat(rows().getLast()).isEqualTo(
            "| " + link(9) + " | [[Alice]] " +
            "| 🔴 | 1 week ago | Every week |");
        assertThat(isImpacted(changelog)).isTrue();
    }

    @Test
    void counterpartDisappearsWhenPropertyIsRemovedOrDocumentIsDeleted()
        throws IOException
    {
        writeCounterpart("Alice", NO_RECURRENCE);
        writeCounterpart("Bob", NO_RECURRENCE);
        writeCounterpart("Carol", NO_RECURRENCE);
        start();
        var updated = update("Contacts/Alice.md", "");
        var deleted = delete("Contacts/Bob.md");
        assertThat(rows()).containsExactly(
            HEADER, "| N/A | [[Carol]] | 🔴 | N/A | Every 2 weeks |");
        assertThat(isImpacted(updated)).isTrue();
        assertThat(isImpacted(deleted)).isTrue();
    }

    @Test
    void unrelatedDocumentDoesNotImpactQuery()
        throws IOException
    {
        writeCounterpart("Alice", NO_RECURRENCE);
        start();
        assertThat(isImpacted(create("Note.md", "- 1-on-1 [[Alice]]\n"))).isFalse();
    }

    /// The output is relative to today, so it is outdated on a new day, even without any changes.
    /// The event for a new day is internal to its module, hence the stubbed alarm.
    @Test
    void newDayImpactsQuery()
    {
        var query = new BilateralMeetingQuery(Map::of, _ -> true,
            new ResourceBundleBilateralMeetingMessages(() -> Locale.US),
            BilateralMeetingSettings.from(emptyDictionary()));
        assertThat(query.isImpactedBy(emptyChangelog(), null)).isTrue();
    }

    @Test
    void resetDoesNotKeepStateFromBefore()
        throws IOException
    {
        writeCounterpart("Alice", NO_RECURRENCE);
        writeCounterpart("Bob", NO_RECURRENCE);
        writeDaily(5, "- 1-on-1 [[Alice]]");
        writeDaily(1, "- 1-on-1 [[Alice]]");
        start();
        Files.delete(vaultPath.resolve(dailyPath(1)));
        Files.delete(vaultPath.resolve("Contacts/Bob.md"));
        curator.vault().reload();
        orchestrator.runFor(List.of(RESET));
        assertThat(rows()).hasSize(2);
        assertMostRecentMeeting(5);
    }

    /// Asserts on the last row, which is the counterpart with the most recent meeting.
    private void assertMostRecentMeeting(int daysAgo)
    {
        assertThat(rows().getLast()).startsWith("| " + link(daysAgo) + " | [[Alice]] |");
    }

    private void writeCounterpart(String name, String recurrence)
        throws IOException
    {
        write("Contacts/" + name + ".md", counterpart(recurrence));
    }

    private static String counterpart(String recurrence)
    {
        return "---\n1-on-1: " + recurrence + "\n---\n";
    }

    private void writeDaily(int daysAgo, String activities)
        throws IOException
    {
        write(dailyPath(daysAgo), daily(activities));
    }

    private static String daily(String activities)
    {
        return "## Activities\n\n" + activities + "\n";
    }

    private String dailyPath(int daysAgo)
    {
        return "Journal/" + today.minusDays(daysAgo) + ".md";
    }

    private String link(int daysAgo)
    {
        return "[[" + today.minusDays(daysAgo) + "]]";
    }

    private void start()
    {
        var component = DaggerBilateralMeetingExtensionTest_TestCurator.create();
        curator = component.curator();
        orchestrator = component.orchestrator();
        orchestrator.runFor(List.of(RESET));
    }

    private Changelog create(String path, String content)
        throws IOException
    {
        write(path, content);
        curator.vault().reload();
        return process(Change.create(document(path), Document.class));
    }

    private Changelog update(String path, String content)
        throws IOException
    {
        var oldDocument = document(path);
        write(path, content);
        curator.vault().reload();
        return process(Change.update(oldDocument, document(path), Document.class));
    }

    private Changelog delete(String path)
        throws IOException
    {
        var oldDocument = document(path);
        Files.delete(vaultPath.resolve(path));
        curator.vault().reload();
        return process(Change.delete(oldDocument, Document.class));
    }

    private Changelog process(Change<Document> change)
    {
        return orchestrator.runFor(List.of(change));
    }

    private Document document(String path)
    {
        var name = path.substring(path.lastIndexOf('/') + 1, path.lastIndexOf('.'));
        return curator.vault().findDocument(name).orElseThrow();
    }

    private boolean isImpacted(Changelog changelog)
    {
        return curator.query("bilateral").isImpactedBy(changelog, definition());
    }

    /// @return the rows of the table the query outputs, without the separator line and padding.
    private List<String> rows()
    {
        var result = curator.query("bilateral").run(definition());
        return curator.formatResult(result, MARKDOWN).output().lines()
            .filter(line -> line.startsWith("|") && !line.startsWith("| -"))
            .map(line -> line.replaceAll(" +", " "))
            .toList();
    }

    private QueryDefinition definition()
    {
        return new TestQueryDefinition("bilateral", document("Overview.md"), emptyDictionary());
    }

    private static void write(String path, String content)
        throws IOException
    {
        var file = vaultPath.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    @Singleton
    @Component(modules = TestModule.class)
    interface TestCurator
    {
        Curator curator();

        ChangeProcessorOrchestrator orchestrator();
    }

    private record TestQueryDefinition(
        String queryName, Document document, Dictionary configuration)
        implements QueryDefinition
    {
    }

    @Module(includes = {
        CuratorModule.class,
        JournalExtensionModule.class,
        DirectoryExtensionModule.class,
        BilateralMeetingExtensionModule.class
    })
    abstract static class TestModule
    {
        @Provides
        static Path provideVaultPath()
        {
            return vaultPath;
        }

        @Provides
        static WatchService provideWatchService(Path vaultPath)
        {
            try
            {
                return vaultPath.getFileSystem().newWatchService();
            }
            catch (IOException e)
            {
                throw new UncheckedIOException("Cannot create watch service", e);
            }
        }

        @Provides
        @Named(CONFIGURATION_DOCUMENT_KEY)
        static String provideConfigurationDocument()
        {
            return "CONFIG";
        }
    }
}

package nl.ulso.curator.addon.markergraph;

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
import nl.ulso.curator.change.Change;
import nl.ulso.curator.change.Changelog;
import nl.ulso.curator.main.ChangeProcessorOrchestrator;
import nl.ulso.curator.query.QueryDefinition;
import nl.ulso.curator.vault.Document;
import nl.ulso.dictionary.Dictionary;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

import static nl.ulso.curator.CuratorModule.CONFIGURATION_DOCUMENT_KEY;
import static nl.ulso.curator.change.Reset.RESET;
import static nl.ulso.curator.query.OutputFormat.MARKDOWN;
import static nl.ulso.dictionary.Dictionary.emptyDictionary;
import static nl.ulso.dictionary.Dictionary.mapDictionary;
import static nl.ulso.hash.ShortHasher.shortHashOf;
import static org.assertj.core.api.Assertions.assertThat;

/// Runs a complete curator on an in-memory vault, with the journal and the marker graph loaded as
/// extensions.
///
/// The tests on the behavior of the extension drive the change processors directly, without going
/// through the file watcher of the vault. That makes them fast and deterministic.
class MarkerGraphExtensionTest
{
    private static final String TYPES = """
                types:
                  project:
                    folder: Projects
                    style-property: status
                    styles:
                      🟢: stroke:green
                      🗑️: stroke:yellow
                      1: stroke:blue
                    default-style: stroke:purple
                  contact:
                    folder: Contacts
                    shape: stadium
                  team:
                    folder: Teams
                    shape: hex
            """;
    private static final String SELECTED = "---\ninclude-in-graph: true\n---\n";

    private static Path vaultPath;

    private Curator curator;
    private ChangeProcessorOrchestrator orchestrator;

    @BeforeEach
    void createVault()
        throws IOException
    {
        vaultPath = Jimfs.newFileSystem(Configuration.unix()).getPath("/vault");
        Files.createDirectory(vaultPath);
        writeConfiguration(TYPES);
        write("Overview.md", "");
        write("Journal/Markers/VIP.md", SELECTED);
        write("Journal/Markers/Context.md", "");
    }

    @AfterEach
    void closeFileSystem()
        throws IOException
    {
        vaultPath.getFileSystem().close();
    }

    // Loading and configuration

    @Test
    void extensionIsNotLoadedWithoutJournal()
        throws IOException
    {
        write("CONFIG.md", "```yaml\nextensions:\n  markergraph:\n" + TYPES + "```\n");
        assertThat(status()).contains("- 🔴 **markergraph**").contains("enable 'journal'");
    }

    @Test
    void extensionIsLoadedWithJournal()
        throws IOException
    {
        assertThat(status()).contains("- 🟢 **markergraph**").contains("- **graph**");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        {}                                         | Setting 'types' is required
        {types: }                                  | Setting 'types' is required
        {types: {a: }}                             | Setting 'folder' is required for type 'a'
        {types: {a: {folder: A, shape: blob}}}     | Unknown shape 'blob' for type 'a'
        {types: {a: {folder: A, color: red}}}      | Unsupported setting 'color' for type 'a'
        {types: {a: {folder: A}, b: {folder: A}}}  | Types 'a' and 'b' use the same folder: 'A'
        """)
    void invalidConfigurationIsReported(String configuration, String message)
        throws IOException
    {
        write("CONFIG.md",
            "```yaml\nextensions:\n  journal:\n  markergraph: " + configuration + "\n```\n");
        assertThat(status()).contains("- 🔴 **markergraph**").contains(message);
    }

    @Test
    void archivedStyleIsConfigurable()
        throws IOException
    {
        writeConfiguration("    archived-style: stroke:pink\n" + TYPES);
        write("Projects/2024/P.md", "");
        start();
        assertThat(graph("P")).contains("classDef c1 stroke:pink");
    }

    // The diagram

    @Test
    void diagramShowsSeedAndItsNeighbors()
        throws IOException
    {
        write("Projects/P.md", "---\nstatus: 🟢\n---\n");
        write("Contacts/Bob.md", "");
        write("Teams/2024/Alpha.md", "");
        writeDaily(1, line("P", "VIP", "Bob", "Alpha"));
        start();
        var p = shortHashOf("P");
        var bob = shortHashOf("Bob");
        var alpha = shortHashOf("Alpha");
        var ids = List.of(p, bob, alpha).stream().sorted().collect(Collectors.joining(","));
        assertThat(graph("P").strip()).isEqualTo("""
            ```mermaid
            graph LR
                classDef c1 stroke:gray
                classDef c2 stroke:green
                %1$s:::c2@{label: "P"}
                %3$s:::c1@{label: "Alpha", shape: hex}
                %2$s@{label: "Bob", shape: stadium}
                %1$s --- %3$s
                %1$s --- %2$s
                class %4$s internal-link
            ```""".formatted(p, bob, alpha, ids));
    }

    @Test
    void quotesInNamesAreEscaped()
        throws IOException
    {
        write("Projects/The \"Big\" One.md", "");
        start();
        assertThat(graph("The \"Big\" One")).contains("label: \"The #quot;Big#quot; One\"");
    }

    @Test
    void documentOutsideGraphHasNoDiagram()
    {
        start();
        assertThat(graph("Overview")).contains("No graph available.");
    }

    @Test
    void depthIsNumberOfEdgesFromSeedAndEveryEdgeIsDrawnOnce()
        throws IOException
    {
        writeContacts("A", "B", "C", "D", "E");
        writeDaily(1, line("A", "VIP", "B", "C") + line("B", "VIP", "C", "D")
                      + line("D", "VIP", "E"));
        start();
        assertThat(edges("A", Map.of("depth", -1))).isEmpty();
        assertThat(edges("A", Map.of("depth", 0))).isEmpty();
        assertThat(edges("A")).containsExactly("A -- B", "A -- C");
        assertThat(edges("A", Map.of("depth", 2)))
            .containsExactly("A -- B", "A -- C", "B -- C", "B -- D");
        assertThat(edges("A", Map.of("depth", 10)))
            .containsExactly("A -- B", "A -- C", "B -- C", "B -- D", "D -- E");
    }

    @Test
    void documentAndExcludedTypesAreConfigurable()
        throws IOException
    {
        write("Projects/P.md", "");
        write("Contacts/Bob.md", "");
        write("Teams/Alpha.md", "");
        writeDaily(1, line("P", "VIP", "Bob", "Alpha"));
        start();
        assertThat(edges("Overview", Map.of("document", "P", "exclude", List.of("team"))))
            .containsExactly("P -- Bob");
        assertThat(edges("Overview", Map.of("document", "P", "exclude", List.of("project"))))
            .containsExactly("P -- Alpha", "P -- Bob");
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
        status: 🟢, stroke:green
        status: 🗑️, stroke:yellow
        status: 1, stroke:blue
        status: 🔴, stroke:purple
        other: 🟢, stroke:purple
        """)
    void styleIsSelectedByFrontMatter(String property, String style)
        throws IOException
    {
        write("Projects/P.md", "---\n" + property + "\n---\n");
        start();
        assertThat(graph("P")).contains("classDef c1 " + style + "\n").contains(":::c1@");
    }

    // What's an edge, and what isn't

    @Test
    void onlyLinksOnMarkedLinesDirectlyBelowTheDocumentAreEdges()
        throws IOException
    {
        writeContacts("A", "B", "C", "D", "E", "F");
        write("Outsider.md", "");
        writeDaily(1, """
            - [[A]] with [[B]]
                - [[VIP|Important]]: [[C#Section|see]] and [[Outsider]]
                - [[Context]] [[D]]
                - [[E]]
                    - [[VIP]] [[F]] and [[E]]
            """);
        start();
        assertThat(edges("A")).containsExactly("A -- C");
        assertThat(edges("B")).containsExactly("B -- C");
        assertThat(edges("E")).containsExactly("E -- F");
        assertThat(edges("D")).isEmpty();
    }

    @Test
    void documentsWithTheSameTitleAreDifferentNodes()
        throws IOException
    {
        write("Contacts/A.md", "");
        write("Contacts/B.md", "---\ntitle: Same\n---\n");
        write("Contacts/C.md", "---\ntitle: Same\n---\n");
        writeDaily(1, line("A", "VIP", "B", "C"));
        start();
        assertThat(edges("A")).containsExactly("A -- B", "A -- C");
    }

    @Test
    void linksMatchDocumentsRegardlessOfUnicodeNormalization()
        throws IOException
    {
        var composed = "Ren\u00e9";
        var decomposed = "Rene\u0301";
        writeContacts("A", "B", composed);
        writeDaily(1, line("A", "VIP", decomposed) + line(decomposed, "VIP", "B", composed));
        start();
        assertThat(edges("A")).containsExactly("A -- " + composed);
        assertThat(edges("Overview", Map.of("document", decomposed)))
            .containsExactly(composed + " -- A", composed + " -- B");
    }

    @Test
    void markersMatchRegardlessOfUnicodeNormalization()
        throws IOException
    {
        write("Journal/Markers/D\u00e9cision.md", SELECTED);
        writeContacts("A", "B");
        writeDaily(1, line("A", "De\u0301cision", "B"));
        start();
        assertThat(edges("A")).containsExactly("A -- B");
    }

    /// Only edges between documents in the graph count, and only the documents they connect.
    @Test
    void statisticsIncludeNodesAndEdges()
        throws IOException
    {
        writeContacts("A", "B", "C", "Unconnected");
        writeDaily(1, line("A", "VIP", "B", "C", "Unknown"));
        start();
        var result = curator.query("statistics")
            .run(new TestQueryDefinition("statistics", document("Overview"), emptyDictionary()));
        assertThat(curator.formatResult(result, MARKDOWN).output())
            .containsPattern("markergraph:\\s+edge: 2\\s+node: 3\\s");
    }

    @Test
    void queryDescribesItself()
    {
        start();
        var query = curator.query("graph");
        assertThat(query.description()).contains("Mermaid");
        assertThat(query.supportedConfiguration()).containsOnlyKeys("document", "depth", "exclude");
    }

    // Events

    @Test
    void edgeDisappearsWithTheLastDailyThatHasIt()
        throws IOException
    {
        writeContacts("A", "B");
        start();
        assertImpact(create(daily(1), activities(line("A", "VIP", "B"))));
        assertNoImpact(create(daily(2), activities(line("B", "VIP", "A"))));
        assertThat(edges("A")).containsExactly("A -- B");
        assertNoImpact(delete(daily(1)));
        assertThat(edges("A")).containsExactly("A -- B");
        assertImpact(update(daily(2), activities("- [[A]] and [[B]]\n")));
        assertThat(edges("A")).isEmpty();
    }

    @Test
    void irrelevantChangesHaveNoImpact()
        throws IOException
    {
        writeContacts("A", "B");
        writeDaily(1, line("A", "VIP", "B"));
        start();
        assertNoImpact(update(daily(1), activities("- Lunch\n" + line("A", "VIP", "B"))));
        assertNoImpact(update(daily(1), activities(line("A", "VIP", "B", "Unknown"))));
        assertNoImpact(update("Contacts/A.md", "New content"));
        assertNoImpact(update("Journal/Markers/VIP.md", SELECTED + "New content"));
        assertNoImpact(create("Note.md", "[[A]]"));
    }

    @Test
    void newDocumentIsConnectedRightAway()
        throws IOException
    {
        writeContacts("A");
        writeDaily(1, line("A", "VIP", "B"));
        start();
        assertThat(edges("A")).isEmpty();
        assertImpact(create("Contacts/B.md", ""));
        assertThat(edges("A")).containsExactly("A -- B");
        assertImpact(delete("Contacts/B.md"));
        assertThat(edges("A")).isEmpty();
        assertImpact(create("Contacts/B.md", ""));
        assertThat(edges("A")).containsExactly("A -- B");
    }

    @Test
    void changedStatusChangesStyle()
        throws IOException
    {
        write("Projects/P.md", "");
        writeContacts("A");
        writeDaily(1, line("P", "VIP", "A"));
        start();
        assertImpact(update("Projects/P.md", "---\nstatus: 🟢\n---\n"));
        assertThat(graph("P")).contains("classDef c1 stroke:green");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void documentCanBeArchived(boolean isDeletedFirst)
        throws IOException
    {
        write("Projects/P.md", "");
        writeContacts("A");
        writeDaily(1, line("P", "VIP", "A"));
        start();
        var oldDocument = document("P");
        Files.delete(vaultPath.resolve("Projects/P.md"));
        write("Projects/2024/P.md", "");
        curator.vault().reload();
        var deleted = Change.delete(oldDocument, Document.class);
        var created = Change.create(document("P"), Document.class);
        assertImpact(orchestrator.runFor(
            isDeletedFirst ? List.of(deleted, created) : List.of(created, deleted)));
        assertThat(graph("P")).contains("classDef c1 stroke:gray");
    }

    /// Documents without edges are drawn only as the seed of a graph, so only those graphs change.
    @Test
    void unconnectedDocumentOnlyImpactsGraphsThatStartWithIt()
        throws IOException
    {
        write("Projects/Ren\u00e9.md", "");
        write("Selector.md", "<!--query:graph\ndocument: Rene\u0301\n-->\n<!--/query-->\n");
        start();
        var changelog = update("Projects/Ren\u00e9.md", "---\nstatus: 🟢\n---\n");
        assertNoImpact(changelog);
        assertThat(changelog.changesFor(MarkerGraphUpdate.class)).isEmpty();
        var selector = (QueryDefinition) document("Selector").fragments().get(1);
        assertThat(curator.query("graph").isImpactedBy(changelog, selector)).isTrue();
        assertThat(graph("Ren\u00e9")).contains("classDef c1 stroke:green");
        assertThat(edges("Ren\u00e9")).isEmpty();
    }

    /// Documents elsewhere are not in the graph, even if they have the same name.
    @Test
    void documentsWithTheSameNameInOtherFoldersAreIgnored()
        throws IOException
    {
        write("A.md", "");
        write("Archive/A.md", "");
        write("Archive/B.md", "");
        write("Contacts/2024/A.md", "");
        write("Projects/P.md", "");
        writeDaily(1, line("P", "VIP", "A", "B"));
        start();
        assertThat(edges("P")).containsExactly("P -- A");
        assertThat(graph("A")).contains("shape: stadium");
    }

    @Test
    void markerCanBeSelectedAndDeselected()
        throws IOException
    {
        writeContacts("A", "B", "C");
        writeDaily(1, line("A", "VIP", "B") + line("A", "Context", "B", "C"));
        start();
        assertThat(edges("A")).containsExactly("A -- B");
        assertImpact(update("Journal/Markers/Context.md", SELECTED));
        assertThat(edges("A")).containsExactly("A -- B", "A -- C");
        assertImpact(update("Journal/Markers/Context.md", ""));
        assertThat(edges("A")).containsExactly("A -- B");
        assertImpact(delete("Journal/Markers/VIP.md"));
        assertThat(edges("A")).isEmpty();
    }

    /// The order in which changes are processed must not matter.
    @Test
    void markerAndDailyCanChangeInTheSameRun()
        throws IOException
    {
        writeContacts("A", "B", "C");
        writeDaily(1, line("A", "Context", "B"));
        start();
        var oldMarker = document("Context");
        var oldDaily = document(dateOf(1));
        write("Journal/Markers/Context.md", SELECTED);
        writeDaily(1, line("A", "Context", "C"));
        curator.vault().reload();
        assertImpact(orchestrator.runFor(List.of(
            Change.update(oldDaily, document(dateOf(1)), Document.class),
            Change.update(oldMarker, document("Context"), Document.class))));
        assertThat(edges("A")).containsExactly("A -- C");
    }

    /// The daily is gone from the journal already when the marker is processed.
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void markerAndDailyCanBeDeletedInTheSameRun(boolean isDailyFirst)
        throws IOException
    {
        writeContacts("A", "B");
        writeDaily(1, line("A", "VIP", "B"));
        start();
        var daily = Change.delete(document(dateOf(1)), Document.class);
        var marker = Change.delete(document("VIP"), Document.class);
        Files.delete(vaultPath.resolve(daily(1)));
        Files.delete(vaultPath.resolve("Journal/Markers/VIP.md"));
        curator.vault().reload();
        assertImpact(orchestrator.runFor(
            isDailyFirst ? List.of(daily, marker) : List.of(marker, daily)));
        assertThat(edges("A")).isEmpty();
    }

    @Test
    void resetDoesNotKeepStateFromBefore()
        throws IOException
    {
        writeContacts("A", "B", "C");
        writeDaily(1, line("A", "VIP", "B"));
        writeDaily(2, line("A", "VIP", "C"));
        start();
        Files.delete(vaultPath.resolve(daily(1)));
        Files.delete(vaultPath.resolve("Contacts/B.md"));
        curator.vault().reload();
        orchestrator.runFor(List.of(RESET));
        assertThat(edges("A")).containsExactly("A -- C");
        assertThat(graph("Overview", Map.of("document", "B"))).contains("No graph available.");
    }

    /// Processes many random changes one by one, and verifies time and again that the graph is the
    /// same as the one that a new curator builds from scratch. Also, if the graph has changed, then
    /// that must have been signaled.
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3})
    void incrementalChangesLeadToTheSameGraphAsStartingFromScratch(long seed)
        throws IOException
    {
        var random = new Random(seed);
        var names = List.of("A", "B", "C", "D", "E", "F");
        start();
        var before = allGraphs(names);
        var differences = 0;
        for (var i = 0; i < 150; i++)
        {
            var changelog = applyRandomChange(random, names);
            var after = allGraphs(names);
            if (!after.equals(before))
            {
                for (var j = 0; j < names.size(); j++)
                {
                    if (!after.get(j).equals(before.get(j)))
                    {
                        assertThat(isImpacted(changelog, names.get(j))).isTrue();
                    }
                }
                differences++;
            }
            before = after;
            if (i % 10 == 9)
            {
                var currentCurator = curator;
                var currentOrchestrator = orchestrator;
                start();
                assertThat(after).isEqualTo(allGraphs(names));
                curator = currentCurator;
                orchestrator = currentOrchestrator;
            }
        }
        assertThat(differences).isGreaterThan(30);
    }

    private Changelog applyRandomChange(Random random, List<String> names)
        throws IOException
    {
        final String path;
        final String content;
        switch (random.nextInt(4))
        {
            case 0 ->
            {
                path = "Projects/" + names.get(random.nextInt(names.size())) + ".md";
                content = random.nextBoolean() ? "" : "---\nstatus: 🟢\n---\n";
            }
            case 1 ->
            {
                path = "Journal/Markers/" + (random.nextBoolean() ? "VIP" : "Context") + ".md";
                content = random.nextInt(4) == 0 ? "" : SELECTED;
            }
            default ->
            {
                path = daily(1 + random.nextInt(4));
                var lines = new StringBuilder();
                for (var i = 0; i < 3; i++)
                {
                    lines.append(line(
                        names.get(random.nextInt(names.size())),
                        random.nextBoolean() ? "VIP" : "Context",
                        names.get(random.nextInt(names.size()))));
                }
                content = activities(lines.toString());
            }
        }
        if (!Files.exists(vaultPath.resolve(path)))
        {
            return create(path, content);
        }
        return random.nextInt(4) == 0 ? delete(path) : update(path, content);
    }

    private List<String> allGraphs(List<String> names)
    {
        return names.stream()
            .map(name -> graph("Overview", Map.of("document", name, "depth", 3)))
            .toList();
    }

    // Support

    private void assertImpact(Changelog changelog)
    {
        assertThat(isImpacted(changelog)).isTrue();
        assertThat(changelog.changesFor(MarkerGraphUpdate.class)).hasSize(1);
    }

    private void assertNoImpact(Changelog changelog)
    {
        assertThat(isImpacted(changelog)).isFalse();
    }

    private boolean isImpacted(Changelog changelog)
    {
        return isImpacted(changelog, "Overview");
    }

    private boolean isImpacted(Changelog changelog, String documentName)
    {
        return curator.query("graph")
            .isImpactedBy(changelog, definition("Overview", mapDictionary(Map.of("document", documentName))));
    }

    private String graph(String documentName)
    {
        return graph(documentName, Map.of());
    }

    private String graph(String documentName, Map<String, ?> configuration)
    {
        var result = curator.query("graph")
            .run(definition(documentName, mapDictionary(configuration)));
        return curator.formatResult(result, MARKDOWN).output();
    }

    private List<String> edges(String documentName)
    {
        return edges(documentName, Map.of());
    }

    /// @return the edges in the diagram, with the IDs replaced with the labels of the nodes.
    private List<String> edges(String documentName, Map<String, ?> configuration)
    {
        var labels = new HashMap<String, String>();
        var edges = new ArrayList<String>();
        for (var line : graph(documentName, configuration).lines().map(String::strip).toList())
        {
            if (line.contains("@{label: \""))
            {
                labels.put(line.substring(0, 8), line.split("\"")[1]);
            }
            else if (line.contains(" --- "))
            {
                var ids = line.split(" --- ");
                edges.add(labels.get(ids[0]) + " -- " + labels.get(ids[1]));
            }
        }
        assertThat(labels).isNotEmpty();
        return edges;
    }

    private QueryDefinition definition(String documentName, Dictionary configuration)
    {
        return new TestQueryDefinition("graph", document(documentName), configuration);
    }

    private String status()
        throws IOException
    {
        write("Status.md", "<!--query:configuration-->\n<!--/query-->\n");
        DaggerMarkerGraphExtensionTest_TestCurator.create().curator().run(RunMode.ONCE);
        return Files.readString(vaultPath.resolve("Status.md"));
    }

    private void start()
    {
        var component = DaggerMarkerGraphExtensionTest_TestCurator.create();
        curator = component.curator();
        orchestrator = component.orchestrator();
        orchestrator.runFor(List.of(RESET));
    }

    private Changelog create(String path, String content)
        throws IOException
    {
        write(path, content);
        curator.vault().reload();
        return process(Change.create(documentAt(path), Document.class));
    }

    private Changelog update(String path, String content)
        throws IOException
    {
        var oldDocument = documentAt(path);
        write(path, content);
        curator.vault().reload();
        return process(Change.update(oldDocument, documentAt(path), Document.class));
    }

    private Changelog delete(String path)
        throws IOException
    {
        var oldDocument = documentAt(path);
        Files.delete(vaultPath.resolve(path));
        curator.vault().reload();
        return process(Change.delete(oldDocument, Document.class));
    }

    private Changelog process(Change<Document> change)
    {
        return orchestrator.runFor(List.of(change));
    }

    private Document documentAt(String path)
    {
        return document(path.substring(path.lastIndexOf('/') + 1, path.lastIndexOf('.')));
    }

    private Document document(String name)
    {
        return curator.vault().findDocument(name).orElseThrow();
    }

    /// @return two lines: one for the source, and one marked line below it for all targets.
    private static String line(String source, String marker, String... targets)
    {
        return "- [[" + source + "]]\n    - [[" + marker + "]] [[" +
               String.join("]] and [[", targets) + "]]\n";
    }

    private static String dateOf(int day)
    {
        return "2026-12-0" + day;
    }

    private static String daily(int day)
    {
        return "Journal/" + dateOf(day) + ".md";
    }

    private static String activities(String lines)
    {
        return "## Activities\n\n" + lines;
    }

    private static void writeDaily(int day, String lines)
        throws IOException
    {
        write(daily(day), activities(lines));
    }

    private static void writeContacts(String... names)
        throws IOException
    {
        for (var name : names)
        {
            write("Contacts/" + name + ".md", "");
        }
    }

    private static void writeConfiguration(String settings)
        throws IOException
    {
        write("CONFIG.md",
            "```yaml\nextensions:\n  journal:\n  markergraph:\n" + settings + "```\n");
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

    @Module(includes = CuratorModule.class)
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

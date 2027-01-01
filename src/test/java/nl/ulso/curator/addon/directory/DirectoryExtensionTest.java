package nl.ulso.curator.addon.directory;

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
import nl.ulso.curator.addon.alfred.AlfredExtensionModule;
import nl.ulso.curator.addon.bilateral.BilateralMeetingExtensionModule;
import nl.ulso.curator.addon.journal.JournalExtensionModule;
import nl.ulso.curator.addon.project.ProjectExtensionModule;
import nl.ulso.curator.addon.projectjournal.ProjectJournalExtensionModule;
import nl.ulso.curator.change.Change;
import nl.ulso.curator.change.Changelog;
import nl.ulso.curator.main.ChangeProcessorOrchestrator;
import nl.ulso.curator.query.QueryDefinition;
import nl.ulso.curator.vault.Document;
import nl.ulso.dictionary.Dictionary;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.WatchService;
import java.util.List;
import java.util.Map;

import static nl.ulso.curator.CuratorModule.CONFIGURATION_DOCUMENT_KEY;
import static nl.ulso.curator.change.Reset.RESET;
import static nl.ulso.curator.query.OutputFormat.MARKDOWN;
import static nl.ulso.dictionary.Dictionary.mapDictionary;
import static org.assertj.core.api.Assertions.assertThat;

/// Runs a complete curator on an in-memory vault, with the directory - and others - loaded as
/// extensions.
///
/// The tests on the behavior of the directory drive the change processors directly, without going
/// through the file watcher of the vault. That makes them fast and deterministic.
class DirectoryExtensionTest
{
    private static final String QUERY = "<!--query:%s-->\n<!--/query-->\n";

    private static final String TEAM_A = """
        Part of [[Department]], works with [[Team B]].

        ## Contacts

        - Lead: [[Alice]]
        - Engineer: [[Bob]]
        - Engineer: [[Carol]]
        """;

    private static Path vaultPath;

    private Curator curator;
    private ChangeProcessorOrchestrator orchestrator;

    @BeforeEach
    void createVault()
        throws IOException
    {
        vaultPath = Jimfs.newFileSystem(Configuration.unix()).getPath("/vault");
        Files.createDirectory(vaultPath);
    }

    @AfterEach
    void closeFileSystem()
        throws IOException
    {
        vaultPath.getFileSystem().close();
    }

    @Test
    void directoryIsLoadedFromConfiguration()
        throws IOException
    {
        write("CONFIG.md", """
            ```yaml
            extensions:
              directory:
                teams-folder: Groups
            ```
            """);
        write("Groups/Team A.md", "");
        write("Contacts/Alice.md", "");
        write("Status.md", QUERY.formatted("configuration"));
        var configuredCurator = DaggerDirectoryExtensionTest_TestCurator.create().curator();
        configuredCurator.run(RunMode.ONCE);
        assertThat(configuredCurator.query("roles").description())
            .isNotEqualTo(configuredCurator.query("unknown").description());
        assertThat(Files.readString(vaultPath.resolve("Status.md")))
            .contains("- 🟢 **directory**");
    }

    @Test
    void directoryLoadsTogetherWithOtherExtensions()
        throws IOException
    {
        write("CONFIG.md", """
            ```yaml
            extensions:
              project:
              journal:
              projectjournal:
              alfred:
                projects-path: Projects
              bilateral:
              directory:
            ```
            """);
        write("Projects/Project.md", "");
        write("Journal/2026-11-07.md", "## Activities\n\n- [[Project]]\n");
        write("Status.md", QUERY.formatted("configuration"));
        var configuredCurator = DaggerDirectoryExtensionTest_TestCurator.create().curator();
        configuredCurator.run(RunMode.ONCE);
        var status = Files.readString(vaultPath.resolve("Status.md"));
        assertThat(status).doesNotContain("🔴");
        for (var extension : new String[]{
            "alfred", "bilateral", "directory", "journal", "project", "projectjournal"})
        {
            assertThat(status).contains("- 🟢 **" + extension + "**");
        }
    }

    @Test
    void rolesQueryListsRolesOfContactAcrossTeamsAndThirdParties()
        throws IOException
    {
        writeOrganization();
        write("3rd Parties/Supplier.md", "## Contacts\n\n- Advisor: [[Alice]]\n");
        start();
        assertThat(rows(run("roles", "Alice"))).containsExactly(
            "| Organizational Unit | Role |",
            "| [[Supplier]] | Advisor |",
            "| [[Team A]] | Lead |");
    }

    @Test
    void rolesQueryUsesConfiguredContactInsteadOfDocument()
        throws IOException
    {
        writeOrganization();
        start();
        assertThat(rows(run("roles", "Team A", Map.of("contact", "Bob")))).containsExactly(
            "| Organizational Unit | Role |",
            "| [[Team A]] | Engineer |");
    }

    @Test
    void rolesQueryFailsForDocumentThatIsNotAContact()
        throws IOException
    {
        writeOrganization();
        start();
        assertThat(run("roles", "Team A")).contains("Not a valid contact configured.");
    }

    @Test
    void onlyDocumentsDirectlyInTheContactsFolderAreContacts()
        throws IOException
    {
        writeOrganization();
        write("Contacts/Archive/Dave.md", "");
        write("Archive/Contacts/Erin.md", "");
        write("Frank.md", "");
        start();
        for (var name : List.of("Dave", "Erin", "Frank"))
        {
            assertThat(run("roles", name)).contains("Not a valid contact configured.");
        }
    }

    @Test
    void onlyListItemsWithLinkInContactsSectionAreRoles()
        throws IOException
    {
        write("CONFIG.md", "```yaml\nextensions:\n  directory:\n```\n");
        write("Contacts/Alice.md", "");
        write("Teams/Team.md", """
            ## 📇 Contacts

            - Lead: [[Alice|Alice the Great]], replaces [[Bob]]
            - Engineer: Alice
            - [[Alice]]
            Tester: [[Alice]]

            ## Alumni

            - Founder: [[Alice]]
            """);
        start();
        assertThat(rows(run("roles", "Alice"))).containsExactly(
            "| Organizational Unit | Role |",
            "| [[Team]] | Lead |");
    }

    @Test
    void foldersAndSectionAreConfigurable()
        throws IOException
    {
        write("CONFIG.md", """
            ```yaml
            extensions:
              directory:
                teams-folder: Groups
                contacts-folder: People
                third-parties-folder: Suppliers
                contacts-section: Members
            ```
            """);
        write("People/Alice.md", "");
        write("Groups/Group.md", "## Members\n\n- Lead: [[Alice]]\n");
        write("Suppliers/Supplier.md", "## Members\n\n- Advisor: [[Alice]]\n");
        write("Teams/Ignored folder.md", "## Members\n\n- Lead: [[Alice]]\n");
        write("Groups/Ignored section.md", "## Contacts\n\n- Lead: [[Alice]]\n");
        start();
        assertThat(rows(run("roles", "Alice"))).containsExactly(
            "| Organizational Unit | Role |",
            "| [[Group]] | Lead |",
            "| [[Supplier]] | Advisor |");
    }

    @Test
    void subteamsQueryListsDirectDepartmentsSortedByTitle()
        throws IOException
    {
        writeOrganization();
        write("Teams/Squad.md", "Part of [[Team A]].\n\n## Notes\n");
        write("Teams/Team 0.md", """
            ---
            title: Zebras
            ---
            Part of [[Department]].

            ## Notes
            """);
        start();
        assertThat(run("subteams", "Department").lines())
            .containsExactly("- [[Team A]]", "- [[Team B]]", "- [[Team 0]]");
    }

    @Test
    void teamWithOnlyALinkToItsParentIsADepartment()
        throws IOException
    {
        writeOrganization();
        write("Teams/Team C.md", "Part of [[Department]].\n");
        start();
        assertThat(run("subteams", "Department")).contains("[[Team C]]");
    }

    @Test
    void subteamsQueryShowsConfiguredRolesInTable()
        throws IOException
    {
        writeOrganization();
        start();
        var output = run("subteams", "Department",
            Map.of("style", "table", "roles", List.of("Engineer", "Lead")));
        assertThat(rows(output)).containsExactly(
            "| Department | Engineer | Lead |",
            "| [[Team A]] | [[Bob]], [[Carol]] | [[Alice]] |",
            "| [[Team B]] | | |");
    }

    @Test
    void outputIsInConfiguredLanguage()
        throws IOException
    {
        writeOrganization();
        write("CONFIG.md", "```yaml\nlocale: nl\nextensions:\n  directory:\n```\n");
        start();
        assertThat(rows(run("roles", "Alice"))).containsExactly(
            "| Organisatieonderdeel | Rol |",
            "| [[Team A]] | Lead |");
        var output = run("subteams", "Department",
            Map.of("style", "table", "roles", List.of("Lead")));
        assertThat(rows(output)).contains("| Afdeling | Lead |");
    }

    @Test
    void subteamsQueryLeavesOutContactsWithoutDocument()
        throws IOException
    {
        writeOrganization();
        Files.delete(vaultPath.resolve("Contacts/Bob.md"));
        start();
        var output = run("subteams", "Department",
            Map.of("style", "table", "roles", List.of("Engineer")));
        assertThat(rows(output)).contains("| [[Team A]] | [[Carol]] |");
    }

    @Test
    void subteamsQueryRejectsUnknownStyle()
        throws IOException
    {
        writeOrganization();
        start();
        assertThat(run("subteams", "Department", Map.of("style", "mindmap")))
            .contains("Unsupported style: mindmap");
    }

    @Test
    void subteamsQueryFailsForTeamWithoutParentAndContacts()
        throws IOException
    {
        writeOrganization();
        write("Teams/Loner.md", "Nothing to see here.\n\n## Notes\n");
        start();
        assertThat(run("subteams", "Loner"))
            .contains("This document does not represent an organizational unit.");
    }

    @Test
    void addedTeamShowsUpAndImpactsOnlyItsParentAndContacts()
        throws IOException
    {
        writeOrganization();
        start();
        var changelog = create("Teams/Team C.md",
            "Part of [[Department]].\n\n## Contacts\n\n- Lead: [[Bob]]\n");
        assertThat(run("subteams", "Department")).contains("[[Team C]]");
        assertThat(run("roles", "Bob")).contains("[[Team C]]");
        assertThat(isImpacted("subteams", "Department", changelog)).isTrue();
        assertThat(isImpacted("roles", "Bob", changelog)).isTrue();
        assertThat(isImpacted("subteams", "Team A", changelog)).isFalse();
        assertThat(isImpacted("roles", "Alice", changelog)).isFalse();
    }

    @Test
    void changedRolesMoveBetweenContacts()
        throws IOException
    {
        writeOrganization();
        start();
        var changelog = update("Teams/Team A.md",
            TEAM_A.replace("Lead: [[Alice]]", "Lead: [[Bob]]"));
        assertThat(rows(run("roles", "Bob"))).containsExactlyInAnyOrder(
            "| Organizational Unit | Role |",
            "| [[Team A]] | Engineer |",
            "| [[Team A]] | Lead |");
        assertThat(run("roles", "Alice")).doesNotContain("[[Team A]]");
        assertThat(isImpacted("roles", "Alice", changelog)).isTrue();
        assertThat(isImpacted("roles", "Bob", changelog)).isTrue();
        assertThat(isImpacted("roles", "Carol", changelog)).isFalse();
    }

    @Test
    void movedTeamImpactsBothOldAndNewParent()
        throws IOException
    {
        writeOrganization();
        start();
        var changelog = update("Teams/Team A.md", TEAM_A.replace("[[Department]]", "[[Team B]]"));
        assertThat(run("subteams", "Department").lines()).containsExactly("- [[Team B]]");
        assertThat(run("subteams", "Team B").lines()).containsExactly("- [[Team A]]");
        assertThat(isImpacted("subteams", "Department", changelog)).isTrue();
        assertThat(isImpacted("subteams", "Team B", changelog)).isTrue();
    }

    @Test
    void teamStopsAndStartsBeingAnOrganizationalUnit()
        throws IOException
    {
        writeOrganization();
        start();
        update("Teams/Team A.md", "Disbanded.\n");
        assertThat(run("subteams", "Department")).doesNotContain("[[Team A]]");
        assertThat(run("roles", "Alice")).doesNotContain("[[Team A]]");
        update("Teams/Team A.md", TEAM_A);
        assertThat(run("subteams", "Department")).contains("[[Team A]]");
        assertThat(run("roles", "Alice")).contains("[[Team A]]");
    }

    @Test
    void deletedTeamDisappearsTogetherWithItsRoles()
        throws IOException
    {
        writeOrganization();
        start();
        var changelog = delete("Teams/Team A.md");
        assertThat(run("subteams", "Department").lines()).containsExactly("- [[Team B]]");
        assertThat(run("roles", "Alice")).doesNotContain("[[Team A]]");
        assertThat(isImpacted("subteams", "Department", changelog)).isTrue();
        assertThat(isImpacted("roles", "Alice", changelog)).isTrue();
    }

    @Test
    void thirdPartyThatBecomesATeamKeepsItsParentAndRoles()
        throws IOException
    {
        assertUnitSurvivesMove("3rd Parties", "Teams");
    }

    @Test
    void teamThatBecomesAThirdPartyKeepsItsParentAndRoles()
        throws IOException
    {
        assertUnitSurvivesMove("Teams", "3rd Parties");
    }

    @Test
    void resetDoesNotKeepStateFromBefore()
        throws IOException
    {
        writeOrganization();
        start();
        Files.delete(vaultPath.resolve("Teams/Team A.md"));
        curator.vault().reload();
        orchestrator.runFor(List.of(RESET));
        assertThat(run("subteams", "Department").lines()).containsExactly("- [[Team B]]");
        assertThat(run("roles", "Alice")).doesNotContain("[[Team A]]");
    }

    private void assertUnitSurvivesMove(String fromFolder, String toFolder)
        throws IOException
    {
        writeOrganization();
        write(fromFolder + "/Mover.md", TEAM_A);
        start();
        var oldDocument = document("Mover");
        Files.delete(vaultPath.resolve(fromFolder + "/Mover.md"));
        write(toFolder + "/Mover.md", TEAM_A);
        curator.vault().reload();
        orchestrator.runFor(List.of(
            Change.delete(oldDocument, Document.class),
            Change.create(document("Mover"), Document.class)));
        assertThat(run("subteams", "Department")).contains("[[Mover]]");
        assertThat(run("roles", "Alice")).contains("[[Mover]]");
        delete(toFolder + "/Mover.md");
        assertThat(run("subteams", "Department")).doesNotContain("[[Mover]]");
        assertThat(run("roles", "Alice")).doesNotContain("[[Mover]]");
    }

    /// A department with two teams, one of which has contacts.
    private static void writeOrganization()
        throws IOException
    {
        write("CONFIG.md", "```yaml\nextensions:\n  directory:\n```\n");
        write("Contacts/Alice.md", "");
        write("Contacts/Bob.md", "");
        write("Contacts/Carol.md", "");
        write("Teams/Department.md", "## Contacts\n\n- Manager: [[Carol]]\n");
        write("Teams/Team A.md", TEAM_A);
        write("Teams/Team B.md", "Part of [[Department]].\n\n## Notes\n");
    }

    private void start()
    {
        var component = DaggerDirectoryExtensionTest_TestCurator.create();
        curator = component.curator();
        orchestrator = component.orchestrator();
        orchestrator.runFor(List.of(RESET));
    }

    private Changelog create(String path, String content)
        throws IOException
    {
        write(path, content);
        curator.vault().reload();
        return process(Change.create(document(documentName(path)), Document.class));
    }

    private Changelog update(String path, String content)
        throws IOException
    {
        var oldDocument = document(documentName(path));
        write(path, content);
        curator.vault().reload();
        var newDocument = document(documentName(path));
        return process(Change.update(oldDocument, newDocument, Document.class));
    }

    private Changelog delete(String path)
        throws IOException
    {
        var oldDocument = document(documentName(path));
        Files.delete(vaultPath.resolve(path));
        curator.vault().reload();
        return process(Change.delete(oldDocument, Document.class));
    }

    private Changelog process(Change<Document> change)
    {
        return orchestrator.runFor(List.of(change));
    }

    private static String documentName(String path)
    {
        return path.substring(path.lastIndexOf('/') + 1, path.lastIndexOf('.'));
    }

    private Document document(String name)
    {
        return curator.vault().findDocument(name).orElseThrow();
    }

    private boolean isImpacted(String queryName, String documentName, Changelog changelog)
    {
        return curator.query(queryName)
            .isImpactedBy(changelog, definition(queryName, documentName, Map.of()));
    }

    private String run(String queryName, String documentName)
    {
        return run(queryName, documentName, Map.of());
    }

    private String run(String queryName, String documentName, Map<String, ?> configuration)
    {
        var result = curator.query(queryName)
            .run(definition(queryName, documentName, configuration));
        return curator.formatResult(result, MARKDOWN).output();
    }

    private QueryDefinition definition(
        String queryName, String documentName, Map<String, ?> configuration)
    {
        return new TestQueryDefinition(
            queryName, document(documentName), mapDictionary(configuration));
    }

    /// @return the rows of a Markdown table, without the separator line and without padding.
    private static List<String> rows(String table)
    {
        return table.lines()
            .filter(line -> line.startsWith("|") && !line.startsWith("| -"))
            .map(line -> line.replaceAll(" +", " "))
            .toList();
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
        ProjectExtensionModule.class,
        JournalExtensionModule.class,
        ProjectJournalExtensionModule.class,
        AlfredExtensionModule.class,
        BilateralMeetingExtensionModule.class,
        DirectoryExtensionModule.class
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

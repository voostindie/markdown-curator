package nl.ulso.curator.addon.journal;

import nl.ulso.curator.query.QueryDefinitionStub;
import nl.ulso.curator.query.QueryResultFormatterRegistry;
import nl.ulso.curator.vault.VaultStub;
import static nl.ulso.dictionary.Dictionary.mapDictionary;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.temporal.WeekFields;
import java.util.Map;
import java.util.stream.Stream;

import static java.time.LocalDate.now;
import static nl.ulso.curator.addon.journal.JournalTest.createTestJournal;
import static nl.ulso.curator.query.OutputFormat.MARKDOWN;
import static nl.ulso.curator.query.QueryTestModule.createQueryResultFormatterRegistry;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(SoftAssertionsExtension.class)
class TimelineQueryTest
{
    private final QueryResultFormatterRegistry queryResultFormatterRegistry;

    TimelineQueryTest()
    {
        this.queryResultFormatterRegistry = createQueryResultFormatterRegistry();
    }

    @Test
    void name()
    {
        var query = new TimelineQuery(null, null, null);
        assertThat(query.name()).isEqualTo("timeline");
    }

    @Test
    void description()
    {
        var query = new TimelineQuery(null, null, null);
        assertThat(query.description()).isNotBlank();
    }

    @Test
    void supportedConfiguration()
    {
        var query = new TimelineQuery(null, null, null);
        assertThat(query.supportedConfiguration()).hasSize(2);
    }

    @ParameterizedTest
    @MethodSource("documentSummaries")
    void timelines(String documentName, int limit, String expectedSummary)
    {
        var vault = new VaultStub();
        var journal = createTestJournal(vault);
        var query = new TimelineQuery(journal, null, settings(90));
        var definition = new QueryDefinitionStub(query, vault.addDocument("query", ""))
            .withConfiguration("document", documentName)
            .withConfiguration("limit", limit);
        var result = query.run(definition);
        var output = queryResultFormatterRegistry.format(result, MARKDOWN);
        assertThat(output).isEqualTo(expectedSummary);
    }

    @Test
    void limitDefaultsToExtensionSetting()
    {
        var vault = new VaultStub();
        var journal = createTestJournal(vault);
        var query = new TimelineQuery(journal, null, settings(2));
        var definition = new QueryDefinitionStub(query, vault.addDocument("query", ""))
            .withConfiguration("document", "shift");
        var result = query.run(definition);
        var output = queryResultFormatterRegistry.format(result, MARKDOWN);
        assertThat(output).isEqualTo(
            "- **[[" + now().minusDays(1) + "]]**:\n" +
            "    - [[shift]]\n" +
            "        - foo bar\n" +
            "- **[[" + now().minusDays(2) + "]]**:\n" +
            "    - [[shift]]\n" +
            "        - foo bar\n" +
            "\n"
        );
    }

    @Test
    void defaultLimitExcludesOldEntries()
    {
        var vault = new VaultStub();
        var journal = createTestJournal(vault);
        var query = new TimelineQuery(journal, null, settings(90));
        var definition = new QueryDefinitionStub(query, vault.addDocument("query", ""))
            .withConfiguration("document", "foo");
        var result = query.run(definition);
        var output = queryResultFormatterRegistry.format(result, MARKDOWN);
        assertThat(output).isEqualTo("No results");
    }

    @Test
    void defaultLimitFromConfiguration()
    {
        assertThat(JournalSettings.from(mapDictionary(Map.of())).timelineLimit())
            .isEqualTo(90);
        assertThat(JournalSettings.from(mapDictionary(Map.of("timeline-limit", 30)))
            .timelineLimit()).isEqualTo(30);
    }

    private static JournalSettings settings(int timelineLimit)
    {
        return new JournalSettings("Journal", "Markers", "Activities", "Projects", WeekFields.ISO,
            timelineLimit);
    }

    public static Stream<Arguments> documentSummaries()
    {
        return Stream.of(
            Arguments.of("foo", -1, """
                - **[[2023-01-27]]**:
                    - [[foo]]
                        - [[❓]] Important question!
                - **[[2023-01-26]]**:
                    - [[foo]]
                        - [[❗️|Important!]] Remember this too
                - **[[2023-01-25]]**:
                    - [[foo]]
                        - [[❗️]] Remember this
                
                """
            ),
            Arguments.of("bar", -1, """
                - **[[2024-07-21]]**:
                    - [[bar]]
                        - [[❗️]] baR marker
                        - [[baz]]
                            - [[❗️]] baZ marker
                        - [[❌]] Special marker
                - **[[2023-01-26]]**:
                    - [[bar]]
                
                """
            ),
            Arguments.of("nothing", -1, "No results"),
            Arguments.of("shift", 3,
                "- **[[" + now().minusDays(1) + "]]**:\n" +
                "    - [[shift]]\n" +
                "        - foo bar\n" +
                "- **[[" + now().minusDays(2) + "]]**:\n" +
                "    - [[shift]]\n" +
                "        - foo bar\n" +
                "- **[[" + now().minusDays(3) + "]]**:\n" +
                "    - [[shift]]\n" +
                "        - foo bar\n" +
                "\n"
            )
        );
    }
}

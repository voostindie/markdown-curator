package nl.ulso.curator.addon.journal;

import nl.ulso.curator.query.*;
import nl.ulso.curator.vault.VaultStub;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static nl.ulso.curator.addon.journal.JournalTest.createTestJournal;
import static nl.ulso.curator.query.OutputFormat.MARKDOWN;
import static nl.ulso.curator.query.QueryTestModule.createQueryResultFormatterRegistry;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(SoftAssertionsExtension.class)
class MarkedQueryTest
{
    private VaultStub vault;
    private QueryResultFormatterRegistry formatterRegistry;
    private Journal journal;
    private MarkedQuery query;

    @BeforeEach
    void setUp()
    {
        vault = new VaultStub();
        formatterRegistry = createQueryResultFormatterRegistry();
        journal = createTestJournal(vault);
        query = createQuery();
    }

    @Test
    void name()
    {
        assertThat(query.name()).isEqualTo("marked");
    }

    @Test
    void description()
    {
        assertThat(query.description()).contains(
            "Generates an overview of the marked lines for the selected document");
    }

    @Test
    void supportedConfiguration()
    {
        assertThat(query.supportedConfiguration()).containsOnlyKeys("document", "markers", "level");
    }

    @Test
    void basicMarkers()
    {
        var document = vault.resolveDocumentInPath("Projects/foo");
        var definition = new QueryDefinitionStub(query, document)
            .withConfiguration("markers", List.of("❗️", "❓"));
        var result = query.run(definition);
        var output = formatterRegistry.format(result, MARKDOWN);
        assertThat(output).isEqualTo("""
            ## ❗️
            
            - Remember this
            - Remember this too
            
            ## ❓
            
            - Important question!
            
            """);
    }

    @Test
    void nestedMarkers()
    {
        var document = vault.resolveDocumentInPath("Projects/bar");
        var definition = new QueryDefinitionStub(query, document)
            .withConfiguration("markers", "❗️");
        var result = query.run(definition);
        var output = formatterRegistry.format(result, MARKDOWN);
        assertThat(output).isEqualTo("""
            ## ❗️
            
            - baR marker
            
            """);
    }

    @Test
    void customTitleMarker()
    {
        var document = vault.resolveDocumentInPath("Projects/bar");
        var definition = new QueryDefinitionStub(query, document)
            .withConfiguration("markers", "❌");
        var result = query.run(definition);
        var output = formatterRegistry.format(result, MARKDOWN);
        assertThat(output).isEqualTo("""
            ## CUSTOM TITLE
            
            - Special marker
            
            """);
    }

    @Test
    void groupByDateMarker()
    {
        var document = vault.resolveDocumentInPath("Projects/Project 42");
        var definition = (QueryDefinition) document.fragments().get(1);
        var result = query.run(definition);
        var output = formatterRegistry.format(result, MARKDOWN);
        assertThat(output).isEqualTo("""
            ## Status log
            
            - [[2024-08-11]]:
                - Entry one
                - Entry two
            - [[2024-08-12]]:
                - Entry three
            
            """);

    }

    /// The marker in the configuration and the one in the journal are in NFD, the document is in NFC.
    @Test
    void markersMatchRegardlessOfUnicodeNormalization()
    {
        var document = vault.addDocumentInPath("Projects/Caf\u00e9", """
            <!--query:marked
            markers: De\u0301cision
            -->
            <!--/query-->
            """);
        vault.addDocumentInPath("Journal/2024/2024-09-01", """
            ## Log
            
            - [[Cafe\u0301]]
                - [[De\u0301cision]] Go for it
            """);
        query = new MarkedQuery(JournalTest.createTestJournal(vault));
        var result = query.run((QueryDefinition) document.fragments().get(1));
        var output = formatterRegistry.format(result, MARKDOWN);
        assertThat(output).isEqualTo("""
            ## D\u00e9cision
            
            - Go for it
            
            """);
    }

    private MarkedQuery createQuery()
    {
        return new MarkedQuery(journal);
    }
}

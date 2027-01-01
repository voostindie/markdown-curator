package nl.ulso.curator.vault;

import nl.jqno.equalsverifier.EqualsVerifier;
import org.assertj.core.api.SoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

import static java.util.Collections.emptyList;
import static nl.ulso.curator.vault.Document.newDocument;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(SoftAssertionsExtension.class)
class DocumentTest
{
    @InjectSoftAssertions
    private SoftAssertions softly;

    @Test
    void equalsContract()
    {
        EqualsVerifier.forClass(Document.class)
            .withPrefabValues(Document.class,
                newDocument("1", 0, Collections.emptyList()),
                newDocument("2", 0, Collections.emptyList())
            )
            .withPrefabValues(Section.class,
                new Section(1, "1", emptyList()),
                new Section(1, "2", emptyList())
            )
            .withIgnoredFields("document", "section", "title", "folder", "sortableTitle")
            .verify();
    }

    @Test
    void emptyDocument()
    {
        var document = newDocument("document", 0, Collections.emptyList());
        softly.assertThat(document.title()).isEqualTo("document");
        softly.assertThat(document.frontMatter().isEmpty()).isTrue();
        softly.assertThat(document.fragments().size()).isEqualTo(1);
    }

    @Test
    void textOnlyDocument()
    {
        var document = newDocument("document", 0, document("One-liner"));
        softly.assertThat(document.title()).isEqualTo("document");
        softly.assertThat(document.frontMatter().isEmpty()).isTrue();
        softly.assertThat(document.fragment(1)).isInstanceOf(TextBlock.class);
        softly.assertThat(((TextBlock) document.fragment(1)).markdown()).isEqualTo("One-liner\n");
    }

    @Test
    void frontMatterOnlyDocument()
    {
        var document = newDocument("document", 0,
            List.of("---", "foo: bar", "---")
        );
        softly.assertThat(document.title()).isEqualTo("document");
        softly.assertThat(document.frontMatter().string("foo", null)).isEqualTo("bar");
        softly.assertThat(document.fragments().size()).isEqualTo(1);
    }

    @Test
    void titleOnlyDocument()
    {
        var document = newDocument("document", 0, List.of("# Title"));
        assertThat(document.title()).isEqualTo("Title");
    }

    /// "é" can be a single character (NFC), or an "e" plus a combining accent (NFD).
    @Test
    void allTextIsNormalized()
    {
        var document = newDocument("document", 0, document("""
            ---
            lead: "[[Rene\u0301]]"
            ---
            # Cafe\u0301

            Link to [[Rene\u0301]]

            ```
            Cafe\u0301
            ```

            <!--query:timeline
            document: Rene\u0301
            -->
            <!--/query-->
            """));
        softly.assertThat(document.title()).isEqualTo("Caf\u00e9");
        softly.assertThat(document.frontMatter().string("lead", null)).isEqualTo("[[Ren\u00e9]]");
        softly.assertThat(document.findInternalLinks())
            .extracting(InternalLink::targetDocument).containsExactly("Ren\u00e9");
        var fragments = ((Section) document.fragment(1)).fragments();
        softly.assertThat(fragments).filteredOn(CodeBlock.class::isInstance)
            .extracting(fragment -> ((CodeBlock) fragment).code()).containsExactly("Caf\u00e9");
        softly.assertThat(fragments).filteredOn(QueryBlock.class::isInstance)
            .extracting(fragment -> ((QueryBlock) fragment).configuration().string("document", null))
            .containsExactly("Ren\u00e9");
    }

    @Test
    void fullDocument()
    {
        var document = newDocument("document", 0, document("""
            ---
            aliases: [alias]
            date: 1976-11-30
            priority: 100
            title: ignored
            ---
            # title
            
            ## foo bar
            
            lorem ipsum
            
            
            """)
        );
        softly.assertThat(document.title()).isEqualTo("title");
        softly.assertThat(document.frontMatter().integer("priority", -1)).isEqualTo(100);
        softly.assertThat(document.frontMatter().date("date", null).toString())
            .isEqualTo("1976-11-30");
        var mainSection = (Section) document.fragment(1);
        softly.assertThat(mainSection.title()).isEqualTo("title");
        softly.assertThat(mainSection.level()).isEqualTo(1);
        var subSection = (Section) mainSection.fragment(1);
        softly.assertThat(subSection.title()).isEqualTo("foo bar");
        softly.assertThat(subSection.level()).isEqualTo(2);
        var textBlock = (TextBlock) subSection.fragment(0);
        softly.assertThat(textBlock.markdown()).isEqualTo("\nlorem ipsum\n\n\n");
    }

    @Test
    void multipleSameLevelSections()
    {
        var document = newDocument("document", 0, document("""
            ## Section 1
            Introduction
            ## Section 2
            ### Subsection 1
            ### Subsection 2
            ## Section 3
            """)
        );
        softly.assertThat(document.title()).isEqualTo("document");
        softly.assertThat(document.frontMatter().isEmpty()).isTrue();
        softly.assertThat(document.fragments().size()).isEqualTo(4);
        softly.assertThat(document.fragment(1)).isInstanceOf(Section.class);
        softly.assertThat(document.fragment(2)).isInstanceOf(Section.class);
        var section = (Section) document.fragment(2);
        softly.assertThat(section.fragments().size()).isEqualTo(2);
    }

    @Test
    void unclosedYamlFrontMatter()
    {
        String text = """
            ---
            foo: bar
            
            # Title
            """;
        var document = newDocument("document", 0, document(text));
        softly.assertThat(document.title()).isEqualTo("document");
        var textBlock = (TextBlock) document.fragment(1);
        softly.assertThat(textBlock.markdown()).isEqualTo(text);
    }

    @Test
    void invalidYamlFrontMatter()
    {
        String text = """
            ---
            42
            ---
            # Title""";
        var document = newDocument("document", 0, document(text));
        softly.assertThat(document.frontMatter().isEmpty()).isTrue();
        softly.assertThat(document.title()).isEqualTo("Title");
        var section = (Section) document.fragment(1);
        softly.assertThat(section.level()).isEqualTo(1);
        softly.assertThat(section.title()).isEqualTo("Title");
    }

    @Test
    void codeBlock()
    {
        String text = """
            line
            ```js
            let foo = 42;
            ```
            line
            """;
        var document = newDocument("document", 0, document(text));
        softly.assertThat(document.fragments()).hasSize(4);
        softly.assertThat(document.fragment(2)).isInstanceOf(CodeBlock.class);
        var block = (CodeBlock) document.fragment(2);
        softly.assertThat(block.language()).isEqualTo("js");
        softly.assertThat(block.code()).isEqualTo("let foo = 42;");
    }

    @Test
    void emptyCodeBlock()
    {
        String text = """
            ```
            ```
            """;
        var document = newDocument("document", 0, document(text));
        softly.assertThat(document.fragments()).hasSize(2);
        softly.assertThat(document.fragment(1)).isInstanceOf(CodeBlock.class);
        var block = (CodeBlock) document.fragment(1);
        softly.assertThat(block.language()).isBlank();
        softly.assertThat(block.code()).isBlank();
    }

    @Test
    void query()
    {
        String text = """
            <!--query-->
            foo
            <!--/query (bar)-->
            """;
        var document = newDocument("document", 0, document(text));
        softly.assertThat(document.fragments()).hasSize(2);
        softly.assertThat(document.fragment(1)).isInstanceOf(QueryBlock.class);
        var query = (QueryBlock) document.fragment(1);
        softly.assertThat(query.configuration().isEmpty()).isTrue();
        softly.assertThat(query.outputHash()).isEqualTo("bar");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        """
            ---
            foo: bar
            answer: 42
            """,
        """
            <!--query-->
            foo
            """,
        """
            ```
            code
            """
    })
    void unclosedBlockBecomesTextBlock(String text)
    {
        var document = newDocument("document", 0, document(text));
        softly.assertThat(document.fragments()).hasSize(2);
        softly.assertThat(document.fragment(1)).isInstanceOf(TextBlock.class);
    }

    @Test
    void nestedQueryBlockBecomesTextBlockAndQueryBlock()
    {
        var document = newDocument("document", 0, document("""
            <!--query-->
            foo
            <!--query-->
            bar
            <!--/query-->
            """)
        );
        softly.assertThat(document.fragments()).hasSize(3);
        softly.assertThat(document.fragment(1)).isInstanceOf(TextBlock.class);
        softly.assertThat(document.fragment(2)).isInstanceOf(QueryBlock.class);
    }

    @Test
    void namedQuery()
    {
        var document = newDocument("document", 0, document("""
            <!--query:name-->
            foo
            <!--/query-->
            """)
        );
        softly.assertThat(document.fragments()).hasSize(2);
        softly.assertThat(document.fragment(1)).isInstanceOf(QueryBlock.class);
        var block = (QueryBlock) document.fragment(1);
        assertThat(block.queryName()).isEqualTo("name");
    }

    @Test
    void sortableTitle()
    {
        var document = newDocument("📄 Document 😱", 0, emptyList());
        assertThat(document.sortableTitle()).isEqualTo("Document");
    }

    private List<String> document(String text)
    {
        return text.lines().toList();
    }

    @ParameterizedTest
    @MethodSource("documentPaths")
    void isInPath(Document document, String pathFromRoot, boolean expectedResult)
    {
        var parts = pathFromRoot.split("/");
        assertThat(document.isInPath(parts)).isEqualTo(expectedResult);
    }

    static Stream<Arguments> documentPaths()
    {
        var vault = new VaultStub();
        return Stream.of(
            Arguments.of(
                vault.addDocumentInPath("Subfolder/Document", ""),
                "Subfolder",
                true
            ),
            Arguments.of(
                vault.addDocumentInPath("Subfolder/Subsubfolder/Document", ""),
                "Subfolder",
                true
            ),
            Arguments.of(
                vault.addDocumentInPath("Subfolder/Document", ""),
                "Other",
                false
            ),
            Arguments.of(
                vault.addDocumentInPath("A/B/C/D/E/F/Document", ""),
                "A/B/C",
                true
            ),
            Arguments.of(
                vault.addDocumentInPath("A/B/C/D/E/F/Document", ""),
                "A/C",
                false
            ),
            Arguments.of(
                vault.addDocumentInPath("A/B/C/D/E/F/Document", ""),
                "A/B/B/C",
                false
            ),
            Arguments.of(
                vault.addDocumentInPath("B/C/D/E/F/Document", ""),
                "A/B/C",
                false
            )
        );
    }
}
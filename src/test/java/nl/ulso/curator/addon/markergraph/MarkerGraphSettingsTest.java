package nl.ulso.curator.addon.markergraph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static nl.ulso.dictionary.Dictionary.yamlDictionary;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MarkerGraphSettingsTest
{
    @Test
    void onlyFolderOfTypeIsRequired()
    {
        var settings = MarkerGraphSettings.from(yamlDictionary("types: {note: {folder: Notes}}"));
        assertThat(settings.archivedStyle()).isEqualTo("stroke:gray");
        assertThat(settings.typesByFolder()).containsOnlyKeys("Notes");
        var type = settings.typesByFolder().get("Notes");
        assertThat(type.name()).isEqualTo("note");
        assertThat(type.shape()).isEqualTo(Shape.RECTANGLE);
        assertThat(type.styleProperty()).isEmpty();
        assertThat(type.styles()).isEmpty();
        assertThat(type.defaultStyle()).isEmpty();
    }

    @Test
    void everythingIsConfigurable()
    {
        var settings = MarkerGraphSettings.from(yamlDictionary("""
            archived-style: stroke:pink
            types:
              project:
                folder: Projects
                shape: hex
                style-property: status
                styles:
                  🟢: stroke:green
                  1: stroke:blue
                  ignored:
                default-style: stroke:purple
              contact:
                folder: Contacts
            """));
        assertThat(settings.archivedStyle()).isEqualTo("stroke:pink");
        assertThat(settings.typesByFolder()).containsOnlyKeys("Projects", "Contacts");
        var type = settings.typesByFolder().get("Projects");
        assertThat(type.shape()).isEqualTo(Shape.HEXAGON);
        assertThat(type.styleProperty()).contains("status");
        assertThat(type.styles()).containsOnlyKeys("🟢", "1").containsEntry("🟢", "stroke:green");
        assertThat(type.defaultStyle()).contains("stroke:purple");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        other: 1                                 | Setting 'types' is required
        types: {}                                | Setting 'types' is required
        types: text                              | Setting 'types' is required
        types: {a: }                             | Setting 'folder' is required for type 'a'
        types: {a: {folder: ' '}}                | Setting 'folder' is required for type 'a'
        types: {a: {folder: A, shape: blob}}     | Unknown shape 'blob' for type 'a'
        types: {a: {folder: A, color: red}}      | Unsupported setting 'color' for type 'a'
        types: {a: {folder: A}, b: {folder: A}}  | Types 'a' and 'b' use the same folder: 'A'
        """)
    void invalidSettingsAreRejected(String yaml, String message)
    {
        var configuration = yamlDictionary(yaml);
        assertThatThrownBy(() -> MarkerGraphSettings.from(configuration))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(message);
    }
}

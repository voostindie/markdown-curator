package nl.ulso.curator.addon.markergraph;

import dagger.BindsInstance;
import dagger.Subcomponent;
import nl.ulso.curator.addon.journal.Journal;
import nl.ulso.curator.extension.*;
import nl.ulso.dictionary.Dictionary;

/// The marker graph as an extension; see [MarkerGraphModule].
@ExtensionScope
@Subcomponent(modules = {ExtensionModule.class, MarkerGraphModule.class})
public interface MarkerGraphExtension
    extends Extension
{
    @Subcomponent.Factory
    interface Factory
    {
        MarkerGraphExtension create(
            @BindsInstance Dictionary configuration,
            @BindsInstance Journal journal);
    }
}

package nl.ulso.curator.addon.bilateral;

import dagger.BindsInstance;
import dagger.Subcomponent;
import nl.ulso.curator.addon.journal.Journal;
import nl.ulso.curator.extension.Extension;
import nl.ulso.curator.extension.ExtensionModule;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.dictionary.Dictionary;

/// Bilateral meetings as an extension; see [BilateralMeetingModule].
@ExtensionScope
@Subcomponent(modules = {ExtensionModule.class, BilateralMeetingModule.class})
public interface BilateralMeetingExtension
    extends Extension
{
    @Subcomponent.Factory
    interface Factory
    {
        BilateralMeetingExtension create(
            @BindsInstance Dictionary configuration,
            @BindsInstance Journal journal);
    }
}

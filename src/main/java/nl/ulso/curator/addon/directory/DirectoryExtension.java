package nl.ulso.curator.addon.directory;

import dagger.BindsInstance;
import dagger.Subcomponent;
import nl.ulso.curator.extension.Extension;
import nl.ulso.curator.extension.ExtensionModule;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.dictionary.Dictionary;

/// The directory - teams, contacts and third parties - as an extension that is loaded at runtime.
@ExtensionScope
@Subcomponent(modules = {ExtensionModule.class, DirectoryModule.class})
public interface DirectoryExtension
    extends Extension
{
    @Subcomponent.Factory
    interface Factory
    {
        DirectoryExtension create(@BindsInstance Dictionary configuration);
    }
}

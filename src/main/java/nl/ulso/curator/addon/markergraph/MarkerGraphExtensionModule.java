package nl.ulso.curator.addon.markergraph;

import dagger.Binds;
import dagger.Module;
import dagger.multibindings.IntoMap;
import dagger.multibindings.StringKey;
import nl.ulso.curator.extension.ExtensionFactory;

/// Makes the marker graph available as an extension named `markergraph`. The
/// [nl.ulso.curator.CuratorModule] includes this module; enable the extension in the configuration
/// document, together with the `journal` extension it requires.
///
/// @see MarkerGraphExtensionFactory
@Module(subcomponents = MarkerGraphExtension.class)
public abstract class MarkerGraphExtensionModule
{
    @Binds
    @IntoMap
    @StringKey("markergraph")
    abstract ExtensionFactory bindMarkerGraphExtensionFactory(MarkerGraphExtensionFactory factory);
}

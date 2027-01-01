package nl.ulso.curator.addon.bilateral;

import dagger.Binds;
import dagger.Module;
import dagger.multibindings.IntoMap;
import dagger.multibindings.StringKey;
import nl.ulso.curator.addon.newday.NewDayModule;
import nl.ulso.curator.extension.ExtensionFactory;

/// Makes bilateral meetings available as an extension named `bilateral`. The
/// [nl.ulso.curator.CuratorModule] includes this module; enable the extension in the configuration
/// document, together with the `journal` and `directory` extensions it requires.
///
/// The extension needs the [nl.ulso.curator.addon.newday.NewDayAlarm] from the curator; this
/// module includes the [NewDayModule] for that reason.
@Module(includes = NewDayModule.class, subcomponents = BilateralMeetingExtension.class)
public abstract class BilateralMeetingExtensionModule
{
    @Binds
    @IntoMap
    @StringKey("bilateral")
    abstract ExtensionFactory bindBilateralMeetingExtensionFactory(
        BilateralMeetingExtensionFactory factory);
}

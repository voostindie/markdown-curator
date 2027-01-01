package nl.ulso.curator.addon.directory;

import dagger.Binds;
import dagger.Module;
import dagger.Provides;
import dagger.multibindings.IntoSet;
import nl.ulso.curator.change.ChangeProcessor;
import nl.ulso.curator.extension.ExtensionBinding;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.extension.ServiceRegistration;
import nl.ulso.curator.query.Query;
import nl.ulso.curator.statistics.MeasurementTracker;
import nl.ulso.dictionary.Dictionary;

import static nl.ulso.curator.extension.ServiceRegistration.service;

/// Bindings of the directory extension; see [DirectoryExtension].
///
/// All change processors, queries and trackers are qualified with [ExtensionBinding] so that they
/// end up in the extension, not in the curator that loads it.
@Module
abstract class DirectoryModule
{
    @Provides
    @ExtensionScope
    static DirectorySettings provideDirectorySettings(Dictionary configuration)
    {
        return DirectorySettings.from(configuration);
    }

    @Binds
    abstract DirectoryMessages bindDirectoryMessages(ResourceBundleDirectoryMessages messages);

    @Provides
    @IntoSet
    @ExtensionBinding
    static ServiceRegistration publishDirectory(Directory directory)
    {
        return service(Directory.class, directory);
    }

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindContactProducer(ContactProducer producer);

    @Binds
    abstract ContactRepository bindContactRepository(DefaultContactRepository repository);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindContactProcessor(DefaultContactRepository processor);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract MeasurementTracker bindContactTracker(DefaultContactRepository tracker);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindTeamProducer(TeamProducer producer);

    @Binds
    abstract TeamRepository bindTeamRepository(DefaultTeamRepository repository);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindTeamProcessor(DefaultTeamRepository processor);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract MeasurementTracker bindTeamTracker(DefaultTeamRepository tracker);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindThirdPartyProducer(ThirdPartyProducer producer);

    @Binds
    abstract ThirdPartyRepository bindThirdPartyRepository(DefaultThirdPartyRepository repository);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindThirdPartyProcessor(DefaultThirdPartyRepository processor);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract MeasurementTracker bindThirdPartyTracker(DefaultThirdPartyRepository tracker);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindTeamOrganizationalUnitProducer(
        TeamOrganizationalUnitProducer producer);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindThirdPartyOrganizationalUnitProducer(
        ThirdPartyOrganizationalUnitProducer producer);

    @Binds
    abstract Directory bindDirectory(DefaultDirectory directory);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract ChangeProcessor bindDirectoryProcessor(DefaultDirectory processor);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract MeasurementTracker bindDirectoryTracker(DefaultDirectory tracker);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract Query bindRolesQuery(RolesQuery query);

    @Binds
    @IntoSet
    @ExtensionBinding
    abstract Query bindSubteamsQuery(DepartmentsQuery query);
}

package nl.ulso.curator.main;

import dagger.*;
import dagger.Module;
import dagger.multibindings.IntoSet;
import jakarta.inject.Named;
import nl.ulso.curator.CuratorModule;
import nl.ulso.curator.query.Query;

import static nl.ulso.curator.CuratorModule.CONFIGURATION_DOCUMENT_KEY;

/// Module for testing. All testing is done in memory; see [MusicVaultModule].
@Module(includes = {CuratorModule.class, MusicVaultModule.class})
abstract class MusicCuratorModule
{
    @Provides
    @Named(CONFIGURATION_DOCUMENT_KEY)
    static String configurationDocument()
    {
        return "CONFIG";
    }

    @Binds
    @IntoSet
    abstract Query bindAlbumsQuery(AlbumsQuery albumsQuery);

    @Binds
    @IntoSet
    abstract Query bindMembersQuery(MembersQuery membersQuery);

    @Binds
    @IntoSet
    abstract Query bindRecordingsQuery(RecordingsQuery recordingsQuery);
}

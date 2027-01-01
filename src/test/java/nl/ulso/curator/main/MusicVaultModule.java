package nl.ulso.curator.main;

import dagger.Module;
import dagger.Provides;
import jakarta.inject.Singleton;

import java.nio.file.*;

/// Provides the "music" vault for testing, in memory.
///
/// All files in the "music" directory from this project are copied into a memory-based file system
/// first. This ensures that the real file system stays intact. The vault on disk is there to make
/// it easy to maintain and use: just fire up Obsidian on top of it.
///
/// The path is a singleton, because every copy has its own file system, and the watch service must
/// belong to the same file system as the vault.
@Module
public abstract class MusicVaultModule
    extends InMemoryCuratorModule
{
    @Provides
    @Singleton
    static Path vaultPath()
    {
        var sourceRoot = Paths.get("").toAbsolutePath().resolve("src/test/resources/music");
        return copyVaultToMemory(sourceRoot, "/music");
    }

    @Provides
    static WatchService watchService(Path vaultPath)
    {
        return createWatchService(vaultPath);
    }
}

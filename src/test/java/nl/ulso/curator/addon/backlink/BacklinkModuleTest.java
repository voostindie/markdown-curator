package nl.ulso.curator.addon.backlink;

import dagger.Component;
import jakarta.inject.Singleton;
import nl.ulso.curator.CuratorFactory;
import nl.ulso.curator.CuratorModule;
import nl.ulso.curator.main.ExtensionTestHarness;
import nl.ulso.curator.main.MusicVaultModule;
import org.assertj.core.api.SoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/// Loads the extension into a real curator, on top of the music vault, to verify that the
/// [CuratorModule] makes it available.
@ExtendWith(SoftAssertionsExtension.class)
class BacklinkModuleTest
{
    @InjectSoftAssertions
    private SoftAssertions softly;

    @Test
    void loadExtensionIntoCurator()
    {
        var factory = DaggerBacklinkModuleTest_FactoryStub.create();
        softly.assertThat(factory.createCurator()).isNotNull();
        var harness = factory.harness();
        harness.enable("backlinks").start();
        softly.assertThat(harness.failures()).isEmpty();
        softly.assertThat(harness.activeExtensions()).containsExactly("backlinks");
        softly.assertThat(harness.query("backlinks")).isInstanceOf(BacklinkQuery.class);
    }

    @Singleton
    @Component(modules = {CuratorModule.class, MusicVaultModule.class})
    public interface FactoryStub
        extends CuratorFactory
    {
        @Override
        default String name()
        {
            return "Stub";
        }

        ExtensionTestHarness harness();
    }
}

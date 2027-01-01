package nl.ulso.curator.addon.newday;

import dagger.Component;
import jakarta.inject.Singleton;
import nl.ulso.curator.CuratorFactory;
import nl.ulso.curator.CuratorModule;
import nl.ulso.curator.main.MusicVaultModule;
import org.assertj.core.api.SoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(SoftAssertionsExtension.class)
class NewDayModuleTest
{
    @InjectSoftAssertions
    private SoftAssertions softly;

    @Test
    void createModuleWithInjector()
    {
        var factory = DaggerNewDayModuleTest_FactoryStub.create();
        var curator = factory.createCurator();
        softly.assertThat(curator).isNotNull();
        var newDayAlarm = factory.newDayAlarm();
        softly.assertThat(newDayAlarm).isNotNull();
        softly.assertThat(newDayAlarm).isInstanceOf(DefaultNewDayAlarm.class);
    }

    @Singleton
    @Component(modules = {
        CuratorModule.class,
        NewDayModule.class,
        MusicVaultModule.class
    })
    public interface FactoryStub
            extends CuratorFactory
    {
        @Override
        default String name()
        {
            return "Stub";
        }

        NewDayAlarm newDayAlarm();
    }
}

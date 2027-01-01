package nl.ulso.curator.addon.directory;

import jakarta.inject.Inject;
import jakarta.inject.Provider;
import nl.ulso.curator.extension.ExtensionScope;

import java.util.*;

import static java.util.ResourceBundle.Control.FORMAT_PROPERTIES;
import static java.util.ResourceBundle.Control.getNoFallbackControl;
import static java.util.ResourceBundle.getBundle;

@ExtensionScope
final class ResourceBundleDirectoryMessages
    implements DirectoryMessages
{
    private static final String BUNDLE_NAME = "DirectoryMessages";

    private final Provider<Locale> locale;

    /// The locale can change at runtime, so it's looked up whenever a message is needed.
    @Inject
    ResourceBundleDirectoryMessages(Provider<Locale> locale)
    {
        this.locale = locale;
    }

    /// Looks up the bundle for the current locale. Bundles are cached by the JVM. They don't fall
    /// back to the default locale of the JVM; if there is no bundle for the locale, the base
    /// bundle, in English, applies.
    private ResourceBundle bundle()
    {
        return getBundle(BUNDLE_NAME, locale.get(), getNoFallbackControl(FORMAT_PROPERTIES));
    }

    @Override
    public String department()
    {
        return bundle().getString("directory.department");
    }

    @Override
    public String organizationalUnit()
    {
        return bundle().getString("directory.organizationalUnit");
    }

    @Override
    public String role()
    {
        return bundle().getString("directory.role");
    }
}

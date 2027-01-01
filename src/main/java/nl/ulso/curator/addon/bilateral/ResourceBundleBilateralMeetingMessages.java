package nl.ulso.curator.addon.bilateral;

import jakarta.inject.Inject;
import jakarta.inject.Provider;
import nl.ulso.curator.extension.ExtensionScope;

import java.text.MessageFormat;
import java.util.*;

import static java.util.ResourceBundle.Control.FORMAT_PROPERTIES;
import static java.util.ResourceBundle.Control.getNoFallbackControl;
import static java.util.ResourceBundle.getBundle;

@ExtensionScope
final class ResourceBundleBilateralMeetingMessages
    implements BilateralMeetingMessages
{
    private static final String BUNDLE_NAME = "BilateralMeetingMessages";

    private final Provider<Locale> locale;

    /// The locale can change at runtime, so it's looked up whenever a message is needed.
    @Inject
    ResourceBundleBilateralMeetingMessages(Provider<Locale> locale)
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
    public String date()
    {
        return bundle().getString("bilateral.date");
    }

    @Override
    public String name()
    {
        return bundle().getString("bilateral.name");
    }

    @Override
    public String status()
    {
        return bundle().getString("bilateral.status");
    }

    @Override
    public String statusOk()
    {
        return bundle().getString("bilateral.status.ok");
    }

    @Override
    public String statusDue()
    {
        return bundle().getString("bilateral.status.due");
    }

    @Override
    public String statusOverdue()
    {
        return bundle().getString("bilateral.status.overdue");
    }

    @Override
    public String when()
    {
        return bundle().getString("bilateral.when");
    }

    @Override
    public String recurrence()
    {
        return bundle().getString("bilateral.recurrence");
    }

    @Override
    public String never()
    {
        return bundle().getString("bilateral.never");
    }

    @Override
    public String today()
    {
        return bundle().getString("bilateral.today");
    }

    @Override
    public String tomorrow()
    {
        return bundle().getString("bilateral.tomorrow");
    }

    @Override
    public String yesterday()
    {
        return bundle().getString("bilateral.yesterday");
    }

    @Override
    public String inDays(long days)
    {
        return format("bilateral.inDays", days);
    }

    @Override
    public String daysAgo(long days)
    {
        return format("bilateral.daysAgo", days);
    }

    @Override
    public String weeksAgo(long weeks)
    {
        return format(weeks == 1 ? "bilateral.weekAgo" : "bilateral.weeksAgo", weeks);
    }

    @Override
    public String every(int weeks, int days)
    {
        var parts = new ArrayList<String>(2);
        if (weeks > 0)
        {
            parts.add(format(weeks == 1 ? "bilateral.every.week" : "bilateral.every.weeks", weeks));
        }
        if (days > 0)
        {
            parts.add(format(days == 1 ? "bilateral.every.day" : "bilateral.every.days", days));
        }
        return format("bilateral.every", String.join(", ", parts));
    }

    /// Passes the argument as a string, because [MessageFormat] formats numbers in the default
    /// locale of the JVM.
    private String format(String key, Object argument)
    {
        return MessageFormat.format(bundle().getString(key), argument.toString());
    }
}

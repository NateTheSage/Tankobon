package me.devsaki.hentoid.mocks;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import net.lachlanmckee.timberjunit.TimberTestRule;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Rule;

import me.devsaki.hentoid.database.ObjectBoxDB;
import timber.log.Timber;

/**
 * Base class for tests that use the database : runs them on a fresh in-memory database
 * (one per test class)
 */
public abstract class AbstractObjectBoxTest {
    private static Class<?> initializedFor = null;

    @Rule
    public TimberTestRule logAllAlwaysRule = TimberTestRule.logAllAlways();

    @BeforeClass
    public static void prepareTimber() {
        Timber.plant(new Timber.DebugTree());
    }

    @Before
    public void setUpDatabase() {
        if (initializedFor == getClass()) return;
        Context context = ApplicationProvider.getApplicationContext();
        ObjectBoxDB.INSTANCE.initInMemory(context);
        initializedFor = getClass();
        prepareData();
    }

    /**
     * Populate the database; called once per test class, after the database is created
     */
    protected void prepareData() {
        // Nothing by default
    }
}

package me.devsaki.hentoid.ui

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Hendroid : the same screens on the newest Android Robolectric has (the default is Android 9,
 * see robolectric.properties): no storage permission, edge-to-edge, recents protection API
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScreensSmokeTestNewestSdk : ScreensSmokeTest()

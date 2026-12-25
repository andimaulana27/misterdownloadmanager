package com.misterdownloadmanager.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What a page's stream message is read as: any page can send the channel anything. */
class StreamFinderTest {
    @Test
    fun aStreamIsItsKindAndAddress() {
        assertEquals(StreamFinder.Found("https://cdn.example/play?id=1", true), StreamFinder.read("m https://cdn.example/play?id=1"))
        assertEquals(StreamFinder.Found("http://cdn.example/a", false), StreamFinder.read("p http://cdn.example/a"))
        assertEquals(StreamFinder.Found("https://cdn.example/v?id=2", false, true), StreamFinder.read("v https://cdn.example/v?id=2"))
    }

    @Test
    fun anythingElseIsNotOne() {
        for (d in listOf("", "m", "m ", "x https://a.example/", "m blob:https://a.example/1", "m file:///data/x", "m https://a.example/ b", "m https://a.example/" + "a".repeat(20000))) {
            assertNull(d, StreamFinder.read(d))
        }
    }
}

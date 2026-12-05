package com.jotapeveloper.piremote.logic

import org.junit.Test
import kotlin.test.assertEquals

class PathsTest {
    @Test
    fun tilde() {
        assertEquals("~/Desktop/app", Paths.tilde("C:\\Users\\bob\\Desktop\\app", "C:\\Users\\bob"))
        assertEquals("~/src", Paths.tilde("/home/ann/src", null))           // guessed home
        assertEquals("~", Paths.tilde("/Users/ann/", "/Users/ann"))
        assertEquals("D:\\work", Paths.tilde("D:\\work", "C:\\Users\\bob"))
        assertEquals("~/x", Paths.tilde("c:/users/BOB/x", "C:\\Users\\bob"))  // windows: any case
    }

    @Test
    fun name() {
        assertEquals("app", Paths.name("C:\\Users\\bob\\app\\"))
        assertEquals("src", Paths.name("/home/ann/src"))
    }
}

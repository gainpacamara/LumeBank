package com.example.notekeeper.data.db

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordHasherTest {

    @Test
    fun correctPasswordVerifies() {
        val salt = PasswordHasher.newSalt()
        val hash = PasswordHasher.hash("secret123", salt)
        assertTrue(PasswordHasher.verify("secret123", salt, hash))
    }

    @Test
    fun wrongPasswordFails() {
        val salt = PasswordHasher.newSalt()
        val hash = PasswordHasher.hash("secret123", salt)
        assertFalse(PasswordHasher.verify("secret124", salt, hash))
    }

    @Test
    fun samePasswordGetsDifferentHashesWithDifferentSalts() {
        assertNotEquals(
            PasswordHasher.hash("secret123", PasswordHasher.newSalt()),
            PasswordHasher.hash("secret123", PasswordHasher.newSalt()),
        )
    }

    @Test
    fun hashIsNotThePlainPassword() {
        val salt = PasswordHasher.newSalt()
        assertFalse(PasswordHasher.hash("secret123", salt).contains("secret123"))
    }
}

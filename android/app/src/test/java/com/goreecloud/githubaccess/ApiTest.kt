package com.goreecloud.githubaccess
import org.junit.Test
import org.junit.Assert.assertEquals
class ApiTest {
 @Test fun validPath(){assertEquals("/repos/GoreeCloud/github-access",repoPath("GoreeCloud/github-access"))}
 @Test(expected=IllegalArgumentException::class) fun traversal(){repoPath("a/..")}
 @Test(expected=IllegalArgumentException::class) fun mismatch(){validateDeletion("a/b","b")}
 @Test fun validConfirmation(){validateDeletion("a/b","a/b")}
}

package com.goreecloud.githubaccess
import org.junit.Test
import org.junit.Assert.assertEquals
class ApiTest {
 @Test fun validPath(){assertEquals("/repos/GoreeCloud/github-access",repoPath("GoreeCloud/github-access"))}
 @Test(expected=IllegalArgumentException::class) fun traversal(){repoPath("a/..")}
 @Test(expected=IllegalArgumentException::class) fun mismatch(){validateDeletion("a/b","b")}
 @Test fun validConfirmation(){validateDeletion("a/b","a/b")}
 @Test fun freshTarget(){validateTarget("a/b",42,"a/b",42,true)}
 @Test(expected=IllegalArgumentException::class) fun changedId(){validateTarget("a/b",42,"a/b",43,true)}
 @Test(expected=IllegalArgumentException::class) fun changedName(){validateTarget("a/b",42,"a/c",42,true)}
 @Test(expected=IllegalArgumentException::class) fun revokedAdmin(){validateTarget("a/b",42,"a/b",42,false)}
 @Test(expected=IllegalArgumentException::class) fun missingIdentity(){validateTarget("a/b",0,"a/b",0,true)}
 @Test fun inspectionIsBounded(){assertEquals(listOf("/repos/a/b/branches?per_page=20","/repos/a/b/commits?per_page=10","/repos/a/b/actions/runs?per_page=10"),inspectionPaths("a/b"))}

 @Test fun readOnlyRejectsWrites(){try{requireWrite(false);org.junit.Assert.fail("Write admitted")}catch(e:IllegalStateException){}}
 @Test fun managementAllowsWrites(){requireWrite(true)}
 @Test fun pinnedContentPath(){assertEquals("/repos/a/b/contents/folder%20x/a%23%3F.kt?ref="+"a".repeat(40),contentPath("a/b",listOf("folder x","a#?.kt"),"a".repeat(40)))}
 @Test(expected=IllegalArgumentException::class) fun rejectFileTraversal(){contentPath("a/b",listOf(".."),"a".repeat(40))}
 @Test(expected=IllegalArgumentException::class) fun rejectUnpinned(){contentPath("a/b",emptyList(),"main")}
 @Test fun decodeUtf8(){assertEquals("abc",decodeFile(3,"base64","YWJj"))}
 @Test(expected=IllegalArgumentException::class) fun rejectBinary(){decodeFile(1,"base64","AA==")}
 @Test(expected=IllegalArgumentException::class) fun rejectOversized(){decodeFile(131073,"base64","YWJj")}
 @Test(expected=IllegalArgumentException::class) fun rejectIncomplete(){decodeFile(2,"base64","YWJj")}
 @Test(expected=java.nio.charset.CharacterCodingException::class) fun rejectMalformedUtf8(){decodeFile(1,"base64","/w==")}
}

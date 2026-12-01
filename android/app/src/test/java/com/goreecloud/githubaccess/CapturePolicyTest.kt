package com.goreecloud.githubaccess
import org.junit.Assert.*
import org.junit.Test
class CapturePolicyTest {
 @Test fun connectedScreensAllowCaptureByDefault(){assertFalse(captureProtected(true,true,false))}
 @Test fun credentialsAndRestorationRemainProtected(){
  assertTrue(captureProtected(false,false,false))
  assertTrue(captureProtected(false,true,false))
  assertTrue(captureProtected(true,false,false))
 }
 @Test fun optionalPrivacyProtectionOverridesDefault(){
  for(restored in listOf(false,true))for(credential in listOf(false,true))assertTrue(captureProtected(restored,credential,true))
 }
}

package com.goreecloud.githubaccess

import android.view.Window
import android.view.WindowManager

/** GoreeShield: credential entry stays protected; owner may allow normal screen captures. */
internal fun captureProtected(restored:Boolean,hasCredential:Boolean,protectAll:Boolean):Boolean =
 !restored || !hasCredential || protectAll

internal fun setCaptureProtection(window:Window,protected:Boolean){
 if(protected)window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
 else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
}

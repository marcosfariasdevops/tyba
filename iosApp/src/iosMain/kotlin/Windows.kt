package io.gitlab.marcosfariasdev.tyba.ios

import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

/** The window the person looks at. */
internal fun keyWindow(): UIWindow? = UIApplication.sharedApplication.connectedScenes.firstNotNullOfOrNull { it as? UIWindowScene }?.keyWindow

/** The screen on top in [keyWindow], which the next one opens over. */
internal fun topController(): UIViewController? = generateSequence(keyWindow()?.rootViewController) { it.presentedViewController }.lastOrNull()

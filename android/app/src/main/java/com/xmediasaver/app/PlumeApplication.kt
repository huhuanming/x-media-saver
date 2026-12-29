package com.xmediasaver.app

import android.app.Application
import com.xmediasaver.app.update.ApkUpdater

class PlumeApplication : Application() {
    val apkUpdater: ApkUpdater by lazy { ApkUpdater(this) }
}

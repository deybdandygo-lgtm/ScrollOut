package com.personal.LessScreen

import android.app.Application
import com.personal.LessScreen.di.AppContainer
import com.personal.LessScreen.di.DefaultAppContainer

class LessScreenApp : Application() {
    val container: AppContainer by lazy { DefaultAppContainer(this) }
}

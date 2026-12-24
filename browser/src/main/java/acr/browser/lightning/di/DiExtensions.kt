package acr.browser.lightning.di

import acr.browser.lightning.Lightning
import android.content.Context

/**
 * The [AppComponent] attached to the application [Context].
 */
val Context.injector: AppComponent
    get() = Lightning.component(this)


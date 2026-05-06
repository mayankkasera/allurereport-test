package com.example.realapidemo.network

import androidx.test.espresso.IdlingResource
import okhttp3.Dispatcher

/**
 * Espresso [IdlingResource] backed by OkHttp's [Dispatcher].
 *
 * App is considered idle when zero HTTP calls are running OR queued.
 *
 * This is the proper replacement for `Thread.sleep(...)` in UI tests.
 * Espresso polls [isIdleNow] before every action/assertion and only
 * proceeds once the network is quiet — no fixed waits, no flakiness.
 */
class OkHttpIdlingResource(
    private val resourceName: String,
    private val dispatcher: Dispatcher
) : IdlingResource {

    @Volatile
    private var callback: IdlingResource.ResourceCallback? = null

    init {
        // Whenever OkHttp's queue drains, notify Espresso right away.
        dispatcher.idleCallback = Runnable {
            callback?.onTransitionToIdle()
        }
    }

    override fun getName(): String = resourceName

    override fun isIdleNow(): Boolean =
        dispatcher.runningCallsCount() == 0 && dispatcher.queuedCallsCount() == 0

    override fun registerIdleTransitionCallback(cb: IdlingResource.ResourceCallback?) {
        this.callback = cb
    }
}

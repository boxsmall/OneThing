package com.boxsmall.onething.core

import android.content.Context
import com.boxsmall.onething.BuildConfig
import com.umeng.analytics.MobclickAgent
import com.umeng.commonsdk.UMConfigure

internal fun buildAnalytics(context: Context) = ConsentAnalytics(UmengBackend(context.applicationContext))

private class UmengBackend(private val context: Context) : AnalyticsBackend {
    override fun start() {
        val key = BuildConfig.UMENG_APP_KEY
        UMConfigure.setLogEnabled(false)
        UMConfigure.enableDeviceIdCollectionInBackground(false)
        UMConfigure.enableImeiCollection(false)
        UMConfigure.enableImsiCollection(false)
        UMConfigure.enableIccidCollection(false)
        UMConfigure.enableWiFiMacCollection(false)
        UMConfigure.enableAplCollection(false)
        UMConfigure.enableInstallReferrerCollection(false)
        UMConfigure.preInit(context, key, "android")
        UMConfigure.submitPolicyGrantResult(context, true)
        UMConfigure.init(context, key, "android", UMConfigure.DEVICE_TYPE_PHONE, null)
    }

    override fun send(event: String, fields: Map<String, String>) {
        if (fields.isEmpty()) MobclickAgent.onEvent(context, event)
        else MobclickAgent.onEventObject(context, event, HashMap<String, Any>(fields))
    }

    override fun stop() {
        MobclickAgent.disable()
    }
}

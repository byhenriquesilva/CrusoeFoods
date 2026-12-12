package com.example.auth

import android.content.Context
import android.content.Intent
import android.util.Log
import com.crusoefoods.BuildConfig
import com.crusoefoods.R
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val APP_CHECK_META_PREFS = "turnolog_app_check_meta"
private const val KEY_HARNESS_TOKEN_CONFIGURED = "harness_token_configured"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

internal enum class AppCheckInstalledProvider {
    DEBUG_HARNESS,
    RECAPTCHA,
    DEBUG_FALLBACK,
    NONE,
}

internal fun configureAppCheck(context: Context, intent: Intent?): AppCheckInstalledProvider {
    return try {
        val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
        val persistenceKey = app?.persistenceKey ?: FirebaseApp.getInstance().persistenceKey

        if (BuildConfig.DEBUG) {
            val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()?.takeIf { it.isNotEmpty() }
            val debugPrefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val metaPrefs = context.getSharedPreferences(APP_CHECK_META_PREFS, Context.MODE_PRIVATE)

            if (intentDebugToken != null) {
                // CRITICAL: synchronous commit() ensures DebugAppCheckProviderFactory reads
                // the harness-provided token immediately on first Firebase call.
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, intentDebugToken)
                    .commit()
                metaPrefs.edit()
                    .putBoolean(KEY_HARNESS_TOKEN_CONFIGURED, true)
                    .commit()
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed with harness token.")
                return AppCheckInstalledProvider.DEBUG_HARNESS
            }

            val hasVerifiedHarnessToken =
                metaPrefs.getBoolean(KEY_HARNESS_TOKEN_CONFIGURED, false) &&
                    !debugPrefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()

            if (hasVerifiedHarnessToken) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed with cached harness token.")
                return AppCheckInstalledProvider.DEBUG_HARNESS
            }

            // On a physical device running a Debug APK outside the emulator harness,
            // DebugAppCheckProviderFactory generates an unregistered random UUID that Firebase rejects
            // with "Firebase App Check token is invalid". Clear any unverified local secret and
            // use reCAPTCHA Enterprise when configured.
            if (debugPrefs.contains(DEBUG_SECRET_KEY)) {
                debugPrefs.edit().remove(DEBUG_SECRET_KEY).commit()
            }

            val siteKey = resolveRecaptchaSiteKey(context)
            if (!siteKey.isNullOrBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed (debug build without harness token).")
                AppCheckInstalledProvider.RECAPTCHA
            } else {
                Log.w(TAG, "No debug token or recaptcha_site_key available; falling back to DebugAppCheckProviderFactory.")
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                AppCheckInstalledProvider.DEBUG_FALLBACK
            }
        } else {
            val siteKey = resolveRecaptchaSiteKey(context)
            if (!siteKey.isNullOrBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                AppCheckInstalledProvider.RECAPTCHA
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found or blank.")
                AppCheckInstalledProvider.NONE
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        AppCheckInstalledProvider.NONE
    }
}

private fun resolveRecaptchaSiteKey(context: Context): String? {
    val byNameResId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (byNameResId != 0) {
        val value = runCatching { context.getString(byNameResId) }.getOrNull()?.trim()
        if (!value.isNullOrEmpty()) return value
    }
    return runCatching { context.getString(R.string.recaptcha_site_key).trim() }
        .getOrNull()
        ?.takeIf { it.isNotEmpty() }
}

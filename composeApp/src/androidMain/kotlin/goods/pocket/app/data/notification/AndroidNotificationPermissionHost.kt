package goods.pocket.app.data.notification

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.lifecycle.Lifecycle
import goods.pocket.app.R
import goods.pocket.app.domain.notification.NotificationPermission
import java.lang.ref.WeakReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Activity-owned launcher; the process bridge holds only a weak reference to this host. */
internal class AndroidNotificationPermissionHost(private val activity: ComponentActivity) {
    private val state = AndroidNotificationPermissionState(activity.applicationContext)
    private var rationale: AlertDialog? = null
    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val hasDecision = granted || state.hasDecision() || shouldShowRationale()
        state.recordDecision(hasDecision)
        AndroidNotificationPermissionBridge.complete(state.permission())
    }

    init {
        AndroidNotificationPermissionBridge.register(this)
    }

    fun onResume() {
        AndroidNotificationPermissionBridge.resume(this)
    }

    fun onDestroy() {
        rationale?.dismiss()
        rationale = null
        AndroidNotificationPermissionBridge.detach(this, activity.isChangingConfigurations)
    }

    fun permission(): NotificationPermission = state.permission()

    fun continueRequest() {
        check(
            activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                !activity.isFinishing &&
                !activity.isDestroyed,
        ) {
            "Notification permission requires a visible activity"
        }
        val current = state.permission()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            current == NotificationPermission.GRANTED
        ) {
            AndroidNotificationPermissionBridge.complete(current)
            return
        }
        if (shouldShowRationale()) {
            if (rationale?.isShowing == true) return
            rationale = AlertDialog.Builder(activity)
                .setTitle(R.string.notification_permission_title)
                .setMessage(R.string.notification_permission_rationale)
                .setPositiveButton(R.string.notification_permission_continue) { _, _ ->
                    launchRequest()
                }
                .setNegativeButton(R.string.notification_permission_cancel) { _, _ ->
                    AndroidNotificationPermissionBridge.complete(state.permission())
                }
                .setOnCancelListener {
                    AndroidNotificationPermissionBridge.complete(state.permission())
                }
                .show()
        } else {
            launchRequest()
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun launchRequest() {
        AndroidNotificationPermissionBridge.markSystemRequestStarted()
        try {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } catch (cancelled: CancellationException) {
            AndroidNotificationPermissionBridge.fail(cancelled)
            throw cancelled
        } catch (failure: Exception) {
            AndroidNotificationPermissionBridge.fail(failure)
        }
    }

    private fun shouldShowRationale(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
}

/** Only used on the main thread. A pending system result survives configuration recreation. */
internal object AndroidNotificationPermissionBridge {
    private var host = WeakReference<AndroidNotificationPermissionHost>(null)
    private var pending: CompletableDeferred<NotificationPermission>? = null
    private var isSystemRequestInFlight = false

    fun register(current: AndroidNotificationPermissionHost) {
        host = WeakReference(current)
    }

    fun resume(current: AndroidNotificationPermissionHost) {
        host = WeakReference(current)
        if (pending?.isActive == true && !isSystemRequestInFlight) {
            try {
                current.continueRequest()
            } catch (cancelled: CancellationException) {
                fail(cancelled)
                throw cancelled
            } catch (failure: Exception) {
                fail(failure)
            }
        }
    }

    fun detach(current: AndroidNotificationPermissionHost, isChangingConfigurations: Boolean) {
        if (host.get() !== current) return
        host.clear()
        if (!isChangingConfigurations && pending != null) complete(current.permission())
    }

    suspend fun request(): NotificationPermission {
        val result = withContext(Dispatchers.Main.immediate) {
            pending?.takeIf { it.isActive } ?: run {
                val current =
                    checkNotNull(host.get()) { "Notification permission activity is unavailable" }
                val created = CompletableDeferred<NotificationPermission>()
                pending = created
                try {
                    current.continueRequest()
                } catch (cancelled: CancellationException) {
                    fail(cancelled)
                    throw cancelled
                } catch (failure: Exception) {
                    fail(failure)
                }
                created
            }
        }
        return result.await()
    }

    fun markSystemRequestStarted() {
        isSystemRequestInFlight = true
    }

    fun complete(permission: NotificationPermission) {
        isSystemRequestInFlight = false
        pending?.complete(permission)
        pending = null
    }

    fun fail(failure: Exception) {
        isSystemRequestInFlight = false
        pending?.completeExceptionally(failure)
        pending = null
    }
}

internal class AndroidNotificationPermissionState(context: Context) {
    private val context = context.applicationContext
    private val preferences = context.getSharedPreferences(
        "goods_pocket_notification_permission",
        Context.MODE_PRIVATE,
    )
    private val notifications = context.getSystemService(NotificationManager::class.java)

    fun permission(): NotificationPermission {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return if (hasDecision()) {
                NotificationPermission.DENIED
            } else {
                NotificationPermission.NOT_REQUESTED
            }
        }
        val channelBlocked =
            notifications.getNotificationChannel(REMINDER_CHANNEL_ID)?.importance ==
                NotificationManager.IMPORTANCE_NONE
        return if (notifications.areNotificationsEnabled() && !channelBlocked) {
            NotificationPermission.GRANTED
        } else {
            NotificationPermission.DENIED
        }
    }

    fun hasDecision(): Boolean = preferences.getBoolean("has_decision", false)

    fun recordDecision(hasDecision: Boolean) {
        preferences.edit().putBoolean("has_decision", hasDecision).apply()
    }
}

internal fun NotificationPermission.canDeliver(): Boolean = this == NotificationPermission.GRANTED

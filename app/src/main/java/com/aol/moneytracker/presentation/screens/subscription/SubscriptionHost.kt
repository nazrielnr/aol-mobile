package com.aol.moneytracker.presentation.screens.subscription

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.aol.moneytracker.MoneyTrackerApp
import com.aol.moneytracker.data.local.entity.toEntity
import com.aol.moneytracker.domain.model.Subscription
import com.aol.moneytracker.presentation.screens.wallet.LiftSpring
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Which subscription is open and which form is up, for any screen that shows subscriptions. One
 * number, [lift], drives the move, as with a wallet card: 0 where it was tapped, 1 for the open
 * page.
 */
@Stable
internal class SubscriptionHost(
    private val scope: CoroutineScope,
    private val view: View,
    openId: String?,
    editingId: String?,
    adding: Boolean
) {
    var openId by mutableStateOf(openId)
    var editingId by mutableStateOf(editingId)
    var adding by mutableStateOf(adding)

    val lift = Animatable(if (openId == null) 0f else 1f)
    val histories = mutableStateMapOf<String, LazyListState>()

    /** Runs before anything comes up over the screen. */
    var beforeOpening: () -> Unit = {}

    private var move: Job? = null

    fun edit(id: String?) {
        beforeOpening()
        if (id == null) adding = true else editingId = id
    }

    fun open(id: String) {
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        beforeOpening()
        move?.cancel()
        openId = id
        move = scope.launch {
            // Building the page takes one long frame; a move started before it would skip ahead.
            repeat(2) { withFrameNanos { } }
            lift.animateTo(1f, LiftSpring)
        }
    }

    fun close() {
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        move?.cancel()
        move = scope.launch {
            // Back to the top first, so that the card is there to fly home.
            openId?.let { histories[it] }?.animateScrollToItem(0)
            lift.animateTo(0f, LiftSpring)
            openId = null
        }
    }

    fun liftBack() {
        scope.launch { lift.animateTo(1f, LiftSpring) }
    }

    /** The open card follows a back gesture part of the way before it is let go. */
    suspend fun follow(progress: Float) {
        move?.cancel()
        lift.snapTo(1f - progress * 0.4f)
    }

    /** Drops the open page at once, for a subscription that no longer exists. */
    suspend fun drop() {
        openId = null
        lift.snapTo(0f)
    }
}

@Composable
internal fun rememberSubscriptionHost(
    subscriptions: List<Subscription>?,
    isActive: Boolean
): SubscriptionHost {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val host = rememberSaveable(
        saver = listSaver<SubscriptionHost, Any?>(
            save = { listOf(it.openId, it.editingId, it.adding) },
            restore = {
                SubscriptionHost(scope, view, it[0] as String?, it[1] as String?, it[2] as Boolean)
            }
        )
    ) { SubscriptionHost(scope, view, null, null, false) }

    // Deleted while open.
    LaunchedEffect(host.openId, subscriptions) {
        val id = host.openId
        if (id != null && subscriptions != null && subscriptions.none { it.id == id }) host.drop()
    }
    PredictiveBackHandler(enabled = isActive && host.openId != null) { events ->
        try {
            events.collect { host.follow(it.progress) }
            host.close()
        } catch (cancelled: CancellationException) {
            host.liftBack()
            throw cancelled
        }
    }
    return host
}

/** The form for a new subscription or a changed one, when [host] has asked for it. */
@Composable
internal fun SubscriptionForms(host: SubscriptionHost, subscriptions: List<Subscription>?) {
    val app = LocalContext.current.applicationContext as MoneyTrackerApp
    val editing = remember(host.editingId, subscriptions) {
        subscriptions?.firstOrNull { it.id == host.editingId }
    }
    if (!host.adding && editing == null) return

    SubscriptionSheet(
        initial = editing,
        onDismiss = {
            host.adding = false
            host.editingId = null
        },
        onSave = { saved ->
            app.applicationScope.launch(Dispatchers.IO) {
                app.database.subscriptionDao().save(saved.toEntity())
            }
        },
        onDelete = { id ->
            app.applicationScope.launch(Dispatchers.IO) {
                app.database.subscriptionDao().deleteById(id)
            }
        }
    )
}

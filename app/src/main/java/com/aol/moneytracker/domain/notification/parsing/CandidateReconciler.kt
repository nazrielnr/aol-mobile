package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.TransactionCandidate
import com.aol.moneytracker.domain.notification.NotificationSource
import com.aol.moneytracker.domain.notification.NotificationSourceRegistry
import java.util.Locale
import kotlin.math.abs

/**
 * Relates a freshly parsed candidate to the pending candidates around it.
 *
 * One real-world money movement often produces several notifications:
 * - moving money between the user's own accounts notifies both apps
 *   (KROM "Transaksi E-Wallet Rp10.000 berhasil" + GoPay "Top up Rp10.000
 *   via KROM udah masuk");
 * - one app can post two notifications for the same event (GoPay "Top up
 *   berhasil" and "Anda telah menerima ... Rp10.000" a fraction of a second
 *   apart).
 *
 * Counting each of those as its own expense/income inflates both sides of the
 * ledger, so this decides which ones are the same event. It is pure and only
 * reads its inputs; the caller applies the decision.
 */
object CandidateReconciler {

    /** Same app, same amount: reposts and split notifications arrive within seconds. */
    const val SAME_SOURCE_WINDOW_MILLIS = 2L * 60L * 1000L

    /** Different apps, same amount, opposite direction: transfers land within minutes. */
    const val CROSS_SOURCE_WINDOW_MILLIS = 10L * 60L * 1000L

    /**
     * Largest admin fee accepted between the two legs of a transfer: the sender
     * pays amount + fee (GoPay -> ShopeePay Rp11.000 for a Rp10.000 top-up;
     * BI-FAST Rp2.500, online transfer Rp6.500).
     */
    const val MAX_TRANSFER_FEE = 7_500L

    sealed interface Decision {
        data object Independent : Decision

        /** [newCandidate] repeats [existingId]; drop it, optionally retagging the original. */
        data class DuplicateOf(val existingId: Long, val existingKind: CandidateKind?) : Decision

        /** Both legs of a transfer between the user's own accounts. */
        data class InternalTransfer(val counterpartId: Long) : Decision
    }

    private enum class Flow { OUT, IN, EITHER }

    fun reconcile(
        newCandidate: TransactionCandidate,
        recentPending: List<TransactionCandidate>
    ): Decision {
        val amount = newCandidate.amount ?: return Decision.Independent
        if (amount <= 0L) return Decision.Independent

        val nearbyAnyAmount = recentPending
            .asSequence()
            .filter { it.id != newCandidate.id && it.amount != null }
            .sortedBy { abs(it.occurredAtMillis - newCandidate.occurredAtMillis) }
            .toList()
        val nearby = recentPending
            .asSequence()
            .filter { it.id != newCandidate.id && it.amount == amount }
            .sortedBy { abs(it.occurredAtMillis - newCandidate.occurredAtMillis) }
            .toList()

        // 1. Same app (or an app that reports the same payments), same event.
        nearby.firstOrNull { other ->
            reportSameEvents(other.sourceKey, newCandidate.sourceKey) &&
                abs(other.occurredAtMillis - newCandidate.occurredAtMillis) <= SAME_SOURCE_WINDOW_MILLIS &&
                isSameEvent(other.kind, newCandidate.kind)
        }?.let { other ->
            val retag = if (newCandidate.kind == CandidateKind.TRANSFER && other.kind != CandidateKind.TRANSFER) {
                CandidateKind.TRANSFER
            } else {
                null
            }
            return Decision.DuplicateOf(existingId = other.id, existingKind = retag)
        }

        // 2. Two different apps, opposite directions: money moved between own accounts.
        nearby.firstOrNull { other ->
            !reportSameEvents(other.sourceKey, newCandidate.sourceKey) &&
                abs(other.occurredAtMillis - newCandidate.occurredAtMillis) <= CROSS_SOURCE_WINDOW_MILLIS &&
                areOpposite(flowOf(other.kind), flowOf(newCandidate.kind))
        }?.let { other ->
            return Decision.InternalTransfer(counterpartId = other.id)
        }

        // 3. Same as 2, but the sender also paid an admin fee. Only accepted when
        //    one side names the other's institution, since amounts no longer match.
        nearbyAnyAmount.firstOrNull { other ->
            !reportSameEvents(other.sourceKey, newCandidate.sourceKey) &&
                abs(other.occurredAtMillis - newCandidate.occurredAtMillis) <= CROSS_SOURCE_WINDOW_MILLIS &&
                areOpposite(flowOf(other.kind), flowOf(newCandidate.kind)) &&
                isFeeGap(newCandidate, other) &&
                (namesSource(newCandidate, other.sourceKey) || namesSource(other, newCandidate.sourceKey))
        }?.let { other ->
            return Decision.InternalTransfer(counterpartId = other.id)
        }

        return Decision.Independent
    }

    /**
     * The registered institution a counterparty name refers to, when it is not
     * the source itself: "KROM NAZRIEL NUR RIFKY" seen from GoPay -> Krom,
     * "DOMPET ANAK BANGSA" seen from Krom -> GoPay. Used as a hint that money
     * may have moved between the user's own accounts.
     */
    fun counterpartyInstitution(candidate: TransactionCandidate): String? =
        counterpartySource(candidate)?.displayName

    fun counterpartySource(candidate: TransactionCandidate): NotificationSource? {
        val description = candidate.description?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            ?: return null
        val padded = " ${description.replace(Regex("[^a-z0-9 ]"), " ")} "
        val own = NotificationSourceRegistry.byKey(candidate.sourceKey)?.sameEventSourceKeys.orEmpty()
        return NotificationSourceRegistry.all
            .asSequence()
            .filter { it.key != candidate.sourceKey && it.key !in own }
            .firstOrNull { source ->
                source.counterpartyAliases.any { alias -> padded.contains(" $alias ") }
            }
    }

    /**
     * For two candidates already judged opposite legs of one transfer, whether
     * [kind] is the leg where money left. A top-up (TRANSFER) is money arriving.
     */
    fun isOutflowSide(kind: CandidateKind, otherKind: CandidateKind): Boolean = when (kind) {
        CandidateKind.EXPENSE, CandidateKind.UNKNOWN -> true
        CandidateKind.INCOME, CandidateKind.REFUND -> false
        CandidateKind.TRANSFER -> otherKind == CandidateKind.INCOME
    }

    /** The out leg is larger than the in leg by no more than an admin fee. */
    private fun isFeeGap(a: TransactionCandidate, b: TransactionCandidate): Boolean {
        val aOut = isOutflowSide(a.kind, b.kind)
        val out = (if (aOut) a.amount else b.amount) ?: return false
        val inAmount = (if (aOut) b.amount else a.amount) ?: return false
        val fee = out - inAmount
        return fee in 1..MAX_TRANSFER_FEE
    }

    /** [candidate]'s counterparty text names the institution behind [sourceKey]. */
    private fun namesSource(candidate: TransactionCandidate, sourceKey: String?): Boolean {
        val source = NotificationSourceRegistry.byKey(sourceKey) ?: return false
        val text = candidate.description?.lowercase(Locale.ROOT) ?: return false
        val padded = " ${text.replace(Regex("[^a-z0-9 ]"), " ")} "
        return source.counterpartyAliases.any { padded.contains(" $it ") }
    }

    private fun reportSameEvents(a: String?, b: String?): Boolean {
        if (a == b) return true
        val linked = NotificationSourceRegistry.byKey(a)?.sameEventSourceKeys.orEmpty()
        return b != null && b in linked
    }

    private fun isSameEvent(a: CandidateKind, b: CandidateKind): Boolean {
        if (a == b) return true
        // A top-up (TRANSFER) and its "you received" twin (INCOME) are one event.
        val pair = setOf(a, b)
        return pair == setOf(CandidateKind.TRANSFER, CandidateKind.INCOME)
    }

    private fun flowOf(kind: CandidateKind): Flow? = when (kind) {
        CandidateKind.EXPENSE, CandidateKind.UNKNOWN -> Flow.OUT
        CandidateKind.INCOME -> Flow.IN
        CandidateKind.TRANSFER -> Flow.EITHER
        CandidateKind.REFUND -> null
    }

    private fun areOpposite(a: Flow?, b: Flow?): Boolean {
        if (a == null || b == null) return false
        if (a == Flow.EITHER && b == Flow.EITHER) return false
        if (a == Flow.EITHER || b == Flow.EITHER) return true
        return a != b
    }
}

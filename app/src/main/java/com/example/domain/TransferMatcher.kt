package com.example.domain

import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.CustomerStatus
import com.example.data.local.entity.TransferEntity
import kotlin.math.max
import kotlin.math.min

data class CustomerMatchCandidate(
    val customer: CustomerWithBalance,
    val confidenceScore: Int,
    val reasons: List<String>
) {
    val isHighConfidence: Boolean get() = confidenceScore >= 80
}

data class DuplicateCustomerGroup(
    val primary: CustomerWithBalance,
    val duplicates: List<CustomerWithBalance>,
    val reason: String
)

object TransferMatcher {

    fun findMatches(
        transfer: TransferEntity,
        customers: List<CustomerWithBalance>
    ): List<CustomerMatchCandidate> {
        val activeCustomers = customers.filter { it.customer.status == CustomerStatus.ACTIVE }
        val senderNorm = Formatters.normalizeName(transfer.senderName)
        val receiverNorm = Formatters.normalizeName(transfer.receiverName)
        val senderPhoneNorm = Formatters.normalizePhone(transfer.senderPhone)
        val receiverPhoneNorm = Formatters.normalizePhone(transfer.receiverPhone)
        val notesNorm = Formatters.normalizeName(transfer.notes)
        val refNorm = Formatters.normalizeReference(transfer.referenceNumber)

        val candidates = mutableListOf<CustomerMatchCandidate>()

        for (cwb in activeCustomers) {
            val c = cwb.customer
            var score = 0
            val reasons = mutableListOf<String>()

            val custNameNorm = Formatters.normalizeName(c.fullName)
            val custPhoneNorm = Formatters.normalizePhone(c.phoneNumber)
            val custAltPhoneNorm = Formatters.normalizePhone(c.alternativePhone)
            val custAccNorm = Formatters.normalizeReference(c.accountNumber)

            // 1. Account Number in notes/reference/sender/receiver
            if (custAccNorm.isNotBlank() &&
                (notesNorm.contains(custAccNorm) || refNorm.contains(custAccNorm))
            ) {
                score += 92
                reasons.add("تطابق رقم الحساب (${c.accountNumber})")
            }

            // 2. Phone number matching (Sender or Receiver)
            val phoneMatch = matchPhones(custPhoneNorm, custAltPhoneNorm, senderPhoneNorm, receiverPhoneNorm)
            if (phoneMatch != null) {
                score = max(score, phoneMatch.first)
                reasons.add(phoneMatch.second)
            }

            // 3. Name matching (Sender or Receiver against Full Name)
            if (custNameNorm.isNotBlank()) {
                val senderSim = tokenSimilarity(custNameNorm, senderNorm)
                val receiverSim = tokenSimilarity(custNameNorm, receiverNorm)
                val bestSim = max(senderSim, receiverSim)
                val matchedLabel = if (senderSim >= receiverSim) "اسم المرسل" else "اسم المستلم"

                when {
                    bestSim >= 0.95 -> {
                        score = max(score, 88)
                        if (phoneMatch != null) score = min(100, score + 10)
                        reasons.add("تطابق تام مع $matchedLabel")
                    }
                    bestSim >= 0.70 -> {
                        val pts = (bestSim * 80).toInt()
                        score = max(score, pts)
                        if (phoneMatch != null) score = min(98, score + 8)
                        reasons.add("تشابه قوي مع $matchedLabel (${(bestSim * 100).toInt()}%)")
                    }
                    bestSim >= 0.45 -> {
                        val pts = (bestSim * 65).toInt()
                        score = max(score, pts)
                        reasons.add("تشابه جزئي مع $matchedLabel (${(bestSim * 100).toInt()}%)")
                    }
                }
            }

            // 4. Notes contain customer name
            if (custNameNorm.length >= 4 && notesNorm.contains(custNameNorm)) {
                score = max(score, 75)
                reasons.add("ذكر اسم العميل في الملاحظات")
            }

            if (score >= 30) {
                candidates.add(
                    CustomerMatchCandidate(
                        customer = cwb,
                        confidenceScore = score.coerceIn(0, 100),
                        reasons = reasons.distinct()
                    )
                )
            }
        }

        return candidates.sortedByDescending { it.confidenceScore }
    }

    private fun matchPhones(
        custPhone: String,
        custAltPhone: String,
        senderPhone: String,
        receiverPhone: String
    ): Pair<Int, String>? {
        val custPhones = listOf(custPhone, custAltPhone).filter { it.length >= 6 }
        val trPhones = listOf(
            senderPhone to "هاتف المرسل",
            receiverPhone to "هاتف المستلم"
        ).filter { it.first.length >= 6 }

        for (cp in custPhones) {
            for ((tp, label) in trPhones) {
                if (cp == tp) {
                    return 95 to "تطابق تام مع $label"
                }
                val suffixLen = min(9, min(cp.length, tp.length))
                if (suffixLen >= 7 && cp.takeLast(suffixLen) == tp.takeLast(suffixLen)) {
                    return 88 to "تطابق رقم $label"
                }
            }
        }
        return null
    }

    fun tokenSimilarity(a: String, b: String): Double {
        if (a.isBlank() || b.isBlank()) return 0.0
        if (a == b) return 1.0
        val tokensA = a.split(" ").filter { it.isNotBlank() }.toSet()
        val tokensB = b.split(" ").filter { it.isNotBlank() }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
        val intersection = tokensA.intersect(tokensB).size.toDouble()
        val union = tokensA.union(tokensB).size.toDouble()
        val jaccard = intersection / union
        val containment = intersection / min(tokensA.size, tokensB.size).toDouble()
        return (jaccard * 0.65) + (containment * 0.35)
    }

    fun detectDuplicateCustomers(customers: List<CustomerWithBalance>): List<DuplicateCustomerGroup> {
        val groups = mutableListOf<DuplicateCustomerGroup>()
        val visited = mutableSetOf<Long>()

        for (i in customers.indices) {
            val base = customers[i]
            if (base.customer.id in visited) continue
            val baseName = Formatters.normalizeName(base.customer.fullName)
            val basePhone = Formatters.normalizePhone(base.customer.phoneNumber)

            val matches = mutableListOf<CustomerWithBalance>()
            val reasons = mutableSetOf<String>()

            for (j in (i + 1) until customers.size) {
                val other = customers[j]
                if (other.customer.id in visited) continue
                val otherName = Formatters.normalizeName(other.customer.fullName)
                val otherPhone = Formatters.normalizePhone(other.customer.phoneNumber)

                val samePhone = basePhone.length >= 7 && otherPhone.length >= 7 &&
                    basePhone.takeLast(8) == otherPhone.takeLast(8)
                val sameName = baseName.isNotBlank() && tokenSimilarity(baseName, otherName) >= 0.85

                if (samePhone || sameName) {
                    matches.add(other)
                    visited.add(other.customer.id)
                    if (samePhone) reasons.add("تطابق رقم الهاتف")
                    if (sameName) reasons.add("تشابه الاسم")
                }
            }

            if (matches.isNotEmpty()) {
                visited.add(base.customer.id)
                groups.add(
                    DuplicateCustomerGroup(
                        primary = base,
                        duplicates = matches,
                        reason = reasons.joinToString(" و ")
                    )
                )
            }
        }
        return groups
    }

    fun findPotentialDuplicateForForm(
        fullName: String,
        phone: String,
        accountNumber: String,
        existing: List<CustomerEntity>,
        excludeId: Long? = null
    ): List<CustomerEntity> {
        val normName = Formatters.normalizeName(fullName)
        val normPhone = Formatters.normalizePhone(phone)
        val normAcc = Formatters.normalizeReference(accountNumber)

        return existing.filter { c ->
            if (excludeId != null && c.id == excludeId) return@filter false
            val cName = Formatters.normalizeName(c.fullName)
            val cPhone = Formatters.normalizePhone(c.phoneNumber)
            val cAcc = Formatters.normalizeReference(c.accountNumber)

            val accMatch = normAcc.isNotBlank() && cAcc == normAcc
            val phoneMatch = normPhone.length >= 7 && cPhone.length >= 7 &&
                normPhone.takeLast(8) == cPhone.takeLast(8)
            val nameMatch = normName.length >= 3 && tokenSimilarity(normName, cName) >= 0.85
            accMatch || phoneMatch || nameMatch
        }
    }
}

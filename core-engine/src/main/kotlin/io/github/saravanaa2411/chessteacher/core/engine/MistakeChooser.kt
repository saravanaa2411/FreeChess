package io.github.saravanaa2411.chessteacher.core.engine

import io.github.saravanaa2411.chessteacher.core.chess.MoveFeatures
import kotlin.random.Random

/** The kind of beginner mistake a bot made. */
enum class MistakeKind(val label: String) {
    MISSED_TACTIC("Missed tactic"),
    HUNG_A_PIECE("Hung a piece"),
    PASSIVE_MOVE("Passive move"),
    MISSED_MATE("Missed mate"),
    MISSED_FREE_CAPTURE("Missed free capture"),
}

/** One move from [MistakeChooser]: the move, and whether it was a deliberate mistake. */
data class ChosenMove(
    val move: String,
    val wasMistake: Boolean,
    val kind: MistakeKind? = null,
)

/**
 * Picks beginner mistakes for a weak bot from the engine's top MultiPV lines.
 *
 * Pure Kotlin, no Android. The caller passes the candidates, the features of every legal
 * move, the profile and the random source. [features] must contain an entry for every legal
 * move: a candidate without an entry counts as illegal and is never chosen.
 *
 * A mistake must lose between [MistakeProfile.minLossCp] and [MistakeProfile.allowedLossCp]
 * against the best line, so the mistake is visible but still plausible.
 *
 * Guards (always): no illegal move, no queen thrown away for nothing, no mate in 1 against
 * us below the top allowed-loss tier, no mistake when the bot is already losing by more
 * than [MistakeProfiles.NO_MISTAKE_BELOW_SCORE_CP], no mistake with one legal move, no
 * mistake when there is no legal candidate inside the loss band.
 */
object MistakeChooser {

    /**
     * Returns the chosen move, or null when there is no legal candidate at all.
     *
     * A non-mistake result is the best legal candidate. The caller may let its style step
     * pick the move instead when [ChosenMove.wasMistake] is false.
     */
    fun choose(
        candidates: List<CandidateMove>,
        features: Map<String, MoveFeatures>,
        profile: MistakeProfile,
        rng: Random,
    ): ChosenMove? {
        val legal = candidates.filter { features.containsKey(it.uci) }
        if (legal.isEmpty()) return null
        val sorted = legal.sortedWith(
            compareByDescending<CandidateMove> { it.strength }.thenBy { it.uci },
        )
        val best = sorted.first()
        val normal = ChosenMove(best.uci, wasMistake = false, kind = null)
        if (sorted.size == 1) return normal
        val bestFeatures = features[best.uci] ?: MoveFeatures()

        // Miss our own mate in 1.
        val mateInOneExists = sorted.any { it.mateIn == 1 }
        if (mateInOneExists) {
            if (profile.missMateInOneChance <= 0.0) return normal
            if (rng.nextDouble() >= profile.missMateInOneChance) return normal
            val nonMate = sorted.filter { it.mateIn != 1 && !it.isMateForUs && !it.isMated }
            if (nonMate.isEmpty()) return normal
            // The best non-mate move counts too: missing the mate means any non-mate move.
            val bestNonMate = nonMate.first()
            val pool = nonMate.filter { candidate ->
                candidate.uci == bestNonMate.uci ||
                    bestNonMate.strength - candidate.strength <= profile.allowedLossCp
            }
            val guarded = guardFilter(pool, features, profile, rng)
            val pick = weightedPick(guarded, features, rng, bestFeatures) ?: return normal
            return ChosenMove(pick.uci, wasMistake = true, kind = MistakeKind.MISSED_MATE)
        }

        // Fight on when already losing badly.
        if (best.mateIn == null && best.strength < MistakeProfiles.NO_MISTAKE_BELOW_SCORE_CP) {
            return normal
        }

        // Ignore a free piece the human left hanging.
        if (profile.missFreeCaptureChance > 0.0 && best.scoreCp != null &&
            features[best.uci]?.isCapture == true && isFreeCapture(best, sorted)
        ) {
            if (rng.nextDouble() >= profile.missFreeCaptureChance) return normal
            val pool = weakenWithin(sorted, best, profile)
            val guarded = guardFilter(pool, features, profile, rng)
            val pick = weightedPick(guarded, features, rng, bestFeatures) ?: return normal
            return ChosenMove(pick.uci, wasMistake = true, kind = MistakeKind.MISSED_FREE_CAPTURE)
        }

        // A normal move.
        if (rng.nextDouble() >= profile.mistakeChance) return normal

        // A deliberate mistake inside the allowed loss.
        if (profile.allowedLossCp <= 0) return normal
        val pool = weakenWithin(sorted, best, profile)
        val guarded = guardFilter(pool, features, profile, rng)
        val pick = weightedPick(guarded, features, rng, bestFeatures) ?: return normal
        return ChosenMove(pick.uci, wasMistake = true, kind = classify(pick, features))
    }

    /**
     * Weaker legal lines than [best] whose loss is inside the band
     * [MistakeProfile.minLossCp] to [MistakeProfile.allowedLossCp], best first.
     */
    private fun weakenWithin(
        sorted: List<CandidateMove>,
        best: CandidateMove,
        profile: MistakeProfile,
    ): List<CandidateMove> {
        val bestStrength = best.strength
        val bestIsMated = best.isMated
        return sorted.filter { candidate ->
            if (candidate.uci == best.uci) return@filter false
            if (candidate.isMated && !bestIsMated) return@filter false
            val loss = bestStrength - candidate.strength
            loss >= profile.minLossCp && loss <= profile.allowedLossCp
        }
    }

    /** True when [best] wins a free piece over the next best legal line. */
    private fun isFreeCapture(best: CandidateMove, sorted: List<CandidateMove>): Boolean {
        val other = sorted.firstOrNull { it.uci != best.uci } ?: return false
        return best.strength - other.strength >= MistakeProfiles.FREE_CAPTURE_MIN_GAIN_CP
    }

    /** The always-on guard rails for mistake candidates. */
    private fun guardFilter(
        pool: List<CandidateMove>,
        features: Map<String, MoveFeatures>,
        profile: MistakeProfile,
        rng: Random,
    ): List<CandidateMove> {
        val noQueen = pool.filter { features[it.uci]?.hangsQueen != true }
        val hasMateHazard = noQueen.any { features[it.uci]?.allowsMateInOne == true }
        if (!hasMateHazard) return noQueen
        if (profile.allowedLossCp < MistakeProfiles.MAX_ALLOWED_LOSS_CP) {
            return noQueen.filter { features[it.uci]?.allowsMateInOne != true }
        }
        // Top tier: the rng may allow a mate in 1 against us now and then.
        val allow = rng.nextDouble() < MistakeProfiles.MATE_IN_ONE_ALLOW_CHANCE
        return if (allow) noQueen else noQueen.filter { features[it.uci]?.allowsMateInOne != true }
    }

    /** Picks one candidate, weighted toward moves a human beginner plausibly plays. */
    private fun weightedPick(
        pool: List<CandidateMove>,
        features: Map<String, MoveFeatures>,
        rng: Random,
        bestFeatures: MoveFeatures = MoveFeatures(),
    ): CandidateMove? {
        if (pool.isEmpty()) return null
        val ordered = pool.sortedWith(
            compareByDescending<CandidateMove> { it.strength }.thenBy { it.uci },
        )
        val total = ordered.sumOf { weight(it, features[it.uci] ?: MoveFeatures(), bestFeatures) }
        if (total <= 0.0) return ordered.first()
        var roll = rng.nextDouble() * total
        for (candidate in ordered) {
            roll -= weight(candidate, features[candidate.uci] ?: MoveFeatures(), bestFeatures)
            if (roll < 0.0) return candidate
        }
        return ordered.last()
    }

    private fun weight(candidate: CandidateMove, f: MoveFeatures, bestFeatures: MoveFeatures): Double {
        var w = MistakeProfiles.MISTAKE_BASE_WEIGHT
        val quiet = !f.isCapture && !f.givesCheck && !f.isPromotion
        if (quiet) w += MistakeProfiles.MISTAKE_QUIET_BONUS
        if (f.leavesHangingPiece) w += MistakeProfiles.MISTAKE_HANGING_PIECE_BONUS
        if (f.retreatsPiece) w += MistakeProfiles.MISTAKE_RETREAT_BONUS
        if (f.isCapture) w += MistakeProfiles.MISTAKE_CAPTURE_BONUS
        if (f.givesCheck) w += MistakeProfiles.MISTAKE_CHECK_BONUS
        if (bestFeatures.isCapture && !f.isCapture) w += MistakeProfiles.MISTAKE_MISSED_CAPTURE_BONUS
        if (bestFeatures.givesCheck && !f.givesCheck) w += MistakeProfiles.MISTAKE_MISSED_THREAT_BONUS
        return w
    }

    /** The kind of a normal mistake: hanging a piece, a passive move, or a missed tactic. */
    private fun classify(move: CandidateMove, features: Map<String, MoveFeatures>): MistakeKind {
        val f = features[move.uci] ?: MoveFeatures()
        return when {
            f.leavesHangingPiece -> MistakeKind.HUNG_A_PIECE
            !f.isCapture && !f.givesCheck && !f.isPromotion -> MistakeKind.PASSIVE_MOVE
            else -> MistakeKind.MISSED_TACTIC
        }
    }
}

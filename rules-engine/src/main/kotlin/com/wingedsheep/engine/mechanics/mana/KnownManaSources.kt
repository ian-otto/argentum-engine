package com.wingedsheep.engine.mechanics.mana

import com.wingedsheep.engine.handlers.ConditionEvaluator
import com.wingedsheep.engine.registry.CardRegistry
import com.wingedsheep.sdk.model.EntityId
import com.wingedsheep.sdk.scripting.ActivatedAbility

/**
 * One answer of [ManaSolver.findAvailableManaSources], kept on the state it was found in, with the
 * [earlier] ones behind it. Offering, validating and paying for a spell each ask for the same
 * player's sources in the same state, and finding them reads every permanent that player controls.
 *
 * Writes may race: losing one costs a second search, not a wrong answer.
 */
internal class KnownManaSources(
    private val solver: ManaSolver,
    private val playerId: EntityId,
    /** The payment asked about, which only matters when [dependsOnPayment]. */
    private val payment: SpellPaymentContext?,
    private val dependsOnPayment: Boolean,
    private val sources: List<ManaSource>,
    private val earlier: KnownManaSources?,
) {
    fun find(solver: ManaSolver, playerId: EntityId, payment: SpellPaymentContext?): List<ManaSource>? {
        var known: KnownManaSources? = this
        while (known != null) {
            if (known.solver === solver && known.playerId == playerId &&
                (!known.dependsOnPayment || known.payment == payment)
            ) return known.sources
            known = known.earlier
        }
        return null
    }
}

/**
 * The [ManaStaticsIndex] of the state it is kept on, as [registry] and [conditions] read it. Races
 * are as harmless as [KnownManaSources]'.
 */
internal class KnownManaStatics(val registry: CardRegistry, val conditions: ConditionEvaluator, val index: ManaStaticsIndex)

/**
 * One answer of [ManaSolver.explicitManaAbilities], kept on the state it was found in, with the
 * [earlier] ones behind it. Every cost a player turns out unable to pay asks for it again.
 */
internal class KnownExplicitManaAbilities(
    private val solver: ManaSolver,
    private val playerId: EntityId,
    private val abilities: List<Pair<EntityId, ActivatedAbility>>,
    private val earlier: KnownExplicitManaAbilities?,
) {
    fun find(solver: ManaSolver, playerId: EntityId): List<Pair<EntityId, ActivatedAbility>>? {
        var known: KnownExplicitManaAbilities? = this
        while (known != null) {
            if (known.solver === solver && known.playerId == playerId) return known.abilities
            known = known.earlier
        }
        return null
    }
}

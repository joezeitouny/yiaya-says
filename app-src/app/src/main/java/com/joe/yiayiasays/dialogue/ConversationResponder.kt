package com.joe.yiayiasays.dialogue

import android.content.Context

/**
 * Pluggable conversation response engine (DESIGN.md §4). Today the only
 * implementation is the curated, offline scenario partner ("Yiayia"). A future
 * on-device LLM responder (Gemma 3 4B candidate, gated on a Greek-quality re-test)
 * can implement this same interface and slot in without touching the UI.
 */
interface ConversationResponder {
    val id: String
    val displayName: String

    /** Scenarios this responder can run (empty for a free-chat LLM responder). */
    val scenarios: List<Scenario>

    /** Opening turn for the chosen scenario. */
    fun start(scenarioId: String): ConversationTurn

    /**
     * Yiayia's reply to the learner's utterance. `learnerText` is Greek text
     * (from whisper STT, or Marian EN→EL output when the learner spoke English).
     */
    fun respond(scenarioId: String, currentNodeId: String, learnerText: String): ConversationTurn
}

/** The curated, fully offline scenario partner. */
class ScenarioResponder(context: Context) : ConversationResponder {

    private val repo = ScenarioRepo(context)
    private val engine = repo.engine()

    override val id: String = "scenarios"
    override val displayName: String = "Yiayia"

    override val scenarios: List<Scenario> get() = repo.scenarios

    override fun start(scenarioId: String): ConversationTurn = engine.start(scenarioId)

    override fun respond(
        scenarioId: String,
        currentNodeId: String,
        learnerText: String,
    ): ConversationTurn = engine.respond(scenarioId, currentNodeId, learnerText)
}
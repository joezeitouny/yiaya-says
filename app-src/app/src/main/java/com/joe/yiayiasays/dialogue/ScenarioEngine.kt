package com.joe.yiayiasays.dialogue

/**
 * Pure branching logic over loaded scenarios — no Android dependencies, so it is
 * unit-testable on the JVM.
 *
 * Matching order per node (most specific first):
 *  1. [Correction] — a common mistake yields a gentle curated fix + retry, so the
 *     learner is coached instead of derailed into an unrelated branch.
 *  2. [Branch] — the first keyword list that matches sends the conversation on.
 *  3. The node's `default` — the natural "keep going" path.
 *  4. Re-prompt the same node as a last resort (never a dead end).
 */
class ScenarioEngine(private val scenariosById: Map<String, Scenario>) {

    fun scenario(id: String): Scenario? = scenariosById[id]

    /** The opening turn for a scenario (its start node). */
    fun start(scenarioId: String): ConversationTurn {
        val scenario = requireScenario(scenarioId)
        val node = requireNode(scenario, scenario.startNode)
        return turn(node, scenario.startNode, isCorrection = false)
    }

    /**
     * Process the learner's utterance against [currentNodeId] and return Yiayia's
     * next turn. `learnerText` is normally Greek (from whisper STT); English may be
     * pre-translated to Greek by the Marian EN→EL model before this call.
     */
    fun respond(
        scenarioId: String,
        currentNodeId: String,
        learnerText: String,
    ): ConversationTurn {
        val scenario = requireScenario(scenarioId)
        val node = requireNode(scenario, currentNodeId)

        // 1) Corrections take priority over branches.
        for (c in node.corrections) {
            if (Greek.matches(learnerText, c.ifkw)) {
                val retryNode = scenario.nodes[c.retry]
                return ConversationTurn(
                    nodeId = c.retry,
                    yiayia = c.el,
                    yiayiaEn = c.en,
                    yiayiaTranslit = c.translit,
                    hint = retryNode?.hint ?: "",
                    isCorrection = true,
                    isEnd = false,
                )
            }
        }

        // 2) Branches: first matching keyword list wins.
        for (b in node.branches) {
            if (Greek.matches(learnerText, b.match)) {
                val next = requireNode(scenario, b.go)
                return turn(next, b.go, isCorrection = false)
            }
        }

        // 3) Default branch.
        val defId = node.default
        if (defId != null) {
            val defNode = requireNode(scenario, defId)
            return turn(defNode, defId, isCorrection = false)
        }

        // 4) No match, no default: gently re-prompt the same node.
        return turn(node, currentNodeId, isCorrection = false)
    }

    private fun turn(node: ScenarioNode, nodeId: String, isCorrection: Boolean) = ConversationTurn(
        nodeId = nodeId,
        yiayia = node.el,
        yiayiaEn = node.en,
        yiayiaTranslit = node.translit,
        hint = node.hint,
        isCorrection = isCorrection,
        isEnd = node.end,
    )

    private fun requireScenario(id: String): Scenario =
        scenariosById[id] ?: error("Unknown scenario: $id")

    private fun requireNode(scenario: Scenario, nodeId: String): ScenarioNode =
        scenario.nodes[nodeId]
            ?: error("Scenario '${scenario.id}' has no node '$nodeId'")
}
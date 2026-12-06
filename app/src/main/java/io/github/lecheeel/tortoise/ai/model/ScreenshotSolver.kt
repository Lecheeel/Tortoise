package io.github.lecheeel.tortoise.ai.model

import io.github.lecheeel.tortoise.ai.AnswerPrompts
import java.io.File

internal class ScreenshotSolver(private val gateway: ModelGateway) {
    suspend fun solve(plan: ModelPlan, screenshot: File, knowledgeBase: String?, depth: ThinkingDepth = ThinkingDepth.AUTO): String {
        val second = plan.second ?: return gateway.generate(
            plan.first, AnswerPrompts.singleStageSystem(knowledgeBase), AnswerPrompts.SINGLE_USER_PROMPT, screenshot, depth
        )
        val question = gateway.generate(
            plan.first, AnswerPrompts.VISION_SYSTEM_PROMPT, AnswerPrompts.VISION_USER_PROMPT, screenshot, depth
        )
        return gateway.generate(second, AnswerPrompts.solverSystem(knowledgeBase), AnswerPrompts.solverUser(question), depth = depth)
    }
}

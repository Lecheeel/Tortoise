package io.github.lecheeel.tortoise.ai.model

import io.github.lecheeel.tortoise.ai.AnswerPrompts
import io.github.lecheeel.tortoise.data.knowledge.KnowledgeBatch
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal class ScreenshotSolver(private val gateway: ModelGateway) {
    suspend fun solve(
        plan: ModelPlan,
        screenshot: File,
        knowledgeBase: String?,
        depth: ThinkingDepth = ThinkingDepth.AUTO,
        files: Flow<KnowledgeBatch> = emptyFlow()
    ): String {
        val references = KnowledgeContext(gateway)
        val second = plan.second
        if (second == null) {
            val context = references.prepare(plan.first, "请参考题目截图。", screenshot, knowledgeBase, files)
            return gateway.generate(
                plan.first, AnswerPrompts.singleStageSystem(context), AnswerPrompts.SINGLE_USER_PROMPT, screenshot, depth
            )
        }
        val question = gateway.generate(
            plan.first, AnswerPrompts.VISION_SYSTEM_PROMPT, AnswerPrompts.VISION_USER_PROMPT, screenshot, depth
        )
        val context = references.prepare(plan.first, question, null, knowledgeBase, files)
        return gateway.generate(second, AnswerPrompts.solverSystem(context), AnswerPrompts.solverUser(question), depth = depth)
    }
}

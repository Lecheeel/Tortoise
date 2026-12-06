package io.github.lecheeel.tortoise.ai.model

import io.github.lecheeel.tortoise.core.question.AnswerSet
import io.github.lecheeel.tortoise.core.question.QuestionSet
import io.github.lecheeel.tortoise.core.question.QuestionProtocol
import io.github.lecheeel.tortoise.data.knowledge.KnowledgeBatch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal class StructuredQuestionSolver(private val gateway: ModelGateway) {
    suspend fun solve(
        plan: ModelPlan,
        questions: QuestionSet,
        knowledgeBase: String?,
        depth: ThinkingDepth = ThinkingDepth.AUTO,
        files: Flow<KnowledgeBatch> = emptyFlow()
    ): AnswerSet {
        val questionJson = QuestionProtocol.encode(questions)
        val context = KnowledgeContext(gateway).prepare(plan.first, questionJson, null, knowledgeBase, files)
        val firstAnswer = gateway.generate(
            plan.first,
            systemPrompt(context),
            "根据以下题目结构逐题作答，只返回符合约定格式的 JSON。\n\n$questionJson",
            depth = depth
        )
        val finalAnswer = plan.second?.let { second ->
            gateway.generate(
                second,
                systemPrompt(context),
                "复核下列结构化题目与候选答案，只修正明确错误。只返回最终答案 JSON。\n\n" +
                    "题目：\n$questionJson\n\n候选答案：\n$firstAnswer",
                depth = depth
            )
        } ?: firstAnswer
        return parseAndValidate(finalAnswer, questions)
    }

    private fun systemPrompt(knowledgeBase: String?): String = buildString {
        appendLine("你是结构化题目求解器。根据输入中的题目、题型和选项逐题作答。")
        if (!knowledgeBase.isNullOrBlank()) {
            appendLine("参考资料如下。若与题面无关则独立求解。")
            appendLine(knowledgeBase)
        }
        appendLine("只输出 JSON 对象，不得输出 Markdown、代码围栏或说明文字。")
        appendLine("JSON 格式为 {\"requestId\":\"题目中的 requestId\",\"answers\":[{\"questionId\":\"题目 id\",\"values\":[\"答案\"]}]}。")
        append("选择题 values 必须使用给定选项 id。多选题 values 可以包含多个选项 id。填空和简答题使用答案文本。")
    }

    private fun parseAndValidate(raw: String, questions: QuestionSet): AnswerSet {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) throw ProviderException(ProviderFailure.RESPONSE)
        val answer = runCatching { QuestionProtocol.decodeAnswerSet(raw.substring(start, end + 1)) }
            .getOrElse { throw ProviderException(ProviderFailure.RESPONSE) }
        runCatching { QuestionProtocol.validateAnswerSet(answer, questions) }
            .onFailure { throw ProviderException(ProviderFailure.RESPONSE) }
        return answer
    }
}

internal fun AnswerSet.toDisplayText(questions: QuestionSet): String {
    val questionById = questions.questions.associateBy { it.id }
    return answers.joinToString("\n") { answer ->
        val question = questionById[answer.questionId]
        val values = answer.values.map { value ->
            question?.options?.firstOrNull { it.id == value }?.let { "${it.id}. ${it.text}" } ?: value
        }
        "${answer.questionId}: ${values.joinToString("，")}"
    }
}

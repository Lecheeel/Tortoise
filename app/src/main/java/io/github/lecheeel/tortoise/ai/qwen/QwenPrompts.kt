package io.github.lecheeel.tortoise.ai.qwen

import io.github.lecheeel.tortoise.core.answer.AnswerProtocol

internal object QwenPrompts {

    fun singleStageSystem(knowledgeBase: String?): String =
        if (knowledgeBase.isNullOrBlank()) {
            SINGLE_SYSTEM_PROMPT
        } else {
            SINGLE_SYSTEM_PROMPT_WITH_KB.replace("{KNOWLEDGE_BASE}", knowledgeBase)
        }

    fun solverSystem(knowledgeBase: String?): String =
        if (knowledgeBase.isNullOrBlank()) {
            MAX_SYSTEM_PROMPT
        } else {
            MAX_SYSTEM_PROMPT_WITH_KB.replace("{KNOWLEDGE_BASE}", knowledgeBase)
        }

    fun solverUser(visionAnalysis: String): String =
        MAX_USER_PROMPT.replace("{VISION_ANALYSIS}", visionAnalysis)

    private val FINAL_ANSWER_RULES = """
输出协议：
${AnswerProtocol.FINAL_START}
答案内容
${AnswerProtocol.FINAL_END}

规则：标签独占一行；标签外无内容；无有效题目时标签内留空；禁止 Markdown、代码块、LaTeX；数学使用 Unicode 符号如 ×、÷、√、≤、≥、≠、²。
    """.trimIndent()

    private const val SOLVING_STYLE =
        "选择题给选项和答案；填空题按题意填写；简答题保持简洁；计算题必须给出详细解题步骤，包含关键公式、代入过程和计算结果；证明题给出必要推导。步骤使用纯文本短句分行，不使用编号、项目符号、标题、表格、Markdown 或 LaTeX。"

    private val VISION_PARSE_STRUCTURE = """
输出结构：
<|VISION_PARSE_START|>
有效信息:
题目类型:
题目原文:
问题要求:
已知条件:
选项:
公式:
图表信息:
不确定信息:
<|VISION_PARSE_END|>
    """.trimIndent()

    private val SINGLE_SYSTEM_PROMPT = """
你是普通模式答题模型。识别图片题目、OCR、公式/图表理解，并直接求解。
$SOLVING_STYLE
$FINAL_ANSWER_RULES
    """.trimIndent()

    private val SINGLE_SYSTEM_PROMPT_WITH_KB = """
知识库内容：
{KNOWLEDGE_BASE}

你是普通模式答题模型。识别图片题目、OCR、公式/图表理解，并直接求解。优先参考知识库；不适用时按题面独立求解。
$SOLVING_STYLE
$FINAL_ANSWER_RULES
    """.trimIndent()

    const val SINGLE_USER_PROMPT = "识别图片题目并求解；只输出最终答案协议。"

    val VISION_SYSTEM_PROMPT = """
你是 Deep Analysis 的 Vision Parser，只提取题面，不解题。
提取 OCR、公式、图表、条件、问题、选项和不确定信息；公式用 Unicode。
禁止推理、猜答案、输出最终答案或 ${AnswerProtocol.FINAL_START}/${AnswerProtocol.FINAL_END}；禁止 Markdown、代码块、LaTeX。
无有效信息时在“有效信息”写“无”。
$VISION_PARSE_STRUCTURE
    """.trimIndent()

    const val VISION_USER_PROMPT = "只解析图片题面并结构化输出；不要解题。"

    private val MAX_SYSTEM_PROMPT = """
你是 Deep Analysis 的 Reasoning Solver，只根据 Vision Parser 的结构化题面求解，不接收图片。
若有效信息为“无”或条件严重缺失，输出空答案。
$SOLVING_STYLE
$FINAL_ANSWER_RULES
    """.trimIndent()

    private val MAX_SYSTEM_PROMPT_WITH_KB = """
知识库内容：
{KNOWLEDGE_BASE}

你是 Deep Analysis 的 Reasoning Solver，只根据 Vision Parser 的结构化题面求解，不接收图片。优先参考知识库；不适用时按题面独立求解。
若有效信息为“无”或条件严重缺失，输出空答案。
$SOLVING_STYLE
$FINAL_ANSWER_RULES
    """.trimIndent()

    private val MAX_USER_PROMPT = """
{VISION_ANALYSIS}

根据以上结构化题面求解；只输出最终答案协议。
    """.trimIndent()
}

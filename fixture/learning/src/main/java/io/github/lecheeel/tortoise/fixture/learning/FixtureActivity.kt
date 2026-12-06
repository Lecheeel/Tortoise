package io.github.lecheeel.tortoise.fixture.learning

import android.app.Activity
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import io.github.lecheeel.tortoise.core.question.AnswerSet
import io.github.lecheeel.tortoise.core.question.FillFailure
import io.github.lecheeel.tortoise.core.question.FillReceipt
import io.github.lecheeel.tortoise.core.question.QuestionAnswer
import io.github.lecheeel.tortoise.core.question.QuestionItem
import io.github.lecheeel.tortoise.core.question.QuestionOption
import io.github.lecheeel.tortoise.core.question.QuestionProtocol
import io.github.lecheeel.tortoise.core.question.QuestionSet
import io.github.lecheeel.tortoise.core.question.QuestionType
import java.util.UUID

class FixtureActivity : Activity() {
    private val requestId = "fixture-${UUID.randomUUID()}"
    private lateinit var choiceGroup: RadioGroup
    private lateinit var blankAnswer: EditText
    private lateinit var receiptLabel: TextView

    override fun onResume() {
        super.onResume()
    }

    override fun onPause() {
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        choiceGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            addView(option("A", "10"))
            addView(option("B", "12"))
            addView(option("C", "14"))
        }
        blankAnswer = EditText(this).apply {
            hint = "Type an answer"
            setSingleLine(true)
        }
        receiptLabel = TextView(this).apply { text = "Waiting for a structured answer" }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            addView(TextView(this@FixtureActivity).apply {
                text = "Question 1 · Single choice\nWhat is 5 + 7?"
                textSize = 18f
            })
            addView(choiceGroup)
            addView(TextView(this@FixtureActivity).apply {
                text = "Question 2 · Fill in the blank\nThe capital of France is ____."
                textSize = 18f
                setPadding(0, 24, 0, 0)
            })
            addView(blankAnswer)
            addView(Button(this@FixtureActivity).apply {
                text = "Reset fixture answers"
                setOnClickListener {
                    choiceGroup.clearCheck()
                    blankAnswer.text.clear()
                    receiptLabel.text = "Waiting for a structured answer"
                }
            })
            addView(receiptLabel)
        }
        setContentView(ScrollView(this).apply {
            addView(content, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })
    }

    fun getTortoiseQuestionJson(): String = QuestionProtocol.encode(
        QuestionSet(
            requestId = requestId,
            title = "Local learning fixture",
            questions = listOf(
                QuestionItem(
                    id = "q1",
                    type = QuestionType.SINGLE_CHOICE,
                    stem = "What is 5 + 7?",
                    options = listOf(
                        QuestionOption("A", "10"),
                        QuestionOption("B", "12"),
                        QuestionOption("C", "14")
                    )
                ),
                QuestionItem(
                    id = "q2",
                    type = QuestionType.FILL_IN_BLANK,
                    stem = "The capital of France is ____"
                )
            )
        )
    )

    fun applyTortoiseAnswerJson(answerJson: String): String {
        val answerSet = QuestionProtocol.decodeAnswerSet(answerJson)
        if (answerSet.requestId != requestId) {
            return QuestionProtocol.encode(
                FillReceipt(
                    requestId,
                    answerSet.answers.size,
                    0,
                    0,
                    answerSet.answers.map { FillFailure(it.questionId, "request_id_mismatch") }
                )
            )
        }

        val failures = mutableListOf<FillFailure>()
        val appliedQuestionIds = mutableListOf<String>()
        val verifiedQuestionIds = mutableListOf<String>()
        for (answer in answerSet.answers) {
            when (answer.questionId) {
                "q1" -> {
                    val selected = answer.values.singleOrNull()?.let(::radioIdForOption)
                    if (selected == null) {
                        failures += FillFailure(answer.questionId, "invalid_single_choice")
                    } else {
                        choiceGroup.check(selected)
                        appliedQuestionIds += answer.questionId
                        if (choiceGroup.checkedRadioButtonId == selected) verifiedQuestionIds += answer.questionId
                        else failures += FillFailure(answer.questionId, "readback_mismatch")
                    }
                }
                "q2" -> {
                    val value = answer.values.singleOrNull()
                    if (value.isNullOrBlank()) {
                        failures += FillFailure(answer.questionId, "empty_fill_value")
                    } else {
                        blankAnswer.setText(value)
                        appliedQuestionIds += answer.questionId
                        if (blankAnswer.text.toString() == value) verifiedQuestionIds += answer.questionId
                        else failures += FillFailure(answer.questionId, "readback_mismatch")
                    }
                }
                else -> failures += FillFailure(answer.questionId, "unknown_question")
            }
        }

        val receipt = FillReceipt(
            requestId = answerSet.requestId,
            attempted = answerSet.answers.size,
            applied = appliedQuestionIds.size,
            verified = verifiedQuestionIds.size,
            failures = failures,
            appliedQuestionIds = appliedQuestionIds,
            verifiedQuestionIds = verifiedQuestionIds
        )
        receiptLabel.text = "Applied ${receipt.applied}/${receipt.attempted} · verified ${receipt.verified}/${receipt.attempted}"
        return QuestionProtocol.encode(receipt)
    }

    private fun option(id: String, label: String) = RadioButton(this).apply {
        this.id = radioIdForOption(id)!!
        text = "$id. $label"
        tag = id
    }

    private fun radioIdForOption(optionId: String): Int? = when (optionId) {
        "A" -> 1001
        "B" -> 1002
        "C" -> 1003
        else -> null
    }
}

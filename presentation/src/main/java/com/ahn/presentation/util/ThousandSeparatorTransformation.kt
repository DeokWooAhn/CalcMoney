package com.ahn.presentation.util

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

class ThousandSeparatorTransformation(
    private val operatorColor: Color = Color.Unspecified,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val originalText = text.text
        val formattedText = formatWithThousandSeparatorAndBreaks(originalText)
        val annotatedText = formattedText.withOperatorColor(operatorColor)

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                var transformedOffset = 0
                var originalOffset = 0

                while (originalOffset < offset && transformedOffset < formattedText.length) {
                    val transChar = formattedText[transformedOffset]

                    // Zero-width space나 쉼표는 원본에 없으므로 건너뜀
                    if (transChar == '\u200B' || transChar == ',') {
                        transformedOffset++
                        continue
                    }

                    originalOffset++
                    transformedOffset++
                }

                return transformedOffset.coerceAtMost(formattedText.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                var originalOffset = 0
                var transformedOffset = 0

                while (transformedOffset < offset && transformedOffset < formattedText.length) {
                    val transChar = formattedText[transformedOffset]

                    // Zero-width space나 쉼표는 원본에 없으므로 건너뜀
                    if (transChar == '\u200B' || transChar == ',') {
                        transformedOffset++
                        continue
                    }

                    originalOffset++
                    transformedOffset++
                }

                return originalOffset.coerceAtMost(originalText.length)
            }
        }

        return TransformedText(annotatedText, offsetMapping)
    }
}

private fun String.withOperatorColor(operatorColor: Color): AnnotatedString {
    if (operatorColor == Color.Unspecified) return AnnotatedString(this)

    return AnnotatedString.Builder(this).apply {
        forEachIndexed { index, char ->
            if (char.isCalculatorOperator() && !isUnaryMinus(index) && !isExponentSign(index)) {
                addStyle(
                    style = SpanStyle(color = operatorColor),
                    start = index,
                    end = index + 1,
                )
            }
        }
    }.toAnnotatedString()
}

private fun String.isUnaryMinus(index: Int): Boolean {
    if (this[index] != '-') return false

    val previousChar = previousVisibleChar(index)
    return previousChar == null || previousChar == '(' || previousChar.isCalculatorOperator()
}

// 계산 결과 1.2193263111E+17의 +는 숫자의 일부라 연산자 색을 칠하지 않는다(리듀서 `isExponentSign`과 같은 규칙).
private fun String.isExponentSign(index: Int): Boolean {
    return (this[index] == '+' || this[index] == '-') && previousVisibleChar(index) == 'E'
}

private fun String.previousVisibleChar(index: Int): Char? {
    return take(index)
        .lastOrNull { it != '\u200B' && it != ',' }
}

// 천 단위 쉼표 + 연산자 앞 줄바꿈 힌트 추가
private fun formatWithThousandSeparatorAndBreaks(text: String): String {
    if (text.isEmpty()) return text

    val result = StringBuilder()
    val currentNumber = StringBuilder()

    for ((index, char) in text.withIndex()) {
        if (char.isDigit() || char == '.') {
            currentNumber.append(char)
        } else {
            // 숫자가 끝났으면 포맷팅해서 추가
            if (currentNumber.isNotEmpty()) {
                result.append(formatNumber(currentNumber.toString()))
                currentNumber.clear()
            }

            // 연산자 앞에 Zero-Width Space 추가 (줄바꿈 힌트)
            // +, -, ×, ÷ 앞에서 줄바꿈 가능하도록. 지수 부호(E+17) 앞에서는 숫자가 갈리지 않게 넣지 않는다.
            if (char.isCalculatorOperator() && !text.isExponentSign(index)) {
                result.append("\u200B") // 줄바꿈 가능 위치 힌트
            }

            result.append(char)
        }
    }

    // 마지막 숫자 처리
    if (currentNumber.isNotEmpty()) {
        result.append(formatNumber(currentNumber.toString()))
    }

    return result.toString()
}

private fun Char.isCalculatorOperator(): Boolean {
    return this == '+' || this == '-' || this == '×' || this == '÷'
}

/**
 * 정수부 천 단위 구분 기호를 기기 로케일과 상관없이 쉼표로 고정한다.
 * 기본 로케일을 따르면 독일어 기기에서 "1.500.00"처럼 소수점과 헷갈린다(`docs/decisions/amount-thousand-separator.md`).
 */
private fun groupedIntegerFormat(): DecimalFormat = DecimalFormat("#,###", DecimalFormatSymbols(Locale.US))

private fun formatNumber(numberString: String): String {
    return try {
        // 소수점 처리
        if (numberString.contains(".")) {
            val parts = numberString.split(".")
            val intPart = parts[0].toLongOrNull()?.let {
                groupedIntegerFormat().format(it)
            } ?: parts[0]
            if (parts.size > 1) "$intPart.${parts[1]}" else intPart
        } else {
            numberString.toLongOrNull()?.let {
                groupedIntegerFormat().format(it)
            } ?: numberString
        }
    } catch (_: Exception) {
        numberString
    }
}

fun formatNumberWithCommas(text: String): String {
    if (text.isEmpty() || text == "Error") return text

    // 숫자 부분만 추출해서 포맷팅
    val result = StringBuilder()
    val currentNumber = StringBuilder()

    for (char in text) {
        if (char.isDigit() || char == '.') {
            currentNumber.append(char)
        } else {
            // 숫자가 끝났으면 포맷팅해서 추가
            if (currentNumber.isNotEmpty()) {
                result.append(formatNumber(currentNumber.toString()))
                currentNumber.clear()
            }
            // 연산자나 다른 문자 추가
            result.append(char)
        }
    }

    // 마지막 숫자 처리
    if (currentNumber.isNotEmpty()) {
        result.append(formatNumber(currentNumber.toString()))
    }

    return result.toString()
}

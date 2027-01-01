package com.honestfamily.finder

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView

object Words {
    private const val JOINER = '\u2060'

    fun whole(text: String): String = buildString {
        text.forEachIndexed { at, letter ->
            if (at > 0 && !letter.isWhitespace() && !text[at - 1].isWhitespace() && (korean(letter) || korean(text[at - 1]))) append(JOINER)
            append(letter)
        }
    }

    fun whole(view: View) {
        when (view) {
            is ViewGroup -> (0 until view.childCount).forEach { whole(view.getChildAt(it)) }
            is EditText -> Unit
            is TextView -> view.text = whole(view.text.toString())
        }
    }

    private fun korean(letter: Char) = letter in '가'..'힣'
}

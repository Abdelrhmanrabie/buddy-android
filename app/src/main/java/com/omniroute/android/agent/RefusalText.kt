package com.omniroute.android.agent

import android.content.Context
import app.buddy.assistant.R
import java.util.Locale

/**
 * The two sentences a chat says when a request is bigger than the model can take, in the person's own language.
 *
 * The words live in `values/strings.xml` and `values-ar/strings.xml` with the other two and a half thousand, because a
 * sentence in Kotlin is a sentence no translator can see and no screen can fall back on: a string that is only here would
 * show in English beside Arabic labels, which reads worse than an untranslated app because it reads as broken.
 *
 * Both sentences do the same four things, in this order: name the window, name what the chat or the message has reached,
 * say what it means, and offer the way out. Neither promises anything the app does not do, and neither mentions a
 * percentage: a percentage of an estimate is a number pretending to be a fact.
 */
object RefusalText {

    /** The chat has outgrown the window. The window comes first: it is the number the person can act on. */
    @JvmStatic
    fun chatTooLong(c: Context, window: Int, chat: Int): String =
        c.getString(R.string.omni_chat_too_long, n(window), n(chat))

    /**
     * One message is bigger than the window on its own.
     *
     * A separate sentence because the answer is different: there is no summary that helps when the thing that does not
     * fit is the thing being sent, and nothing of it is cut - half a pasted file is worse than a refusal, since nobody
     * can tell which half the model read.
     */
    @JvmStatic
    fun messageTooBig(c: Context, size: Int, window: Int): String =
        c.getString(R.string.omni_message_too_big, n(size), n(window))

    /** Numbers a person reads: 210,000 rather than 210000, in the digits of their own language. */
    private fun n(value: Int): String = String.format(Locale.getDefault(), "%,d", value)
}

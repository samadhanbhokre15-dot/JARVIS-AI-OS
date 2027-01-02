package com.example.jarvis

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.accessibility.AccessibilityWindowInfo

class ScreenControlService : AccessibilityService() {

    companion object {
        var instance: ScreenControlService? = null
        const val PREFS = "screen_control"
        const val KEY = "allowed"

        private val blocked = listOf(
            "bank", "बैंक", "pay", "upi", "wallet", "paisa", "bhim", "npci", "sbi", "yono",
            "hdfc", "icici", "axis", "kotak", "pnb", "canara", "mobikwik", "freecharge",
            "dreamplug", "zerodha", "groww", "upstox", "dhan", "binance", "crypto", "coindcx",
            "angelone", "angel one", "trading", "stock", "finance", "money", "loan", "credit",
            "packageinstaller",
            "permissioncontroller", "com.android.settings"
        )

        fun isBlocked(context: Context, pkg: String): Boolean {
            val pm = context.packageManager
            val label = try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) { "" }
            val all = "$pkg $label".lowercase()
            return blocked.any { it in all }
        }
    }

    private val risky = listOf(
        "send", "pay", "buy", "purchase", "order", "delete", "remove", "erase", "trash",
        "clear", "discard", "confirm", "checkout", "transfer", "subscribe", "submit",
        "post", "share", "reply", "भेज", "भुगतान", "खरीद", "ख़रीद", "हटा", "मिटा",
        "डिलीट", "सेंड"
    )
    // Generic dialog buttons can confirm anything, so always ask.
    private val generic = setOf("ok", "okay", "yes", "continue", "हाँ", "हां", "ठीक", "ठीक है")

    private var pending: Triple<String, String, Long>? = null // package, target, time

    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { instance = null; super.onDestroy() }

    fun hasPending() = pending != null
    fun clearPending() { pending = null }

    /** Root of the app behind Jarvis' floating window, only if the user allowed it. */
    private fun target(): Pair<Node?, String> {
        val apps = windows
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .mapNotNull { w -> w.root?.let { w to it } }
            .filter { it.second.packageName?.toString() != "com.android.systemui" }
        val root = (apps.firstOrNull { it.first.isActive } ?: apps.firstOrNull())?.second
            ?: return null to "कोई ऐप स्क्रीन नहीं मिली।"
        val pkg = root.packageName?.toString() ?: return null to "ऐप पहचान नहीं पाया।"
        if (pkg == packageName)
            return null to "पहले दूसरी ऐप खोलें, फिर floating window से कमांड दें।"
        if (isBlocked(this, pkg)) return null to "यह ऐप हमेशा ब्लॉक है।"
        val allowed = getSharedPreferences(PREFS, MODE_PRIVATE).getStringSet(KEY, emptySet())!!
        if (pkg !in allowed) return null to "इस ऐप की अनुमति नहीं है। 'screen settings' में टिक करें।"
        return root to pkg
    }

    private fun all(node: Node, out: MutableList<Node> = mutableListOf()): List<Node> {
        out.add(node)
        for (i in 0 until node.childCount) node.getChild(i)?.let { all(it, out) }
        return out
    }

    private fun label(n: Node) =
        if (n.isPassword) "" else (n.text ?: n.contentDescription)?.toString()?.trim() ?: ""

    fun scroll(down: Boolean): String {
        val (root, msg) = target()
        if (root == null) return msg
        val action = if (down) Node.ACTION_SCROLL_FORWARD else Node.ACTION_SCROLL_BACKWARD
        val list = all(root).filter { it.isScrollable && it.isVisibleToUser }.sortedByDescending {
            val r = android.graphics.Rect()
            it.getBoundsInScreen(r)
            r.width().toLong() * r.height()
        }
        return if (list.any { it.performAction(action) }) "हो गया।" else "आगे स्क्रॉल नहीं हो सकता।"
    }

    fun tap(name: String, confirmed: Boolean = false): String {
        val (root, pkg) = target()
        if (root == null) return pkg
        val nodes = all(root).filter { it.isVisibleToUser }
        val found = nodes.firstOrNull { label(it).equals(name, true) }
            ?: nodes.firstOrNull { label(it).contains(name, true) }
            ?: return "'$name' स्क्रीन पर नहीं मिला।"
        var click: Node? = found
        while (click != null && !click.isClickable) click = click.parent
        if (click == null) return "'$name' पर टैप नहीं हो सकता।"

        val words = all(click).map { label(it).lowercase() } +
            listOf(label(found).lowercase(), (click.viewIdResourceName ?: "").substringAfter('/'))
        val danger = words.any { w -> w in generic || risky.any { it in w.lowercase() } }
        if (danger && !confirmed) {
            pending = Triple(pkg, name, SystemClock.elapsedRealtime())
            return "'$name' दबाने से कुछ भेजा, ख़रीदा या मिट सकता है। 'हाँ' या 'नहीं' कहें।"
        }
        return if (click.performAction(Node.ACTION_CLICK)) "टैप कर दिया।" else "टैप नहीं हुआ।"
    }

    fun confirm(): String {
        val (pkg, name, time) = pending ?: return "पूछने के लिए कुछ बाकी नहीं है।"
        pending = null
        if (SystemClock.elapsedRealtime() - time > 30_000) return "समय निकल गया, कमांड दोबारा दें।"
        if (target().second != pkg) return "ऐप बदल गई है, इसलिए टैप नहीं किया।"
        return tap(name, true)
    }

    fun type(value: String): String {
        val (root, msg) = target()
        if (root == null) return msg
        val field = root.findFocus(Node.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: all(root).firstOrNull { it.isEditable && it.isVisibleToUser }
            ?: return "लिखने की जगह नहीं मिली।"
        if (field.isPassword) return "पासवर्ड फ़ील्ड में मैं नहीं लिखता।"
        val args = Bundle()
        args.putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        return if (field.performAction(Node.ACTION_SET_TEXT, args)) "लिख दिया।" else "लिख नहीं पाया।"
    }

    fun back(): String {
        val (root, msg) = target()
        if (root == null) return msg
        val button = all(root).firstOrNull {
            it.isVisibleToUser && it.isClickable &&
                it.contentDescription?.toString()?.lowercase() in setOf("back", "navigate up")
        }
        if (button != null) {
            if (!button.isEnabled) return "पीछे कोई पेज नहीं है।"
            return if (button.performAction(Node.ACTION_CLICK)) "पीछे का बटन दबाया।"
            else "पीछे का बटन नहीं दबा।"
        }
        return if (performGlobalAction(GLOBAL_ACTION_BACK)) "Back भेजा है, देख लीजिए।"
        else "पीछे नहीं जा पाया।"
    }

    fun home(): String {
        val (root, msg) = target()
        if (root == null) return msg
        performGlobalAction(GLOBAL_ACTION_HOME)
        return "होम पर गया।"
    }
}

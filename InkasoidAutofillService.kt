package com.example.inkasoidocr

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class InkasoidAutofillService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!DataHolder.shouldFill) return

        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            tryFillInkasoid()
        }, 400)
    }

    private fun tryFillInkasoid() {
        if (!DataHolder.shouldFill) return
        val rootNode = rootInActiveWindow ?: return

        val editableNodes = mutableListOf<AccessibilityNodeInfo>()
        collectEditableNodes(rootNode, editableNodes)

        if (editableNodes.size >= 3) {
            if (DataHolder.radioNumber.isNotEmpty()) {
                writeToNode(editableNodes[0], DataHolder.radioNumber)
            }
            if (DataHolder.meterNumber.isNotEmpty()) {
                writeToNode(editableNodes[1], DataHolder.meterNumber)
            }
            if (DataHolder.meterIndication.isNotEmpty()) {
                writeToNode(editableNodes[2], DataHolder.meterIndication)
            }
            DataHolder.shouldFill = false
        }
    }

    private fun collectEditableNodes(node: AccessibilityNodeInfo?, list: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        val cls = node.className?.toString() ?: ""
        if (node.isEditable || cls.contains("EditText", ignoreCase = true)) {
            list.add(node)
        }
        for (i in 0 until node.childCount) {
            collectEditableNodes(node.getChild(i), list)
        }
    }

    private fun writeToNode(node: AccessibilityNodeInfo, value: String) {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    override fun onInterrupt() {}
}

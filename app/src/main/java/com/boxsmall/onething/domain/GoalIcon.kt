package com.boxsmall.onething.domain

enum class GoalIcon(val key: String, val label: String) {
    WALK("walk", "走路"), READ("read", "阅读"), SLEEP("sleep", "睡眠"),
    WATER("water", "喝水"), STRETCH("stretch", "拉伸"), STUDY("study", "学习"),
    MEDICINE("medicine", "吃药"), OTHER("other", "其他");

    companion object {
        fun fromKey(key: String): GoalIcon = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

package com.privacyhub.app.ui

object Routes {
    const val HOME = "home"
    const val MAPS = "maps"
    const val FOCUS = "focus"
    const val ANALYTICS = "analytics"
    const val TIMERS = "timers?nodeId={nodeId}"
    const val TIMER_SELECT = "timerselect/{nodeId}"
    fun timerSelect(nodeId: Long) = "timerselect/$nodeId"
    fun timers(nodeId: Long = 0L) = "timers?nodeId=$nodeId"
    const val SETTINGS = "settings"
    const val PLANNER = "planner"
    const val DETOX = "detox"
    const val SEARCH = "search"
    const val REVIEW = "review"
    const val REVIEW_NODE = "review/node/{nodeId}"
    fun reviewNode(nodeId: Long) = "review/node/$nodeId"
    const val PROJECT_DASHBOARD = "dashboard/{projectId}"
    fun projectDashboard(projectId: Long) = "dashboard/$projectId"
    const val CANVAS = "canvas/{projectId}"
    fun canvas(projectId: Long) = "canvas/$projectId"
}

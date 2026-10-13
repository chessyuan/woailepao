package com.woailepao.app.domain.model

/**
 * 路线回放模式。
 */
enum class SimulationMode(val displayName: String, val description: String) {
    /** 单程：起点到终点，走完立即完成并停止。 */
    SINGLE("单程", "从起点到终点，走完即停"),

    /** 环线：到达终点后立即回到起点继续下一圈（适合田径场或环湖跑）。 */
    LOOP("循环", "终点回到起点，无限循圈"),

    /** 折返：到达终点后沿原路线逆序原路跑回起点，往返往复。 */
    SHUTTLE("折返", "终点调头原路返回，往返交替")
}

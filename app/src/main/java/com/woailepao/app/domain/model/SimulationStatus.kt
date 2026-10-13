package com.woailepao.app.domain.model

/**
 * 模拟运行状态。
 */
enum class SimulationStatus(val label: String) {
    IDLE("待机"),
    RUNNING("运行中"),
    PAUSED("已暂停"),
    FINISHED("已完成"),
    STOPPED("已停止")
}

package com.yg.xdl

import android.app.Application

/**
 * 进程入口初始化：主界面和悬浮球服务可能在同一个进程里各自拉起，
 * 统一放到 Application 里，保证服务单独启动时 Settings / Log / DownloadCenter 也已就绪。
 */
class XdlApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
        NetConfig.load(this)
        Log.init(this)
        DownloadCenter.init(this)
        NetWatch.start(this)
    }
}

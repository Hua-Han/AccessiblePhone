package com.eldershell.app.service

import android.app.admin.DeviceAdminReceiver

/** 设备管理器：激活后可锁屏、防卸载（番茄ToDo 式锁机的「提高强制性」）。 */
class AdminReceiver : DeviceAdminReceiver()

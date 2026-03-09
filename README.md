# Multi_channel - Android 多渠道包读取工具

## ChannelReader 基本用法
```
    val channel = ChannelReader.getChannel(context) // 根据渠道执行不同逻辑 
    when (channel) {
        "google_play" -> {}
        "xiaomi"-> {} 
        "huawei"->{}
    }
```

## 📌 简介

`channel_injector.py` 是一个用于向已签名的 Android APK 文件中注入渠道信息的 Python 脚本。它通过修改 APK 的 V2/V3 签名块，将渠道标识写入 APK 文件，供应用运行时读取。

## 🔧 使用前提

1. **APK 必须已完成 V2/V3 签名**（使用 `apksigner` 或 Android Studio 签名）
2. **Python 3.x** 环境
3. **未加固的 APK**（加壳的 APK 可能无法正常工作）

## 🚀 快速开始

### 基本用法
```
python channel_injector.py <输入 apk> <输出 apk> <渠道号>
```

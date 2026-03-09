package com.hhl.channel

import android.content.Context
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.io.use

object ChannelReader {
    private const val CHANNEL_BLOCK_ID = 0x88115599.toInt()
    private const val APK_SIG_BLOCK_MAGIC_HI = 0x3234206b636f6c42L // "Block 42"
    private const val APK_SIG_BLOCK_MAGIC_LO = 0x20676953204b5041L // "APK Sig "
    private const val EOCD_MAGIC = 0x06054b50

    fun getChannel(context: Context): String? {
        val apkPath = context.applicationInfo.sourceDir
        return readChannelFromApk(File(apkPath))
    }

    private fun readChannelFromApk(apkFile: File): String? {
        if (!apkFile.exists()) return null

        RandomAccessFile(apkFile, "r").use { raf ->
            val fileSize = raf.length()
            if (fileSize < 22) return null // 最小的 ZIP 文件大小

            // 1. 从文件末尾向前寻找 EOCD (End of Central Directory)
            var eocdOffset = fileSize - 22
            var magicFound = false
            val buffer = ByteArray(4)
            while (eocdOffset >= 0 && fileSize - eocdOffset <= 65536) { // 注：ZIP 注释最大 64KB
                raf.seek(eocdOffset)
                raf.readFully(buffer)
                val magic = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN).int
                if (magic == EOCD_MAGIC) {
                    magicFound = true
                    break
                }
                eocdOffset--
            }
            if (!magicFound) return null

            // 2. 读取 EOCD 中的中央目录偏移量 (offset of Central Directory)
            raf.seek(eocdOffset + 16)
            raf.readFully(buffer)
            val centralDirOffset = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN).int.toLong()

            // 3. 寻找 APK Signing Block
            val sigBlockFooterOffset = centralDirOffset - 24
            if (sigBlockFooterOffset < 0) return null

            raf.seek(sigBlockFooterOffset)
            val footerBuffer = ByteArray(24)
            raf.readFully(footerBuffer)
            val footerBuf = ByteBuffer.wrap(footerBuffer).order(ByteOrder.LITTLE_ENDIAN)
            val sigBlockSize = footerBuf.long
            val magicLo = footerBuf.long
            val magicHi = footerBuf.long

            if (magicLo != APK_SIG_BLOCK_MAGIC_LO || magicHi != APK_SIG_BLOCK_MAGIC_HI) {
                return null // 没有找到 Signature Block
            }

            // 4. 解析 Signature Block 内部的键值对
            val sigBlockOffset = centralDirOffset - (sigBlockSize + 8)
            raf.seek(sigBlockOffset)

            // 跳过总长度字段 (8字节)
            raf.readLong()

            var currentOffset = sigBlockOffset + 8
            while (currentOffset < sigBlockFooterOffset) {
                // 读取当前 Pair 的长度 (8字节)
                raf.seek(currentOffset)
                val pairBuffer = ByteArray(8)
                raf.readFully(pairBuffer)
                val pairSize = ByteBuffer.wrap(pairBuffer).order(ByteOrder.LITTLE_ENDIAN).long

                // 读取 ID (4字节)
                val idBuffer = ByteArray(4)
                raf.readFully(idBuffer)
                val id = ByteBuffer.wrap(idBuffer).order(ByteOrder.LITTLE_ENDIAN).int

                if (id == CHANNEL_BLOCK_ID) {
                    // 找到了！读取 Value
                    val valueSize = (pairSize - 4).toInt()
                    val valueBuffer = ByteArray(valueSize)
                    raf.readFully(valueBuffer)
                    return String(valueBuffer, Charsets.UTF_8)
                }

                // 跳到下一个 Pair
                currentOffset += pairSize + 8
            }
        }
        return null
    }
}
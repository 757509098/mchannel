import struct
import os
import sys

# 魔数和预设
EOCD_MAGIC = b'\x50\x4b\x05\x06'
SIG_BLOCK_MAGIC = b'APK Sig Block 42'
CHANNEL_BLOCK_ID = 0x88115599

def inject_channel(apk_path, out_apk_path, channel_str):
    with open(apk_path, 'rb') as f:
        data = f.read()

    # 1. 寻找 EOCD
    eocd_offset = data.rfind(EOCD_MAGIC)
    if eocd_offset == -1:
        print("Error: 找不到 EOCD，可能不是有效的 APK 文件")
        return

    # 2. 从 EOCD 获取中央目录的偏移量 (第16-20字节)
    cd_offset_bytes = data[eocd_offset + 16 : eocd_offset + 20]
    cd_offset = struct.unpack('<I', cd_offset_bytes)[0]

    # 3. 定位到 Signature Block 的结尾，检查魔数
    sig_block_footer_offset = cd_offset - 24
    footer_data = data[sig_block_footer_offset : cd_offset]
    sig_block_size, magic = struct.unpack('<Q16s', footer_data)

    if magic != SIG_BLOCK_MAGIC:
        print("Error: 没有找到 V2/V3 Signature Block。请先使用 apksigner 进行 V2 签名。")
        return

    sig_block_start = cd_offset - (sig_block_size + 8)
    
    # 4. 提取旧的 Signature Block 内容 (剔除开头的8字节总长度)
    old_sig_block_content = data[sig_block_start + 8 : sig_block_footer_offset]

    # 5. 构建我们自己的渠道 Block
    channel_bytes = channel_str.encode('utf-8')
    # Pair长度 = ID(4字节) + Value长度
    pair_size = 4 + len(channel_bytes)
    # 格式: Pair长度(8字节) + ID(4字节) + Value
    new_pair = struct.pack('<QI', pair_size, CHANNEL_BLOCK_ID) + channel_bytes

    # 6. 组合新的 Signature Block
    new_sig_block_content = old_sig_block_content + new_pair
    
    # 新的总长度 = 新内容长度 + Footer长度(24)
    new_sig_block_size = len(new_sig_block_content) + 24
    
    # 重新拼接整个 Signature Block (Header总长 + 内容 + Footer总长 + 魔数)
    new_sig_block = struct.pack('<Q', new_sig_block_size) + \
                    new_sig_block_content + \
                    struct.pack('<Q', new_sig_block_size) + \
                    SIG_BLOCK_MAGIC

    # 7. 计算新的中央目录偏移量
    delta_length = len(new_sig_block) - (cd_offset - sig_block_start)
    new_cd_offset = cd_offset + delta_length

    # 8. 修改 EOCD 中的偏移量记录
    new_eocd = data[eocd_offset : eocd_offset + 16] + \
               struct.pack('<I', new_cd_offset) + \
               data[eocd_offset + 20 :]

    # 9. 拼装生成最终的 APK 文件
    # [文件数据] + [新 Signature Block] + [中央目录] + [新 EOCD]
    final_apk_data = data[:sig_block_start] + \
                     new_sig_block + \
                     data[cd_offset : eocd_offset] + \
                     new_eocd

    with open(out_apk_path, 'wb') as f_out:
        f_out.write(final_apk_data)
    
    print(f"成功注入渠道: '{channel_str}', 输出文件: {out_apk_path}")

# 使用示例
if __name__ == "__main__":
    if len(sys.argv) < 4:
        print("用法: python channel_injector.py <输入apk> <输出apk> <渠道号>")
        sys.exit(1)
    
    inject_channel(sys.argv[1], sys.argv[2], sys.argv[3])

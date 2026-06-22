package com.jd.gie.content.recall.basic.operator.utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public class MD5Utils {

    /**
     * 计算字符串的 MD5 哈希值（32 位小写十六进制）
     * @param input 待计算的字符串
     * @return MD5 结果（32 位小写）
     */
    public static String md5(String input) {
        if (input == null) {
            input = ""; // 空字符串处理
        }
        try {
            // 1. 获取 MD5 消息摘要实例
            MessageDigest md = MessageDigest.getInstance("MD5");

            // 2. 处理输入数据（转为 UTF-8 字节数组）
            byte[] inputBytes = input.getBytes(StandardCharsets.UTF_8);
            md.update(inputBytes);

            // 3. 计算 MD5 结果（16 字节）
            byte[] md5Bytes = md.digest();

            // 4. 转为 32 位小写十六进制字符串（Java 17+ 可用 HexFormat，低版本用手动转换）
            return bytesToHex(md5Bytes);

        }
        catch (NoSuchAlgorithmException ignoe) {
            // MD5 是 Java 标准算法，理论上不会抛出此异常
        }
        return "";
    }

    /**
     * 字节数组转 32 位小写十六进制字符串
     */
    private static String bytesToHex(byte[] bytes) {
        // 十六进制字符映射表（0-15 对应 '0'-'9','a'-'f'）
        char[] hexChars = "0123456789abcdef".toCharArray();
        // 结果长度为字节数 * 2（每个字节对应 2 个十六进制字符）
        char[] resultChars = new char[bytes.length * 2];

        for (int i = 0; i < bytes.length; i++) {
            // 取字节的低 8 位（避免符号位影响）
            int value = bytes[i] & 0xFF;
            // 高 4 位对应十六进制字符（右移 4 位）
            resultChars[i * 2] = hexChars[value >>> 4];
            // 低 4 位对应十六进制字符（与 0x0F 取余）
            resultChars[i * 2 + 1] = hexChars[value & 0x0F];
        }

        return new String(resultChars);
    }

}

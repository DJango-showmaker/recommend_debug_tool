---
name: search-rec-screenshot
description: >
  从手机屏幕截图开始排查。提取时间 + 自动匹配场景，定位到具体请求。
  当用户提供手机截图排查问题时触发。
---

# 手机截图排查

**只有一张截图，没有 requestId 时使用。**

## 流程

```
截图 + pin
  → PIL 自动匹配样本库确定场景
    → 文件名时间戳/OCR/EXIF 提取时间
      → casLog/algoTraceLog 查询
        → 找到 requestId → 全链路排查
```

## 场景匹配（自动，不等确认）

1. **用户已指定场景** → 直接使用
2. **未指定** → PIL 对比截图与样本库（MSE + 直方图），取最相似
3. **直接给结论**，不等确认。错了用户纠正

## 时间提取（优先级）

1. 文件名: `ME{timestamp_ms}.jpg` → 直接解出
2. macOS Vision OCR: 裁剪顶部 200px，识别状态栏时间
3. EXIF: `DateTimeOriginal`

## 查询

```bash
# casLog
curl .../casLog -d '{"pin":"{pin}","activity_id":"{BPC}","request_time":"{start}.000,{end}.999"}'

# algoTraceLog
curl .../algoTraceLog -d '{"pin":"{pin}","bizId":"{bizId}","timestampStart":{ms},"timestampEnd":{ms}}'
```

## 样本库

参考: `references/screenshot_debug_flow.md` — 已确认的截图场景映射

匹配规则: 自动匹配 → 直接结论 → 不等确认 (memory/screenshot-scene-matching-rule.md)

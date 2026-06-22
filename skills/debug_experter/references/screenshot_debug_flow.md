# 从手机截图开始排查

## 适用场景

用户只有一张问题发生时的手机截图，没有 requestId 或 trace_id。

## 核心规则

**场景匹配：直接给结论，不等用户确认。错误用户会纠正。**

## 完整流程

### Step 1: 接收截图 + pin

- 用户上传手机截图（PNG/JPG）
- 用户提供 pin
- 用户已指定场景 → 直接使用；未指定 → 自动匹配样本库

### Step 2: 确定场景

**方法 A — 用户已指定**: 直接用。

**方法 B — 自动匹配样本库**: 用 PIL 对比当前截图与样本库中每张图片：
```python
# 1. 缩放到统一尺寸 (270, 600)
# 2. 计算 MSE（越低越相似）
# 3. 计算直方图相关性（越接近 1 越相似）
# 4. 取 MSE 最低 + 直方图相关最高的样本
```
匹配后直接给出结论，继续下一步。**不等确认。**

### Step 3: 提取时间

**优先级**: 文件名时间戳 > OCR > EXIF

**方法 A — 文件名时间戳**: `ME{timestamp_ms}.jpg` 格式直接解析：
```python
datetime.fromtimestamp(int(ts_ms) / 1000)
```

**方法 B — macOS Vision OCR**: 裁剪状态栏区域（顶部 200px），用 Swift Vision 框架识别：
```swift
import Vision
let request = VNRecognizeTextRequest { ... }
request.recognitionLevel = .accurate
```

**方法 C — EXIF**: `exif['DateTimeOriginal']`

### Step 4: 规范化时间 + 查询窗口

```
窗口 = 提取时间 ± 10分钟
格式: yyyy-MM-dd HH:mm:ss.SSS
```

### Step 5: casLog 查询

```bash
curl -s -X POST .../api/datacenter/casLog \
  -H "Content-Type: application/json" \
  -d '{
    "pin": "{pin}",
    "activity_id": "{BPC}",
    "pre_state": "出入参",
    "request_time": "{start}.000,{end}.999",
    "size": 100
  }'
```

### Step 6: 展示结果

标准格式：
```
request_time  pre_state  pin  activity_id  request_id  trace_id  business_line
```
找到截图时间最近的 requestId，继续全链路排查（问题1流程）。

---

## 场景推断映射

| 界面特征 | 场景 | BPC | bizId |
|---------|------|-----|-------|
| 全屏视频、上下滑动切换 | 逛频道沉浸式 | `BPC-20230810-0001` | `10000010` |
| 直播间画面（有送礼/弹幕） | 直播大接口 | `BPC-20230725-0001` | `40000006` |
| 双列信息流 | 视频feeds | 询问用户 | — |
| 搜索框 + 结果列表 | 搜索 | 询问用户 | — |

## 已知截图样本

| 日期 | 文件名 | 尺寸 | 场景 | BPC | bizId |
|------|--------|------|------|-----|-------|
| 2026-06-02 | ME1780359933645.jpg | 1080x2400 | 直播大接口 | `BPC-20230725-0001` | `40000006` |
| 2026-06-02 | ME1780359937777.jpg | 1080x2400 | 逛频道沉浸式 | BPC-20230810-0001 | 10000010 |
| 2026-06-04 | ME1780558866356.jpg | 1080x2400 | 直播大接口 | BPC-20230725-0001 | 40000006 |

## 容错策略

| 情况 | 处理 |
|------|------|
| 场景匹配错误 | 用户纠正，记录到样本库 |
| 只能提取到分钟 | 窗口扩到 ±15 分钟 |
| 无法提取时间 | 询问用户手动输入 |
| 查询无结果 | 扩大窗口到 ±30 分钟重试 |
| 截图不完整 | 提示用户提供完整截图 |

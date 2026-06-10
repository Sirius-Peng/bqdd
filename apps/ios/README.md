# bqdd
不确定度计算器 ios

## 运行

打开 [BQDD.xcodeproj](file:///Users/nh_y/Desktop/不确定度/bqdd/BQDD.xcodeproj) 或使用命令行：

```bash
xcodebuild -project BQDD.xcodeproj -scheme BQDD -destination 'platform=iOS Simulator,name=iPhone 17,OS=latest' test
```

## 6A 工作流（端测 + 未签名 IPA）

```bash
bash scripts/6a.sh
```

产物输出到：

- `build/artifacts/BQDD-unsigned.ipa`

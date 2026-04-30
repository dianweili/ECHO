# 更换 APP 图标

## 步骤

1. 把新图片放到 `android/app/src/main/res/icon/` 目录下

2. 运行以下脚本，将图片转换为正方形并覆盖图标资源：

```bash
python3.12 - <<'PY'
from PIL import Image

src = "android/app/src/main/res/icon/你的图片文件名.png"
dst = "android/app/src/main/res/drawable/ic_launcher_foreground.png"

img = Image.open(src).convert("RGBA")
w, h = img.size
size = max(w, h)

square = Image.new("RGBA", (size, size), (0, 0, 0, 0))
square.paste(img, ((size - w) // 2, (size - h) // 2))
square.save(dst, "PNG")
print(f"saved {size}x{size}")
PY
```

3. 重新编译：

```bash
cd android

JAVA_HOME=/data/software/android-studio/android-studio/jbr \
ANDROID_HOME=/home/lidianwei/Android/Sdk \
~/.gradle/wrapper/dists/gradle-9.1.0-bin/local/gradle-9.1.0/bin/gradle \
assembleDebug --no-daemon
```

4. APK 产物在 `android/app/build/outputs/apk/debug/app-debug.apk`

## 注意事项

- 推荐使用已去除背景的 PNG（透明背景），图标效果更好
- 图片比例不需要是正方形，脚本会自动居中填充透明边距
- 图标背景色为透明，系统会根据主题自动处理背景

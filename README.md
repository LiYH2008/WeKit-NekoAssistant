# WeKit 猫娘化助手

一个离线运行的 WeKit Java 脚本。点击微信聊天输入框的原生发送按钮时，它按当前会话和词库规则转换普通文本，再由微信完成发送。首次加载时自动转换关闭，私聊默认允许，群聊默认关闭。

实测环境为微信国内版 `v8.0.8.1`，WeKit 为测试时使用的 `master` 构建（设备报告 `git+0ffd8598`）。已验证设置指令、预览和自聊发送。

## 安装

1. 从 [GitHub Releases](https://github.com/LiYH2008/WeKit-NekoAssistant/releases/latest) 下载 `wekit-neko-assistant-0.1.0.zip` 并解压。
2. 在微信中开启 **WeKit 设置 → 功能 → 脚本 (Java) → 脚本引擎 (Java)**，然后点进脚本列表，让 WeKit 创建 `scripts_java`。用支持 Root 的文件管理器或具备 Root 权限的 ADB 找到该目录，把完整的 `neko-assistant` 放进去。

   ~~~text
   <模块数据>/scripts_java/neko-assistant/
   ├── info.prop
   ├── main.java
   ├── neko.dex
   └── LICENSE
   ~~~

   WeKit 的数据位置因构建而异，路径区分大小写。主微信实例通常是 Android 用户 `0`。

   - 源码快照 `b51532b` 使用 `/storage/emulated/0/Android/data/com.tencent.mm/WeKit/scripts_java/`。可查阅 [该快照的路径实现](https://github.com/Ujhhgtg/WeKit/blob/b51532bf3427348af824d7d704e55081fac9ca55/app/src/main/java/dev/ujhhgtg/wekit/utils/fs/KnownPaths.kt)。
   - `dev` 使用微信私有目录，单用户通常为 `/data/data/com.tencent.mm/files/wekit/scripts_java/`；双开需查看对应实例的 `/data/user/<用户 ID>/<实际包名>/files/wekit/scripts_java/`。可查阅 [dev 的路径实现](https://github.com/Ujhhgtg/WeKit/blob/af7a994fa1f68749269863fe8a79787910b4d7f9/app/src/main/java/dev/ujhhgtg/wekit/utils/fs/KnownPaths.kt)。
   - **实测 Zygisk `git+0ffd8598`** 使用 `/data/user/<用户 ID>/<实际包名>/no_backup/<UUID>/scripts_java/`。重启后整个数据目录可能迁移到新 UUID。主微信可用 `adb shell 'su -c "find /data/user/0/com.tencent.mm/no_backup -maxdepth 4 -type d -name scripts_java"'` 查找，Root ADB 可省略 `su -c`。如果普通 `files` 下只有 `wxpay_kit`，请到这里找。

   如果通过 Root 复制到微信私有目录，将新目录及文件的所有者、所属组和 SELinux 标签与所在的 `scripts_java` 目录对齐，确保微信可以读取脚本并写入配置。
3. 确认脚本列表中出现 **猫娘化助手** 且已启用，完整重启微信。支持输入栏菜单的构建可长按发送按钮或加号打开设置。实测 `git+0ffd8598` 需要在聊天框单独输入 `/猫娘设置` 后点发送。请先确认脚本已加载，再使用指令，以免在脚本停用时把指令作为普通消息发出。
4. 先打开 **转换效果预览**。若只想在自聊试发，在 **会话管理** 中打开 **仅处理白名单**，把当前自聊设为白名单，再打开总开关。可暂时把强度调为 100% 验证。若聊天在脚本加载前已经打开，退出该会话再进入以刷新绑定。

更新时替换 `main.java`、`info.prop`、`neko.dex` 和许可证。原来目录中的 `neko-settings.properties` 是本地设置，保留它即可复用配置。脚本列表的开关由 WeKit 管理，切换后完整重启微信可重新加载。

## 转换与会话规则

| 模式 | 添加语气词的位置 | 默认词例 |
| --- | --- | --- |
| 普通猫娘 | 每个有文字的句段 | 喵、喵呜、喵呀、呜喵 |
| 软萌撒娇 | 句末和中文逗号前 | 嘛喵、软乎喵、呼噜喵、喵咪 |
| 傲娇猫娘 | 每行首个有文字的句段 | 哼喵、才没有喵、勉强算喵、喵哼 |
| 轻度猫娘 | 整条消息最后一个有文字的句段 | 喵、喵啦 |
| 自定义 | 每个有文字的句段，使用自定义词库 | 初始为「喵」 |

「强度」是符合条件的句段添加语气词的概率，支持 0–100%。多项候选等概率抽取。称呼和词语替换独立于强度。可给每种模式各自维护词库。

称呼作为低优先级的「你」替换规则使用，避开「你们」。替换规则按原文从左向右扫描。同一起点先取高优先级，其次取较长原词，仍相同则取较早创建的规则。英文原词遵守 ASCII 单词边界。候选文本不会进入本次替换扫描。已有已知语气词的句段会原样保留，包括常见语气词后紧贴的 Emoji。中文逗号是软萌模式的分界，因此不适合把这个标点包含在替换规则中。

**会话规则** 可以编辑当前会话或手工输入常见好友标识、群 ID。判定顺序为全局开关、黑名单或单独关闭、白名单、仅白名单模式、单独启用、私聊或群聊默认值。每个会话只有一种覆盖状态。白名单可以覆盖会话类型默认值，黑名单和单独关闭均禁止处理。

## 数据与限制

- 只使用 WeKit 的聊天发送按钮回调。脚本不注册收信或入库事件，也不调用任何发信接口。带引用或者含 @ 标记的输入会跳过。语音、红包、转账、文件、转发和其他不经过该文本输入框的操作继续由微信处理。
- 链接、代码、命令及部分系统占位文本用保守规则识别，整条原样发送。未被识别的自定义命令或无明显特征的代码可能仍会转换。回复和包含 @ 的消息可用预览检查显示效果，实际自动处理会跳过引用回复。
- 原生回调未提供用户操作来源。使用系统或其他模块的入口直接发消息时，通常不经过该回调。其他模块模拟点击同一个原生按钮时，宿主可能仍触发它。暂不以这个回调覆盖键盘快捷发送、语音转文字面板或其他独立入口。
- 输入或结果超过 4096 个 UTF-16 单元时整条保留原文。跳过常见系统会话、公众号及企业会话标识。前台输入框、草稿或会话绑定存在歧义时也跳过。换行、输入尾部空白和 Emoji 序列会保留。
- 本地配置只保存开关、规则、词库及主动添加的会话 ID。微信聊天内容和预览输入不写入配置，也不会发到网络。会话覆盖当前按 ID 保存，同一微信安装实例内切换账号会共用这份设置。
- 脚本的总开关和全局、会话组开关即时保存。恢复默认会清空脚本的自定义设置，并关闭自动转换。

## 源码和构建

- `script/neko-assistant/main.java` 是 WeKit BeanShell 入口。
- `src/main/java/neko/wekit` 包含转换引擎、配置及存储、客户端连接和 Android 设置面板。
- `tests/NekoTest.java` 覆盖文本、词库、规则、会话和读写行为。 `tests/EntryTest.java` 验证由 BeanShell 调用的脚本入口。
- `build.ps1` 用 JDK 21、Android API 28 或更新版本的 `android.jar`、独立 D8/R8 jar 构建并打包。可传入 `-BeanShellJar` 启用额外的入口模拟测试，该参数接受分号分隔的 Java 类路径。

~~~powershell
./build.ps1 -Jdk 'C:\path\to\jdk-21' -AndroidJar 'C:\path\to\android.jar' -R8Jar 'C:\path\to\r8.jar'
~~~

脚本源码和自编 DEX 采用 CC BY-NC-SA 4.0（署名－非商业性使用－相同方式共享 4.0 国际）许可证。安装包未捆绑 WeKit、BeanShell、Android stubs 或其他第三方运行库。兼容性和验证范围见 [COMPATIBILITY.md](COMPATIBILITY.md) 和 [TEST-RESULTS.md](TEST-RESULTS.md)。

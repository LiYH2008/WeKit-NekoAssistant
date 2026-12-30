# WeKit API 兼容性

源码核对基线为 WeKit 上游 `master` 的 `b51532bf3427348af824d7d704e55081fac9ca55` 和 `dev` 的 `af7a994fa1f68749269863fe8a79787910b4d7f9`。两条分支的 BeanShell 子模块指针均为 `66fabc1aa1fa0db1733e7453721e73a3a5e34638`。源码核对用于确认接口，具体发布包和微信版本的兼容性需要在设备上验证。 [master](https://github.com/Ujhhgtg/WeKit/tree/b51532bf3427348af824d7d704e55081fac9ca55) · [dev](https://github.com/Ujhhgtg/WeKit/tree/af7a994fa1f68749269863fe8a79787910b4d7f9)

| 能力 | 上游实现与本脚本用法 |
| --- | --- |
| 加载和卸载 | WeKit 从 `scripts_java/<目录>/` 读取 UTF-8 `info.prop` 和 `main.java`，用 `disabled.flag` 标记禁用。脚本实现 `onLoad()`、`onUnload()`。 |
| Java DEX | WeKit 向命名空间注入 `pluginDir`、`hostLoader` 和 `loadDex(String)`。后者可载入脚本目录内的相对路径。安装包的 DEX 最低 API 28。 |
| 发送回调 | `onClickSendBtn(String)` 由原生发送按钮的前置钩子调度。WeKit 直接读取 `BshMethod.invoke` 结果，只有装箱后的 `Boolean.TRUE` 会拦截。正常文本始终返回 `Boolean.FALSE`。 |
| 文本写入 | 通过宿主 `ChatFooter.getLastText()` 和 `setLastText(String)` 原地更新草稿。相同的写法可见于 WeKit 自带功能。检查 `getLastQuoteMsgId()` 跳过引用。修改失败时尝试恢复原草稿，发送控制权留给微信。 |
| 会话身份 | `getTargetTalker()` 提供当前会话 ID。额外用 `hookAfter(Member, Consumer)` 记录当前 ChatFooter 最近一次 `setUserName` 绑定，并在发送时比对两者。卸载时用 `unhook` 注销。 |
| 设置面板 | `getTopActivity()` 提供前台 Activity。面板使用 Android 原生对话框。优先尝试 WeKit 内部 `WeChatInputBarMenuApi.addProvider` 和 `removeProvider` 注册入口，使用模块已有的扩展图标。 |
| 配置 | 上游确实提供 `getString`、`putString`，底层读写 `config.prop`。此脚本用 `pluginDir` 下的独立 Properties 文件，一次原子更新整份配置。发送路径只读内存快照。 |
| 入库和收信 | 上游 `onHandleMsg(MsgInfoBean)` 在消息处理路径调度。脚本未实现该回调。 |

[Java 脚本目录与官方示例](https://github.com/Ujhhgtg/WeKit/blob/af7a994fa1f68749269863fe8a79787910b4d7f9/docs/features/scripting_java/java-scripting-hook.md) · [JavaEngine](https://github.com/Ujhhgtg/WeKit/blob/af7a994fa1f68749269863fe8a79787910b4d7f9/app/src/main/java/dev/ujhhgtg/wekit/features/items/scripting_java/JavaEngine.kt) · [JavaScriptingHook](https://github.com/Ujhhgtg/WeKit/blob/af7a994fa1f68749269863fe8a79787910b4d7f9/app/src/main/java/dev/ujhhgtg/wekit/features/items/scripting_java/JavaScriptingHook.kt)

[JavaHookApi](https://github.com/Ujhhgtg/WeKit/blob/af7a994fa1f68749269863fe8a79787910b4d7f9/app/src/main/java/dev/ujhhgtg/wekit/features/items/scripting_java/JavaHookApi.kt) · [WeCurrentConversationApi](https://github.com/Ujhhgtg/WeKit/blob/af7a994fa1f68749269863fe8a79787910b4d7f9/app/src/main/java/dev/ujhhgtg/wekit/features/api/ui/WeCurrentConversationApi.kt) · [SendSecMsg](https://github.com/Ujhhgtg/WeKit/blob/af7a994fa1f68749269863fe8a79787910b4d7f9/app/src/main/java/dev/ujhhgtg/wekit/features/items/chat/SendSecMsg.kt) · [WeChatInputBarMenuApi](https://github.com/Ujhhgtg/WeKit/blob/af7a994fa1f68749269863fe8a79787910b4d7f9/app/src/main/java/dev/ujhhgtg/wekit/features/api/ui/WeChatInputBarMenuApi.kt)

## 已知问题

- 输入栏菜单 SPI 是 WeKit 内部实现，优化构建可能改名或内联相关成员。若无法注册，使用已加载脚本的 `/猫娘设置` 入口。当前判定依赖 WeKit 提供的原生发送回调，接口负载变化时须重新核对。
- 自动转换依赖微信保留的 ChatFooter 方法、宿主 Hook 参数接口、当前 Activity 和原生发送按钮。缺少绑定或出现多个可见 ChatFooter 时放行原文。脚本加载以前已经打开的聊天需要退出再进入。
- 当前公开回调只传文字，脚本用前台唯一可见输入框、草稿原文、宿主会话 ID 和该输入框绑定的会话 ID 交叉核验。多个脚本同时改写草稿时，它们的执行顺序由 WeKit 决定。建议不要同时开启其他针对同一发送入口的文本改写脚本。
- 已在 WeKit Zygisk git+0ffd8598 上实机验证设置指令、预览及自聊文本发送。该构建的输入栏菜单注册未成功。群聊、引用状态和其他版本尚无实机结果。详见 [TEST-RESULTS.md](TEST-RESULTS.md)。

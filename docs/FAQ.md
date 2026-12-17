# 吹响吧！喇叭！常见问题 / Sound the Horn! FAQ

Minecraft Java 版 2.6.5 / Minecraft Java Edition 2.6.5

[简体中文](#简体中文) · [English](#english)

## 简体中文

### 下载与安装

**该下载哪个版本？** 每个游戏实例只放一个匹配的喇叭 JAR 到 `mods`。Fabric 还需要对应游戏版本的 Fabric API。联机时，服务器、局域网房主和加入的玩家都要安装同一模组版本，各端选用匹配自己加载器的构建。 [官方版本页](https://modrinth.com/mod/sound-the-horn/versions) · [Fabric API](https://modrinth.com/mod/fabric-api)

| Minecraft Java | 加载器 | Java |
| --- | --- | --- |
| 1.20.1 | Forge / Fabric | 17 |
| 1.21.1 | NeoForge / Fabric | 21 |
| 26.1.2 | NeoForge / Fabric | 25 |

**启动失败或提示版本不符？** 核对启动器选中的游戏实例、Java、加载器和喇叭版本，再检查 `mods` 是否有重复 JAR。Fabric 玩家也检查 Fabric API。联机时请与服主核对两端版本。

### 上手与麦克风

**怎么获得喇叭和手册？** 铜喇叭配方的上下两排各放三个铜锭，中排从左到右放红石粉、音符盒、紫水晶碎片。用一本书和一个音符盒无序合成《吹奏大师手册》。手持手册右键可查配方、物品来源和磁带图鉴。手册收录了自己的配方，收进箱子后重登也不会补发。

**没有麦克风也能玩吗？** 主手持喇叭，停止蓄力后，潜行右键进入「输入设置」，把充能方案切为「自动充能」。按住右键约 3.5 秒可满蓄，松手吹响。想取消蓄力，点一下攻击键或切换手持物品。冷却期间仍可打开改装界面换配件。

**麦克风没反应，或者金色图标出现后出力还在变？** 先确认选了「音量识别」，再检查系统权限、设备和喇叭麦克风是否静音。用平常的声音按提示校准即可。默认 `M` 只切换蓄力麦克风的静音，充能方案要在「输入设置」里改。金色图标表示蓄力时间已满，音量识别仍会按松手前的音量计算出力。

**喇叭怎么修？** 铁砧里每个铜锭恢复 48 点耐久。喇叭损坏时，插件和磁带退回背包，满了就掉在身边。冷却每把喇叭独立计算，快节拍附魔会缩短它。 [合成、升级与附魔详情](GAMEPLAY.zh-CN.md)

### 磁带、联机录音与排障

**怎么让朋友听到我的录音？** 潜行右键打开喇叭界面，把空白磁带放进右槽，点「录制 3 秒」。完成后用「试听喇叭」检查，再关菜单到朋友旁边实际吹奏。菜单试听只有自己能听见。日常音量识别只用音量数值计算出力。主动完成录音时，音频才会上传给当前 Minecraft 主机，随世界存档保存。

**录制按钮没出现，或朋友听不到？** 确认右槽放的是空白磁带、输入设置选中了正确麦克风，且服主开启了 `allowRecordedTapes`。录制中点击进度按钮或离开界面可取消。播放时先试听确认录音存在，再让朋友检查播放音量和声音传播距离。默认 `M` 静音只影响蓄力，录音按钮会单独启动录制。

**怎么复制磁带、备份录音，或者找回旧录音？** 一张有声磁带加一张空白磁带可合成两张同款，录音副本共用同一段音频。备份或迁移时，带上世界存档里的 `soundhorn-recordings/`。局域网由房主操作，专用服务器由服主操作。只有磁带物品时无法还原音频。如果旧版原始录音还在原游戏实例的同名目录，使用该实例进入目标世界试听或吹奏，可尝试导入。 [磁带来源及更多录音设置](GAMEPLAY.zh-CN.md#录音磁带)

### 服主设置与常用指令

**配置放在哪？能关麦克风但保留录音吗？** 房主或服务端的实例默认配置是 `config/soundhorn/soundhorn-server.properties`。世界目录下的 `serverconfig/soundhorn-server.properties` 可逐项覆盖实例配置。Forge 也会读取旧世界的 `soundhorn-server.toml`，同一项以世界 properties 优先。手动改文件后重开世界或重启服务器。设 `allowMicrophone=false`、`allowRecordedTapes=true` 即可统一自动充能并保留录音。

**能影响其他玩家、宠物或建筑吗？** 新实例的 `allowPvp` 默认是 `2`，旧配置保留对应档位。伤害、击退和幽匿感知仍受原版 PvP 与队伍规则限制。开启原版 PvP 且档位为 `1` 或 `2` 时，未装插件的幽匿喇叭蓄力可显示 12 格内可攻击玩家的轮廓。若要保护友方生物，可调整 `allowFriendlyMobs`。全损音质会清除植物，爆破吼会改变地形，服主可在 `modules.*` 下单独限制插件。 [完整设置](GAMEPLAY.zh-CN.md#服务端设置)

#### 常用指令

| 指令 | 用途 |
| --- | --- |
| `/soundhorn pvp` | 查看模组档位、原版 PvP 和实际生效档位 |
| `/soundhorn pvp 0` | 关闭喇叭 PvP |
| `/soundhorn pvp 1` | 对玩家仅造成伤害 |
| `/soundhorn pvp 2` | 允许对玩家造成伤害与击退 |
| `/soundhorn pvp reset` | 恢复实例默认档位 |
| `/soundhorn cooldown` | 查询喇叭冷却状态 |
| `/soundhorn cooldown off` | 临时跳过当前世界所有喇叭的冷却 |
| `/soundhorn cooldown on` | 恢复正常冷却 |
| `/give @s soundhorn:horn` | 给自己一把铜喇叭 |

查询无需权限，修改和发放物品需要 2 级权限。PvP 档位按世界保存，冷却开关在重开世界后恢复为开启。

**想反馈问题或查看使用许可？** 反馈请附游戏、加载器和模组版本、复现步骤及相关日志。音频问题请说明发生在识别、录制、试听还是实际吹奏。发日志前请隐去个人信息。视频、整合包、公开服务器和转载的具体条款请查许可证。 [提交反馈](https://github.com/YifangVoxel/sound-the-horn/issues/new/choose) · [许可证](../LICENSE.md)

## English

### Download and installation

**Which JAR should I download?** Put one matching horn JAR in your game instance’s `mods` folder. Fabric also requires Fabric API for your Minecraft version. In multiplayer, the server, LAN host, and guests need the same mod version, with the build that matches their loader. [Official downloads](https://modrinth.com/mod/sound-the-horn/versions) · [Fabric API](https://modrinth.com/mod/fabric-api)

| Minecraft Java | Loader | Java |
| --- | --- | --- |
| 1.20.1 | Forge / Fabric | 17 |
| 1.21.1 | NeoForge / Fabric | 21 |
| 26.1.2 | NeoForge / Fabric | 25 |

**What should I check if the game fails to start or reports a mismatch?** Check the launcher profile, Java runtime, loader, and mod version. Look for duplicate horn JARs in `mods`. On Fabric, check Fabric API too. For multiplayer, compare versions with the server owner.

### Getting started and microphone controls

**How do I get a horn and a handbook?** For the Copper Horn, fill the top and bottom rows of the crafting grid with copper ingots. In the middle row, place redstone dust, a note block, and an amethyst shard from left to right. Craft the Horn Master’s Handbook with a book and a note block in any arrangement. Right-click with the handbook to see recipes, item sources, and your Tape Collection. The handbook includes its own recipe. Rejoining a world no longer gives you a copy.

**Can I play without a microphone?** Hold the horn in your main hand and stop charging. Sneak and right-click, open **Input setup**, and switch to **Charging: Automatic**. Hold right-click for about 3.5 seconds to reach full charge, then release. Tap Attack or switch items to cancel. You can change parts while the horn is cooling down.

**Why is my mic unresponsive, or why does the power bar move after the icon turns gold?** Select **Charging: Volume detection**, check microphone permissions, and make sure the correct device is selected and unmuted. Use your normal speaking voice during calibration. By default, `M` toggles the charging microphone mute. Change the charging mode in **Input setup**. A gold icon means the charge time is full. In Volume detection mode, power still depends on the recent volume reading when you release.

**How do I repair a horn?** Each copper ingot restores 48 durability on an anvil. If the horn breaks, the module and tape go back into your inventory or drop nearby if it is full. Each horn has its own cooldown. Quick Beat shortens it. [Crafting, upgrades, and enchantments](GAMEPLAY.zh-CN.md)

### Tapes, recordings, and troubleshooting

**How do I play my recording for a friend?** Sneak and right-click to open the horn menu, put a Blank Tape in the right slot, and click **Record 3 seconds**. Once it saves, use **Preview** to check it. Then close the menu and sound the horn near your friend. Menu previews only play for you. During normal charging, the mod sends a volume reading to calculate power. When you finish a recording, the audio is sent to the Minecraft host and saved with that world.

**Why is the record button missing, or why can’t my friend hear the tape?** Check that a Blank Tape is in the right slot, the correct input device is selected, and `allowRecordedTapes` is enabled. Click the progress button or leave the menu to cancel a recording. If a saved tape is silent, preview it first, then ask your friend to check their horn volume and sound distance. The default `M` key only mutes charging input. The recording button starts a separate capture.

**How do I copy tapes, back up recordings, or recover an old clip?** Craft a playable tape with a Blank Tape to produce two copies. Recorded Tapes share the same saved clip. Include the world save’s `soundhorn-recordings/` folder in your backup or migration. For LAN, the host has the files. For a dedicated server, ask the server owner. The tape item alone cannot recover the audio. If the original clip still exists in the old instance’s folder of the same name, try previewing or playing the tape from that instance in the destination world. [Tape sources and recording settings](GAMEPLAY.zh-CN.md#录音磁带)

### Server settings and common commands

**Where are the settings? Can I require automatic charging and still allow recordings?** The host’s instance defaults are in `config/soundhorn/soundhorn-server.properties`. A world can override individual settings in `serverconfig/soundhorn-server.properties`. Forge still reads the old world TOML, with the world properties file taking precedence for matching keys. Reopen the world or restart the server after editing by hand. Set `allowMicrophone=false` and `allowRecordedTapes=true` to require automatic charging and still allow custom tapes.

**Can horns affect players, pets, or builds?** Fresh instances default to `allowPvp=2`. Existing settings retain their corresponding mode. Damage, knockback, and player sensing still respect vanilla PvP and team rules. With vanilla PvP enabled in mode `1` or `2`, charging a Sculk Horn without a module outlines attackable players within 12 blocks. Review `allowFriendlyMobs` to protect friendly mobs. The plant-clearing module removes plants and Blasting Roar changes terrain. You can restrict modules individually under `modules.*`. [Full settings](GAMEPLAY.zh-CN.md#服务端设置)

#### Common commands

| Command | Purpose |
| --- | --- |
| `/soundhorn pvp` | Check the mod setting, vanilla PvP, and the effective mode |
| `/soundhorn pvp 0` | Disable horn PvP |
| `/soundhorn pvp 1` | Allow damage to players only |
| `/soundhorn pvp 2` | Allow damage and knockback |
| `/soundhorn pvp reset` | Restore the instance default |
| `/soundhorn cooldown` | Check the horn cooldown setting |
| `/soundhorn cooldown off` | Temporarily bypass all horn cooldowns in the current world |
| `/soundhorn cooldown on` | Restore normal cooldowns |
| `/give @s soundhorn:horn` | Give yourself a Copper Horn |

Anyone can check the settings. Changing settings or giving items requires permission level 2. The PvP mode is saved per world. Cooldowns return to normal when the world restarts.

**Where can I report an issue or check the license?** Include your Minecraft, loader, and mod versions, reproduction steps, and relevant logs. For audio issues, specify whether the problem is with volume detection, recording, preview, or in-game playback. Remove personal information from logs before posting. See the license for videos, modpacks, public servers, and redistribution. [Report an issue](https://github.com/YifangVoxel/sound-the-horn/issues/new/choose) · [License](../LICENSE.md)

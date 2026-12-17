# 吹响吧！喇叭！ / Sound the Horn!

[简体中文](#简体中文) · [English](#english)

| Minecraft Java | 加载器 / Loader | 游戏 Java / Java runtime |
| --- | --- | --- |
| 1.20.1 | Forge | 17 |
| 1.20.1 | Fabric | 17 |
| 1.21.1 | NeoForge | 21 |
| 1.21.1 | Fabric | 21 |
| 26.1.2 | NeoForge | 25 |
| 26.1.2 | Fabric | 25 |

## 简体中文

1. 从 Modrinth 下载与你的 Minecraft 版本和加载器匹配的 JAR。[下载模组](https://modrinth.com/mod/sound-the-horn/versions)
2. 将 JAR 放入游戏实例的 `mods` 文件夹。Fabric 还需要安装对应 Minecraft 版本的 [Fabric API](https://modrinth.com/mod/fabric-api)。
3. 联机时，客户端和服务器使用同一模组版本，并各自安装匹配加载器的构建。

### 常见问题

[完整 FAQ 与常用指令](docs/FAQ.md#简体中文)

- **手册怎么拿？** 用一本书和一个音符盒无序合成。手册内也能查到这份配方，进世界时不会自动送书。
- **喇叭会伤害其他玩家吗？** 新实例默认允许伤害与击退。喇叭伤害和幽匿感知玩家都需要开启原版 PvP，并受队伍规则限制。旧配置会保留原档位。
- **配置和录音在哪？** 默认配置在 `config/soundhorn/soundhorn-server.properties`，旧世界的设置继续优先。录音保存在房主或服务器的世界存档里。

### 常用指令

| 指令 | 用途 |
| --- | --- |
| `/soundhorn pvp` | 查询模组档位、原版 PvP 和实际生效的档位 |
| `/soundhorn pvp 0` | 关闭喇叭 PvP |
| `/soundhorn pvp 1` | 仅伤害玩家 |
| `/soundhorn pvp 2` | 允许伤害与击退 |
| `/soundhorn pvp reset` | 恢复实例默认档位 |
| `/soundhorn cooldown` | 查询喇叭冷却状态 |
| `/soundhorn cooldown off` | 暂时跳过当前世界的喇叭冷却 |
| `/soundhorn cooldown on` | 恢复正常冷却 |

查询无需权限。修改需要 2 级权限。PvP 档位保存到当前世界，重开世界会自动恢复冷却。

- [2.6.5 更新记录](CHANGELOG.md)
- [构建说明](ports/README.md#简体中文)
- [游戏内操作与服务器设置](docs/GAMEPLAY.zh-CN.md)
- [提交故障反馈或功能建议](https://github.com/YifangVoxel/sound-the-horn/issues/new/choose)
- [源码可见的非商业学习与交流许可 v1.1](LICENSE.md)

## English

1. Download the JAR that matches your Minecraft version and mod loader from Modrinth. [Download the mod](https://modrinth.com/mod/sound-the-horn/versions)
2. Put the JAR in your Minecraft instance's `mods` folder. Fabric also requires [Fabric API](https://modrinth.com/mod/fabric-api) for your Minecraft version.
3. For multiplayer, install the same mod version on the client and server, using the build for each side's loader.

### FAQ

[Full FAQ and common commands](docs/FAQ.md#english)

- **How do I get a handbook?** Craft it with a book and a note block in any arrangement. Its recipe is also listed inside the handbook. Entering a world no longer gives you a copy.
- **Can horns hurt other players?** New instances allow damage and knockback by default. Horn damage and Sculk Horn player outlines require vanilla PvP and respect team rules. Existing settings retain their previous mode.
- **Where are settings and recordings stored?** Instance defaults are in `config/soundhorn/soundhorn-server.properties`. Existing world settings take precedence. Recordings stay in the host or server world save.

### Common commands

| Command | Purpose |
| --- | --- |
| `/soundhorn pvp` | Check the mod setting, vanilla PvP, and the effective mode |
| `/soundhorn pvp 0` | Disable horn PvP |
| `/soundhorn pvp 1` | Allow damage to players only |
| `/soundhorn pvp 2` | Allow damage and knockback |
| `/soundhorn pvp reset` | Restore the instance default |
| `/soundhorn cooldown` | Check the horn cooldown setting |
| `/soundhorn cooldown off` | Temporarily bypass horn cooldowns in the current world |
| `/soundhorn cooldown on` | Restore normal cooldowns |

Anyone can check the settings. Changing them requires permission level 2. The PvP mode is saved per world. Cooldowns return to normal when the world restarts.

- [2.6.5 changelog](CHANGELOG.md#265-english)
- [Build instructions](ports/README.md#english)
- [Report a bug or request a feature](https://github.com/YifangVoxel/sound-the-horn/issues/new/choose)
- [Source-available, noncommercial license v1.1](LICENSE.md#sound-the-horn-noncommercial-learning-and-sharing-license)

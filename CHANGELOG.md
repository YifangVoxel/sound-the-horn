# 2.6.5

## 2.6.5 简体中文

- 喇叭 PvP 改为三档。设为 `0` 关闭、`1` 仅伤害、`2` 伤害与击退，新实例默认 `2`。旧配置兼容读取，原版 PvP 和队伍规则依然生效。
- 管理员可用 `/soundhorn pvp 0`、`1` 或 `2` 实时调整当前世界。
- 新增 `/soundhorn cooldown on` 和 `off`，方便测试时临时开关全部喇叭冷却。重开世界后恢复冷却。

## 2.6.5 English

- Horn PvP now supports three modes: `0` off, `1` damage only, and `2` damage and knockback. New instances default to `2`. Existing settings remain readable, and vanilla PvP and team rules still apply.
- Operators can change the current world's mode immediately with `/soundhorn pvp 0`, `1`, or `2`.
- Use `/soundhorn cooldown on` or `off` to toggle horn cooldowns during testing. Cooldowns are enabled again when the world restarts.

# 2.6.4

## 简体中文

- 吹奏大师手册改为用书和音符盒无序合成，配方也收录在手册中。进入世界时不再补发。已有手册和磁带图鉴仍可使用。
- 实例默认配置移到 `config/soundhorn/soundhorn-server.properties`，每项设置附中英文注释。已有世界配置继续优先。
- 新增 `/soundhorn pvp`，可查看当前 PvP 状态。房主或管理员可即时切换本世界的喇叭 PvP，或恢复实例默认值。

## English

- Craft the Horn Master’s Handbook with a book and a note block in any arrangement. Its recipe appears in the handbook. Entering a world no longer gives you a copy. Existing handbooks and tape collections still work.
- Instance defaults now live in `config/soundhorn/soundhorn-server.properties`, with Chinese and English comments for every setting. Existing world settings still take precedence.
- Use `/soundhorn pvp` to check the current PvP settings. The host or an operator can change the current world’s horn PvP immediately or restore the instance default.

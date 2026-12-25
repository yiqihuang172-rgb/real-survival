# Real Survival 真实生存

Minecraft Java 版 **26.4.1** 的 Fabric 模组：口渴、体温，加上三件特殊装备。

*A Fabric mod for Minecraft 26.4.1: thirst, body temperature, the frost discs, the Warden pickaxe and the blood chain mask. [English below](#english)*

![冰霜飞盘和监守者之镐](docs/images/weapons.png)

## 安装

1. 安装 **Minecraft Java 版 26.4.1**，先启动过一次。
2. 到 [fabricmc.net/use](https://fabricmc.net/use/) 安装 **Fabric Loader 0.20.1 或更新**，游戏版本选 26.4.1。
3. 下载 [Fabric API](https://modrinth.com/mod/fabric-api) 的 **26.4.1** 版本。
4. 在本页右边的 **Releases** 下载 `realsurvival-1.1.0.jar`（不要下载 Source code）。
5. 把两个 `.jar` 放进 `.minecraft/mods` 文件夹。Windows 按 `Win + R`，输入 `%appdata%\.minecraft` 就能找到，没有 `mods` 就新建一个。
6. 在启动器选择 Fabric 26.4.1，开始游戏。

**多人游戏：** 服务器和每个玩家都要装这个模组和 Fabric API。

如果 `mods` 里有其他版本的模组（比如 1.21.1），请先移走，或在启动器里给 26.4.1 设另一个游戏目录，否则游戏会启动不了。

## 内容

### 口渴
- 喝水瓶、牛奶、汤，或吃西瓜、苹果等可以补水。
- 空手蹲下，对着水按右键可以直接喝。
- 太渴会变慢，完全没水会受伤。

### 体温
- 受天气、环境、热源和盔甲影响，正常是 37°C。
- 太冷或太热会虚弱，再严重会受伤。

和平难度下不会口渴，体温也保持正常。

### 冰霜飞盘

![飞行中的冰霜飞盘](docs/images/frost-disc-flying.png)

- 左右手各拿一个，可以近战。
- 右键先丢右手的，再丢左手的，会绕椭圆飞回来，碰墙会反弹并加速。
- 飞盘命中 3 次会冻住敌人，再用近战打碎。解冻后 5 秒内不会再被冻住，但照样会受伤和减速。
- 可以附魔：锋利、亡灵杀手、节肢杀手、抢夺、忠诚（飞得更快）。两个飞盘要分开附魔，近战和丢出去都有效。
- 每个世界只能有一副。

### 监守者之镐
- 一次挖 3×3，蹲下只挖一格。
- 右键发出音波，显示 10 格内的矿物。

### 血链面具

![血链面具](docs/images/blood-chain-mask.png)

- 戴上后，右键点两下（或按住拖动）标记两个点，射出深红波动。
- 命中会流血和致盲，被致盲的怪物会丢失目标。

![深红波动](docs/images/crimson-wave.png)

## 合成

| 冰霜飞盘 | | |
|---|---|---|
| 蓝冰 | 铁锭 | 蓝冰 |
| 铁锭 | 钻石 | 铁锭 |
| 蓝冰 | 铁锭 | 蓝冰 |

| 监守者之镐 | | |
|---|---|---|
| 钻石 | 幽匿催发体 | 钻石 |
| 回响碎片 | 木棍 | 回响碎片 |
| | 木棍 | |

| 血链面具 | | |
|---|---|---|
| 铁锁链 | 铁锭 | 铁锁链 |
| 发酵蛛眼 | 红石块 | 发酵蛛眼 |
| 铁锁链 | 铁锭 | 铁锁链 |

## English

**Install:** Minecraft Java 26.4.1, [Fabric Loader](https://fabricmc.net/use/) 0.20.1 or newer and [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4.1. Download `realsurvival-1.1.0.jar` from **Releases** and put both jars into `.minecraft/mods`. In multiplayer the server and every player need the mod.

- **Thirst and body temperature:** drink, or sneak and right-click water with an empty hand. Keep warm in the cold and cool in the heat.
- **Frost discs:** one for each hand. Right-click throws them; they return, bounce off walls and speed up. Three thrown hits freeze a target, a melee hit then shatters the ice. The target then cannot be frozen again for 5 seconds. Takes Sharpness, Smite, Bane of Arthropods, Looting and Loyalty (faster flight); enchant each disc separately. One pair per world.
- **Warden pickaxe:** digs 3×3, or one block while sneaking. Right-click reveals ores within 10 blocks.
- **Blood chain mask:** wear it and mark two points with right-click to send out a crimson wave that causes bleeding and blindness.

The game text is available in English, 简体中文 and 繁體中文.

## 自己编译 / Building

需要 Java 25 / needs Java 25: `./gradlew build` → `build/libs/`

## 授权 / License

[MIT](LICENSE)：可以免费使用、修改和转发，请保留署名。

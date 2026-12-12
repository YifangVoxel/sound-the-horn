# Java 版构建 / Building the Java edition

[简体中文](#简体中文) · [English](#english)

## 简体中文

- **Forge 1.20.1** 使用 JDK 17。从仓库根目录运行 `./gradlew build`（Windows 使用 `.\gradlew.bat build`）。产物在根目录的 `build/libs/`。
- **Fabric 和 NeoForge** 使用 JDK 25 启动 `ports/` 内的 Gradle。按目标安装 JDK 17、21 或 25，供 Gradle Toolchain 编译和启动游戏。从仓库根目录执行 `cd ports`，再运行下面的命令。Windows 使用 `.\gradlew.bat`。

```sh
./gradlew -Ptarget=fabric-1.21.1 build
```

| `-Ptarget` | 目标 JDK |
| --- | ---: |
| `fabric-1.20.1` | 17 |
| `fabric-1.21.1` | 21 |
| `neoforge-1.21.1` | 21 |
| `fabric-26.1.2` | 25 |
| `neoforge-26.1.2` | 25 |

用 `JAVA_HOME` 选择运行 Gradle 的 JDK。当 Gradle 找不到目标 JDK 时，在命令中传入 `-Dorg.gradle.java.installations.paths=<JDK 安装路径>`。首次构建需要访问 Gradle 和 Minecraft 的依赖仓库。

移植版产物在 `ports/build/<target>/libs/`，Modrinth 版本元数据在 `ports/build/<target>/modrinth/version.json`。只生成元数据时，可运行 `./gradlew -Ptarget=fabric-1.21.1 -PmetadataOnly writeModrinthVersion`。运行开发客户端或服务端时，将 `build` 换成 `runClient` 或 `runServer`。Forge 的游戏测试可从根目录运行 `./gradlew runGameTestServer`。

## English

- **Forge 1.20.1** uses JDK 17. Run `./gradlew build` from the repository root (`.\gradlew.bat build` on Windows). Find the JAR in `build/libs/`.
- **Fabric and NeoForge** use JDK 25 to run Gradle in `ports/`. Install the target JDK shown above for compilation and development runs. From the repository root, run `cd ports`, then use the command below. On Windows, use `.\gradlew.bat`.

```sh
./gradlew -Ptarget=fabric-1.21.1 build
```

Set `JAVA_HOME` to the JDK that runs Gradle. If Gradle cannot find the target JDK, pass `-Dorg.gradle.java.installations.paths=<JDK installation path>`. The first build needs network access to Gradle and Minecraft dependency repositories.

Port JARs are written to `ports/build/<target>/libs/`. Modrinth version metadata is written to `ports/build/<target>/modrinth/version.json`. To generate only the metadata, run `./gradlew -Ptarget=fabric-1.21.1 -PmetadataOnly writeModrinthVersion`. Replace `build` with `runClient` or `runServer` for development. To run the Forge game tests, run `./gradlew runGameTestServer` from the repository root.

## 发行文件 / Release files

`sound-the-horn-<version>+<loader>.<minecraft>.jar`

Gradle reads the mod version from the root `gradle.properties`. The [Modrinth versions page](https://modrinth.com/mod/sound-the-horn/versions) lists the downloadable builds.

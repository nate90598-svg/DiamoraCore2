# DiamoraCore

Paper plugin for Diamora.mcserver.host.

## Build
Needs JDK 21+ and Maven:

    mvn clean package

The jar is `target/DiamoraCore.jar`. Drop it in `plugins/`.
Compiled against Paper API 1.21.4 (`paper.api` in pom.xml). Runs on newer Paper builds up to 26.x.
Minimum is 1.21.2+ because per-item hotbar cooldowns use the `use_cooldown` component.

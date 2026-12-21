# ReGraded

Independent Fabric & NeoForge mod for chunk-level terrain regrading from survey CSV.

**Active targets:**
- Fabric: `mc1211` (1.21.1, Yarn), `mc2612` (26.1.2, Mojang)
- NeoForge: `nf1211` (1.21.1, Mojang), `nf2612` (26.1.2, Mojang)

mc1211 and nf1211 now carry the same feature set as mc2612/nf2612: inventory tools,
regrade surface / chunk surfaces, remove chunk, block filter, continuity, material lock,
config/hub/points/import screens, whiskers, and exact raycast node placement.

**Paused:** mc262 / mc263 — waiting on Chisels & Bits for those versions

## Bit applicators
Soft dependency on either Chisels & Bits or LittleTiles (optional on NeoForge).
At launch the mod prefers LittleTiles if present, otherwise Chisels & Bits, and installs the matching applicator. API resolution is lazy on first use.

## Build
```bat
prepareBuild.bat -1211
```

Or build individual targets with Gradle (JDK 25, one target at a time):
```bash
./gradlew :core:build --no-parallel
./gradlew :mc1211:build --no-parallel
./gradlew :mc2612:build --no-parallel
./gradlew :nf1211:build --no-parallel
./gradlew :nf2612:build --no-parallel
```
